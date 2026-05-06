package com.bionicpro.auth.controller;

import com.bionicpro.auth.config.AppProperties;
import com.bionicpro.auth.model.SessionData;
import com.bionicpro.auth.service.AuthSessionService;
import com.bionicpro.auth.service.KeycloakService;
import com.bionicpro.auth.service.PkceUtil;
import com.bionicpro.auth.service.SessionService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AppProperties appProperties;
    private final SessionService sessionService;
    private final AuthSessionService authSessionService;
    private final KeycloakService keycloakService;

    public AuthController(AppProperties appProperties, SessionService sessionService,
                          AuthSessionService authSessionService, KeycloakService keycloakService) {
        this.appProperties = appProperties;
        this.sessionService = sessionService;
        this.authSessionService = authSessionService;
        this.keycloakService = keycloakService;
    }

    /**
     * Initiate PKCE authorization flow — redirect user to Keycloak.
     */
    @GetMapping("/login")
    public void login(HttpServletResponse response) throws IOException {
        String codeVerifier = PkceUtil.generateCodeVerifier();
        String codeChallenge = PkceUtil.generateCodeChallenge(codeVerifier);
        String state = PkceUtil.generateState();

        sessionService.storePkceVerifier(state, codeVerifier);

        String redirectUri = URLEncoder.encode(appProperties.getFrontendUrl() + "/callback", StandardCharsets.UTF_8);

        String authUrl = appProperties.getOidcExternalUrl() + "/auth"
                + "?client_id=" + appProperties.getClientId()
                + "&response_type=code"
                + "&scope=openid+profile+email"
                + "&redirect_uri=" + redirectUri
                + "&state=" + state
                + "&code_challenge=" + codeChallenge
                + "&code_challenge_method=S256";

        response.sendRedirect(authUrl);
    }

    /**
     * Exchange authorization code for tokens using PKCE, store on server,
     * return session cookie.
     */
    @GetMapping("/callback")
    public void callback(@RequestParam String code, @RequestParam String state,
                         HttpServletResponse response) throws IOException {

        String codeVerifier = sessionService.getPkceVerifier(state);
        if (codeVerifier == null) {
            response.sendError(HttpStatus.BAD_REQUEST.value(), "Invalid or expired state");
            return;
        }
        sessionService.deletePkceVerifier(state);

        Map<String, Object> tokens;
        try {
            tokens = keycloakService.exchangeCodeForTokens(
                    code, codeVerifier, appProperties.getFrontendUrl() + "/callback"
            );
        } catch (Exception e) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Token exchange failed");
            return;
        }

        String sessionId = sessionService.generateSessionId();
        int expiresIn = tokens.get("expires_in") instanceof Number
                ? ((Number) tokens.get("expires_in")).intValue() : 120;

        SessionData sessionData = new SessionData(
                (String) tokens.get("access_token"),
                (String) tokens.get("refresh_token"),
                (String) tokens.getOrDefault("token_type", "Bearer"),
                System.currentTimeMillis() / 1000 + expiresIn
        );
        sessionService.storeSession(sessionId, sessionData);

        addSessionCookie(response, sessionId);
        response.sendRedirect(appProperties.getFrontendUrl() + "/");
    }

    /**
     * Return current user info from access token (JWT payload decode).
     */
    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest request) {
        String sessionId = getSessionIdFromCookie(request);
        SessionData session = authSessionService.ensureValidSession(sessionId);
        if (session == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        }

        Map<String, Object> payload = decodeJwtPayload(session.getAccessToken());
        if (payload == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid token"));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sub", payload.get("sub"));
        result.put("preferred_username", payload.get("preferred_username"));
        result.put("email", payload.get("email"));
        result.put("name", payload.get("name"));

        @SuppressWarnings("unchecked")
        Map<String, Object> realmAccess = (Map<String, Object>) payload.get("realm_access");
        if (realmAccess != null) {
            result.put("realm_roles", realmAccess.get("roles"));
        }

        return ResponseEntity.ok(result);
    }

    /**
     * Logout: invalidate session and Keycloak tokens.
     */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse response) {
        String sessionId = getSessionIdFromCookie(request);
        if (sessionId != null) {
            SessionData session = sessionService.getSession(sessionId);
            if (session != null && session.getRefreshToken() != null) {
                keycloakService.logout(session.getRefreshToken());
            }
            sessionService.deleteSession(sessionId);
        }

        Cookie cookie = new Cookie("session_id", "");
        cookie.setPath("/");
        cookie.setMaxAge(0);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);

        return ResponseEntity.ok(Map.of("status", "logged_out"));
    }

    private String getSessionIdFromCookie(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        return Arrays.stream(request.getCookies())
                .filter(c -> "session_id".equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private void addSessionCookie(HttpServletResponse response, String sessionId) {
        Cookie cookie = new Cookie("session_id", sessionId);
        cookie.setHttpOnly(true);
        cookie.setSecure(false); // true in production with HTTPS
        cookie.setPath("/");
        cookie.setMaxAge(appProperties.getSessionTtl());
        response.addCookie(cookie);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> decodeJwtPayload(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            if (parts.length < 2) return null;
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(decoded, Map.class);
        } catch (Exception e) {
            return null;
        }
    }
}

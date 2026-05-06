package com.bionicpro.auth.controller;

import com.bionicpro.auth.config.AppProperties;
import com.bionicpro.auth.model.SessionData;
import com.bionicpro.auth.service.AuthSessionService;
import com.bionicpro.auth.service.SessionService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Arrays;

/**
 * Proxies API requests to the backend, injecting access_token from session.
 * Performs session rotation on each request to prevent session fixation.
 */
@RestController
@RequestMapping("/api")
public class ProxyController {

    private final AppProperties appProperties;
    private final SessionService sessionService;
    private final AuthSessionService authSessionService;
    private final WebClient webClient;

    public ProxyController(AppProperties appProperties,
                           SessionService sessionService,
                           AuthSessionService authSessionService) {
        this.appProperties = appProperties;
        this.sessionService = sessionService;
        this.authSessionService = authSessionService;
        this.webClient = WebClient.builder().build();
    }

    @RequestMapping(value = "/**", method = {
            RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT,
            RequestMethod.DELETE, RequestMethod.PATCH
    })
    public ResponseEntity<byte[]> proxyRequest(HttpServletRequest request,
                                                HttpServletResponse response,
                                                @RequestBody(required = false) byte[] body) {
        String sessionId = getSessionIdFromCookie(request);
        if (sessionId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("{\"error\":\"No session\"}".getBytes());
        }

        SessionData session = authSessionService.ensureValidSession(sessionId);
        if (session == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("{\"error\":\"Session expired\"}".getBytes());
        }

        String newSessionId = sessionService.rotateSession(sessionId, session);

        String path = request.getRequestURI().replaceFirst("^/api", "");
        String queryString = request.getQueryString();
        String targetUrl = appProperties.getApiUrl() + path;
        if (queryString != null) {
            targetUrl += "?" + queryString;
        }

        HttpMethod method = HttpMethod.valueOf(request.getMethod());

        try {
            WebClient.RequestBodySpec requestSpec = webClient.method(method)
                    .uri(targetUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.getAccessToken())
                    .header(HttpHeaders.CONTENT_TYPE,
                            request.getContentType() != null
                                    ? request.getContentType()
                                    : MediaType.APPLICATION_JSON_VALUE);

            Mono<ResponseEntity<byte[]>> responseMono;
            if (body != null && body.length > 0) {
                responseMono = requestSpec.bodyValue(body).retrieve().toEntity(byte[].class);
            } else {
                responseMono = requestSpec.retrieve().toEntity(byte[].class);
            }

            ResponseEntity<byte[]> apiResponse = responseMono.block();

            addSessionCookie(response, newSessionId);

            HttpHeaders headers = new HttpHeaders();
            if (apiResponse != null && apiResponse.getHeaders().getContentType() != null) {
                headers.setContentType(apiResponse.getHeaders().getContentType());
            }

            return new ResponseEntity<>(
                    apiResponse != null ? apiResponse.getBody() : null,
                    headers,
                    apiResponse != null ? apiResponse.getStatusCode() : HttpStatus.BAD_GATEWAY
            );
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(("{\"error\":\"" + e.getMessage() + "\"}").getBytes());
        }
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
        cookie.setSecure(false);
        cookie.setPath("/");
        cookie.setMaxAge(appProperties.getSessionTtl());
        response.addCookie(cookie);
    }
}

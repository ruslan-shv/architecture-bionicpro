package com.bionicpro.auth.service;

import com.bionicpro.auth.model.SessionData;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Validates sessions and handles automatic access_token refresh.
 */
@Service
public class AuthSessionService {

    private final SessionService sessionService;
    private final KeycloakService keycloakService;

    public AuthSessionService(SessionService sessionService, KeycloakService keycloakService) {
        this.sessionService = sessionService;
        this.keycloakService = keycloakService;
    }

    /**
     * Returns valid session data. Automatically refreshes access_token
     * via refresh_token if it has expired.
     */
    public SessionData ensureValidSession(String sessionId) {
        if (sessionId == null) return null;

        SessionData session = sessionService.getSession(sessionId);
        if (session == null) return null;

        long now = System.currentTimeMillis() / 1000;
        if (now >= session.getExpiresAt()) {
            if (session.getRefreshToken() == null || session.getRefreshToken().isEmpty()) {
                sessionService.deleteSession(sessionId);
                return null;
            }

            try {
                Map<String, Object> tokens = keycloakService.refreshToken(session.getRefreshToken());
                int expiresIn = tokens.get("expires_in") instanceof Number
                        ? ((Number) tokens.get("expires_in")).intValue() : 120;

                session.setAccessToken((String) tokens.get("access_token"));
                String newRefresh = (String) tokens.get("refresh_token");
                if (newRefresh != null) {
                    session.setRefreshToken(newRefresh);
                }
                session.setExpiresAt(now + expiresIn);
                sessionService.storeSession(sessionId, session);
            } catch (Exception e) {
                sessionService.deleteSession(sessionId);
                return null;
            }
        }

        return session;
    }
}

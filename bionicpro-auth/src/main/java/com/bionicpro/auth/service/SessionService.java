package com.bionicpro.auth.service;

import com.bionicpro.auth.config.AppProperties;
import com.bionicpro.auth.model.SessionData;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

@Service
public class SessionService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public SessionService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper, AppProperties appProperties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
    }

    public String generateSessionId() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public void storeSession(String sessionId, SessionData data) {
        try {
            String json = objectMapper.writeValueAsString(data);
            redisTemplate.opsForValue().set(
                    "session:" + sessionId, json,
                    appProperties.getSessionTtl(), TimeUnit.SECONDS
            );
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize session", e);
        }
    }

    public SessionData getSession(String sessionId) {
        String json = redisTemplate.opsForValue().get("session:" + sessionId);
        if (json == null) return null;
        try {
            return objectMapper.readValue(json, SessionData.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    public void deleteSession(String sessionId) {
        redisTemplate.delete("session:" + sessionId);
    }

    /**
     * Rotate session to prevent session fixation attacks.
     * Deletes old session, creates new one with same data.
     */
    public String rotateSession(String oldSessionId, SessionData data) {
        deleteSession(oldSessionId);
        String newSessionId = generateSessionId();
        storeSession(newSessionId, data);
        return newSessionId;
    }

    public void storePkceVerifier(String state, String codeVerifier) {
        redisTemplate.opsForValue().set("pkce:" + state, codeVerifier, 300, TimeUnit.SECONDS);
    }

    public String getPkceVerifier(String state) {
        return redisTemplate.opsForValue().get("pkce:" + state);
    }

    public void deletePkceVerifier(String state) {
        redisTemplate.delete("pkce:" + state);
    }
}

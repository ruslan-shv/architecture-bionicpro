package com.bionicpro.auth.service;

import com.bionicpro.auth.config.AppProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;

@Service
public class KeycloakService {

    private final WebClient webClient;
    private final AppProperties appProperties;

    public KeycloakService(AppProperties appProperties) {
        this.appProperties = appProperties;
        this.webClient = WebClient.builder().build();
    }

    /**
     * Exchange authorization code for tokens using PKCE.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exchangeCodeForTokens(String code, String codeVerifier, String redirectUri) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "authorization_code");
        formData.add("client_id", appProperties.getClientId());
        formData.add("code", code);
        formData.add("redirect_uri", redirectUri);
        formData.add("code_verifier", codeVerifier);

        return webClient.post()
                .uri(appProperties.getOidcBaseUrl() + "/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(formData))
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }

    /**
     * Refresh access_token using refresh_token.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> refreshToken(String refreshToken) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "refresh_token");
        formData.add("client_id", appProperties.getClientId());
        formData.add("refresh_token", refreshToken);

        return webClient.post()
                .uri(appProperties.getOidcBaseUrl() + "/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(formData))
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }

    /**
     * Logout from Keycloak using refresh_token.
     */
    public void logout(String refreshToken) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("client_id", appProperties.getClientId());
        formData.add("refresh_token", refreshToken);

        try {
            webClient.post()
                    .uri(appProperties.getOidcBaseUrl() + "/logout")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData(formData))
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (Exception ignored) {
        }
    }
}

package com.bionicpro.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String keycloakUrl;
    private String keycloakExternalUrl;
    private String keycloakRealm;
    private String clientId;
    private String frontendUrl;
    private int sessionTtl = 1800;
    private String apiUrl;

    public String getKeycloakUrl() { return keycloakUrl; }
    public void setKeycloakUrl(String keycloakUrl) { this.keycloakUrl = keycloakUrl; }

    public String getKeycloakExternalUrl() {
        return keycloakExternalUrl != null ? keycloakExternalUrl : keycloakUrl;
    }
    public void setKeycloakExternalUrl(String keycloakExternalUrl) { this.keycloakExternalUrl = keycloakExternalUrl; }

    public String getKeycloakRealm() { return keycloakRealm; }
    public void setKeycloakRealm(String keycloakRealm) { this.keycloakRealm = keycloakRealm; }

    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public String getFrontendUrl() { return frontendUrl; }
    public void setFrontendUrl(String frontendUrl) { this.frontendUrl = frontendUrl; }

    public int getSessionTtl() { return sessionTtl; }
    public void setSessionTtl(int sessionTtl) { this.sessionTtl = sessionTtl; }

    public String getApiUrl() { return apiUrl; }
    public void setApiUrl(String apiUrl) { this.apiUrl = apiUrl; }

    /** For server-to-server calls (token exchange, refresh, logout) */
    public String getOidcBaseUrl() {
        return keycloakUrl + "/realms/" + keycloakRealm + "/protocol/openid-connect";
    }

    /** For browser redirects (login page) */
    public String getOidcExternalUrl() {
        return getKeycloakExternalUrl() + "/realms/" + keycloakRealm + "/protocol/openid-connect";
    }
}

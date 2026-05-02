package com.bionicpro.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String keycloakUrl;
    private String keycloakRealm;
    private String clientId;
    private String frontendUrl;
    private int sessionTtl = 1800;
    private String apiUrl;

    public String getKeycloakUrl() { return keycloakUrl; }
    public void setKeycloakUrl(String keycloakUrl) { this.keycloakUrl = keycloakUrl; }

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

    public String getOidcBaseUrl() {
        return keycloakUrl + "/realms/" + keycloakRealm + "/protocol/openid-connect";
    }
}

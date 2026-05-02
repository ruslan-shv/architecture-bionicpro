package com.bionicpro.reports.controller;

import com.bionicpro.reports.model.UserDailyReport;
import com.bionicpro.reports.repository.ReportRepository;
import com.bionicpro.reports.service.ReportCacheService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/reports")
public class ReportsController {

    private final ReportRepository reportRepository;
    private final ReportCacheService cacheService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ReportsController(ReportRepository reportRepository,
                             ReportCacheService cacheService) {
        this.reportRepository = reportRepository;
        this.cacheService = cacheService;
    }

    @GetMapping
    public ResponseEntity<?> getMyReport(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(value = "from", required = false) String fromParam,
            @RequestParam(value = "to", required = false) String toParam) {

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Missing or invalid Authorization header"));
        }

        String token = authHeader.substring(7);
        Map<String, Object> claims = decodeJwtPayload(token);
        if (claims == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid token"));
        }

        String sub = (String) claims.get("sub");
        String preferredUsername = (String) claims.get("preferred_username");
        if (sub == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Token missing sub claim"));
        }

        @SuppressWarnings("unchecked")
        List<String> realmRoles = Optional.ofNullable((Map<String, Object>) claims.get("realm_access"))
                .map(ra -> (List<String>) ra.get("roles"))
                .orElse(List.of());

        if (!realmRoles.contains("prothetic_user")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Only prosthetic users can access reports"));
        }

        LocalDate lastProcessed = reportRepository.getLastProcessedDate();
        if (lastProcessed == null) {
            return ResponseEntity.ok(Map.of(
                    "message", "No reports available yet. ETL has not processed any data.",
                    "data", List.of()
            ));
        }

        LocalDate to = (toParam != null) ? LocalDate.parse(toParam) : lastProcessed;
        LocalDate from = (fromParam != null) ? LocalDate.parse(fromParam) : to.minusDays(30);

        if (to.isAfter(lastProcessed)) {
            to = lastProcessed;
        }

        String s3Key = cacheService.getS3Key(preferredUsername, from, to);
        if (cacheService.exists(s3Key)) {
            String cdnUrl = cacheService.getCdnUrl(s3Key);
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("user", preferredUsername);
            response.put("period", Map.of("from", from.toString(), "to", to.toString()));
            response.put("last_etl_date", lastProcessed.toString());
            response.put("cached", true);
            response.put("cdn_url", cdnUrl);
            return ResponseEntity.ok(response);
        }

        List<UserDailyReport> reports = reportRepository.findByUsername(preferredUsername, from, to);
        if (reports.isEmpty()) {
            reports = reportRepository.findByKeycloakId(sub, from, to);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("user", preferredUsername);
        response.put("period", Map.of("from", from.toString(), "to", to.toString()));
        response.put("last_etl_date", lastProcessed.toString());
        response.put("records", reports.size());
        response.put("data", reports);

        cacheService.store(s3Key, response);
        response.put("cdn_url", cacheService.getCdnUrl(s3Key));
        response.put("cached", false);

        return ResponseEntity.ok(response);
    }

    /**
     * Called by Airflow after ETL completes to invalidate stale cached reports.
     */
    @PostMapping("/cache/invalidate")
    public ResponseEntity<?> invalidateCache(
            @RequestParam(value = "username", required = false) String username) {
        if (username != null && !username.isEmpty()) {
            cacheService.invalidateUserReports(username);
            return ResponseEntity.ok(Map.of("status", "invalidated", "user", username));
        }
        cacheService.invalidateAll();
        return ResponseEntity.ok(Map.of("status", "invalidated_all"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> decodeJwtPayload(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            if (parts.length < 2) return null;
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            return objectMapper.readValue(decoded, Map.class);
        } catch (Exception e) {
            return null;
        }
    }
}

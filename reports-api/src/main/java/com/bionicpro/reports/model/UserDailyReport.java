package com.bionicpro.reports.model;

import java.time.LocalDate;

public class UserDailyReport {

    private LocalDate reportDate;
    private int clientId;
    private String keycloakId;
    private String username;
    private String fullName;
    private String email;
    private String prosthesisModel;
    private String region;
    private long totalSteps;
    private float avgBatteryLevel;
    private float minBatteryLevel;
    private float avgSignalStrength;
    private int errorCount;
    private float totalWearHours;
    private int recordsCount;

    public LocalDate getReportDate() { return reportDate; }
    public void setReportDate(LocalDate reportDate) { this.reportDate = reportDate; }

    public int getClientId() { return clientId; }
    public void setClientId(int clientId) { this.clientId = clientId; }

    public String getKeycloakId() { return keycloakId; }
    public void setKeycloakId(String keycloakId) { this.keycloakId = keycloakId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getProsthesisModel() { return prosthesisModel; }
    public void setProsthesisModel(String prosthesisModel) { this.prosthesisModel = prosthesisModel; }

    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }

    public long getTotalSteps() { return totalSteps; }
    public void setTotalSteps(long totalSteps) { this.totalSteps = totalSteps; }

    public float getAvgBatteryLevel() { return avgBatteryLevel; }
    public void setAvgBatteryLevel(float avgBatteryLevel) { this.avgBatteryLevel = avgBatteryLevel; }

    public float getMinBatteryLevel() { return minBatteryLevel; }
    public void setMinBatteryLevel(float minBatteryLevel) { this.minBatteryLevel = minBatteryLevel; }

    public float getAvgSignalStrength() { return avgSignalStrength; }
    public void setAvgSignalStrength(float avgSignalStrength) { this.avgSignalStrength = avgSignalStrength; }

    public int getErrorCount() { return errorCount; }
    public void setErrorCount(int errorCount) { this.errorCount = errorCount; }

    public float getTotalWearHours() { return totalWearHours; }
    public void setTotalWearHours(float totalWearHours) { this.totalWearHours = totalWearHours; }

    public int getRecordsCount() { return recordsCount; }
    public void setRecordsCount(int recordsCount) { this.recordsCount = recordsCount; }
}

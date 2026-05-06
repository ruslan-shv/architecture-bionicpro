package com.bionicpro.reports.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Manages report caching in S3 (Minio).
 * Structure: reports/{username}/{from}_{to}.json
 * CDN URL:   http://cdn-host/reports/{username}/{from}_{to}.json
 */
@Service
public class ReportCacheService {

    private static final Logger log = LoggerFactory.getLogger(ReportCacheService.class);

    private final S3Client s3Client;
    private final ObjectMapper objectMapper;

    @Value("${s3.bucket:reports}")
    private String bucket;

    @Value("${cdn.base-url:http://localhost:8084/reports}")
    private String cdnBaseUrl;

    public ReportCacheService(S3Client s3Client) {
        this.s3Client = s3Client;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }

    @PostConstruct
    public void ensureBucketExists() {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException e) {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            s3Client.putBucketPolicy(PutBucketPolicyRequest.builder()
                    .bucket(bucket)
                    .policy("{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\","
                            + "\"Principal\":\"*\",\"Action\":\"s3:GetObject\","
                            + "\"Resource\":\"arn:aws:s3:::" + bucket + "/*\"}]}")
                    .build());
            log.info("Created S3 bucket '{}' with public-read policy", bucket);
        }
    }

    public String getS3Key(String username, LocalDate from, LocalDate to) {
        return username + "/" + from + "_" + to + ".json";
    }

    public String getCdnUrl(String s3Key) {
        return cdnBaseUrl + "/" + s3Key;
    }

    public boolean exists(String s3Key) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket).key(s3Key).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    public void store(String s3Key, Map<String, Object> reportData) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(reportData);
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(s3Key)
                            .contentType("application/json")
                            .build(),
                    RequestBody.fromBytes(json));
            log.info("Stored report to S3: {}/{}", bucket, s3Key);
        } catch (Exception e) {
            log.error("Failed to store report in S3: {}", e.getMessage(), e);
        }
    }

    public void invalidateUserReports(String username) {
        try {
            ListObjectsV2Response listing = s3Client.listObjectsV2(
                    ListObjectsV2Request.builder()
                            .bucket(bucket)
                            .prefix(username + "/")
                            .build());

            List<ObjectIdentifier> keys = new ArrayList<>();
            for (S3Object obj : listing.contents()) {
                keys.add(ObjectIdentifier.builder().key(obj.key()).build());
            }

            if (!keys.isEmpty()) {
                s3Client.deleteObjects(DeleteObjectsRequest.builder()
                        .bucket(bucket)
                        .delete(Delete.builder().objects(keys).build())
                        .build());
                log.info("Invalidated {} cached reports for user '{}'", keys.size(), username);
            }
        } catch (Exception e) {
            log.error("Failed to invalidate cache for user '{}': {}", username, e.getMessage());
        }
    }

    public void invalidateAll() {
        try {
            ListObjectsV2Response listing = s3Client.listObjectsV2(
                    ListObjectsV2Request.builder().bucket(bucket).build());

            List<ObjectIdentifier> keys = new ArrayList<>();
            for (S3Object obj : listing.contents()) {
                keys.add(ObjectIdentifier.builder().key(obj.key()).build());
            }

            if (!keys.isEmpty()) {
                s3Client.deleteObjects(DeleteObjectsRequest.builder()
                        .bucket(bucket)
                        .delete(Delete.builder().objects(keys).build())
                        .build());
                log.info("Invalidated all {} cached reports", keys.size());
            }
        } catch (Exception e) {
            log.error("Failed to invalidate all cache: {}", e.getMessage());
        }
    }
}

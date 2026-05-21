package com.cosxai.legalcase.client.storage;

import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMapCache;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Caching layer over StorageClient for temporal URL and file metadata lookups.
 *
 * Caches individual CloudFileResponse entries by storageId with configurable TTL. Only
 * fetches cache misses from the remote storage service, reducing Azure round-trips.
 *
 * Cache strategy: - Temporal URLs: TTL = URL expiration minus safety margin (default: 50
 * minutes for 1h URLs) - File metadata: TTL = configurable (default: 30 minutes) - Batch
 * optimization: groups all cache misses into a single remote call
 */
@Slf4j
@Service
public class CachingStorageService {

    private static final String TEMPORAL_URL_CACHE = "storage:temporal-urls";

    private static final String FILE_METADATA_CACHE = "storage:file-metadata";

    private final StorageClient storageClient;

    private final RMapCache<String, CloudFileResponse> temporalUrlCache;

    private final RMapCache<String, CloudFileResponse> fileMetadataCache;

    @Value("${app.storage.cache.temporal-url-ttl-seconds:1800}")
    private int temporalUrlTtlSeconds;

    @Value("${app.storage.cache.file-metadata-ttl-seconds:1800}")
    private int fileMetadataTtlSeconds;

    public CachingStorageService(StorageClient storageClient, RedissonClient redissonClient) {
        this.storageClient = storageClient;
        this.temporalUrlCache = redissonClient.getMapCache(TEMPORAL_URL_CACHE);
        this.fileMetadataCache = redissonClient.getMapCache(FILE_METADATA_CACHE);
    }

    /**
     * Get document details with temporal URLs, using cache for previously fetched
     * entries. Only calls storage service for cache misses.
     * @param storageIds List of storage IDs to look up
     * @param expirationSeconds Temporal URL expiration (used for remote call, not cache
     * TTL)
     * @return Map of storageId to CloudFileResponse (preserves input order)
     */
    public Map<String, CloudFileResponse> getDocumentDetailsWithCache(List<String> storageIds, int expirationSeconds) {

        Map<String, CloudFileResponse> result = new LinkedHashMap<>();
        List<String> cacheMisses = new ArrayList<>();

        // Step 1: Check cache
        for (String id : storageIds) {
            CloudFileResponse cached = temporalUrlCache.get(id);
            if (cached != null) {
                result.put(id, cached);
            }
            else {
                cacheMisses.add(id);
            }
        }

        if (cacheMisses.isEmpty()) {
            log.debug("Temporal URL cache hit for all {} IDs", storageIds.size());
            return result;
        }

        log.debug("Temporal URL cache: hits={}, misses={}", storageIds.size() - cacheMisses.size(), cacheMisses.size());

        // Step 2: Batch fetch misses from storage service
        try {
            DocumentDetailsRequest request = DocumentDetailsRequest.builder()
                .documentIds(cacheMisses)
                .includePages(false)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(expirationSeconds)
                .build();

            ResponseEntity<List<CloudFileResponse>> response = storageClient.getDocumentDetails(request);

            if (response.getBody() != null) {
                for (CloudFileResponse file : response.getBody()) {
                    if (file.getId() != null) {
                        result.put(file.getId(), file);
                        // Cache with TTL shorter than URL expiration to avoid serving
                        // expired URLs
                        temporalUrlCache.put(file.getId(), file, temporalUrlTtlSeconds, TimeUnit.SECONDS);
                    }
                }
                log.debug("Fetched and cached {} temporal URLs from storage service", response.getBody().size());
            }
        }
        catch (Exception e) {
            log.error("Failed to fetch document details for {} IDs: {}", cacheMisses.size(), e.getMessage());
            throw e;
        }

        return result;
    }

    /**
     * Get basic file metadata with caching.
     * @param fileIds List of file IDs to look up
     * @return Map of fileId to CloudFileResponse
     */
    public Map<String, CloudFileResponse> getFileDetailsWithCache(List<String> fileIds) {
        Map<String, CloudFileResponse> result = new LinkedHashMap<>();
        List<String> cacheMisses = new ArrayList<>();

        for (String id : fileIds) {
            CloudFileResponse cached = fileMetadataCache.get(id);
            if (cached != null) {
                result.put(id, cached);
            }
            else {
                cacheMisses.add(id);
            }
        }

        if (cacheMisses.isEmpty()) {
            log.debug("File metadata cache hit for all {} IDs", fileIds.size());
            return result;
        }

        log.debug("File metadata cache: hits={}, misses={}", fileIds.size() - cacheMisses.size(), cacheMisses.size());

        // Batch fetch in chunks of 100 to avoid URL length limitations (400 Bad Request)
        int batchSize = 100;
        try {
            for (int i = 0; i < cacheMisses.size(); i += batchSize) {
                List<String> batch = cacheMisses.subList(i, Math.min(i + batchSize, cacheMisses.size()));
                ResponseEntity<List<CloudFileResponse>> response = storageClient.getFileDetails(batch);

                if (response.getBody() != null) {
                    for (CloudFileResponse file : response.getBody()) {
                        if (file.getId() != null) {
                            result.put(file.getId(), file);
                            fileMetadataCache.put(file.getId(), file, fileMetadataTtlSeconds, TimeUnit.SECONDS);
                        }
                    }
                }
            }
        }
        catch (Exception e) {
            log.error("Failed to fetch file details for {} IDs: {}", cacheMisses.size(), e.getMessage());
            throw e;
        }

        return result;
    }

    /**
     * Evict cached entries when files are deleted or updated.
     */
    public void evict(String storageId) {
        temporalUrlCache.remove(storageId);
        fileMetadataCache.remove(storageId);
    }

    /**
     * Evict multiple cached entries.
     */
    public void evictAll(List<String> storageIds) {
        storageIds.forEach(this::evict);
    }

}

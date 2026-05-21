package com.cosxai.legalcase.client.storage.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request DTO for retrieving document details from storage service. Uses POST with
 * request body to support large numbers of document IDs (avoiding URL length limitations
 * with GET query parameters).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentDetailsRequest {

    /**
     * List of document IDs to retrieve (max 500).
     */
    private List<String> documentIds;

    /**
     * Whether to include extracted page information (default: true).
     */
    @Builder.Default
    private boolean includePages = true;

    /**
     * Whether to include temporal access token URLs (default: true).
     */
    @Builder.Default
    private boolean includeTemporalToken = true;

    /**
     * Token validity duration in seconds (default: 3600 = 1 hour, max: 86400 = 24 hours).
     */
    @Builder.Default
    private int tokenExpirationSeconds = 3600;

}

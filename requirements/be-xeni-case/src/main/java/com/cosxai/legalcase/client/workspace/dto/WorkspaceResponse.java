package com.cosxai.legalcase.client.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Workspace response DTO Enhanced to include immigration adviser context fields for
 * profile synchronization
 *
 * @author system
 * @date 2025-09-30
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkspaceResponse {

    /**
     * Workspace UUID
     */
    private String id;

    /**
     * Workspace name
     */
    private String name;

    /**
     * URL-safe workspace domain for email routing Example: "acme-law", "bright-future"
     */
    private String domain;

    /**
     * Workspace description
     */
    private String description;

    /**
     * Workspace status
     */
    private String status;

    // Immigration adviser context fields
    /**
     * Firm address line 1
     */
    private String addressLine1;

    /**
     * Firm address line 2 (optional)
     */
    private String addressLine2;

    /**
     * Town or city
     */
    private String townOrCity;

    /**
     * Postcode
     */
    private String postcode;

    /**
     * Regulatory body
     */
    private String regulatoryBody;

    /**
     * Registration number with the regulatory body
     */
    private String registrationNumber;

    /**
     * Reason for exempt/non-regulated status
     */
    private String regulatoryExemptionReason;

}
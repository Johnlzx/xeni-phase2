package com.cosxai.legalcase.client.workspace.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class WorkspaceMemberDetailsResponse implements Serializable {

    private String id;

    private String workspaceId;

    private String roleId;

    private String role;

    private String userId;

    private String email;

    private String name;

    private String givenName;

    private String surName;

    private Boolean isActive;

    private LocalDateTime lastAccessedAt;

    private LocalDateTime joinedAt;

    // --- Member profile fields (workspace profile) ---
    private String phoneNumber;

    private String organisation;

    private String regulator;

    private String companyRegistrationNumber;

    // --- Workspace-level context (organisation details) ---
    private String workspaceName;

    private String workspaceAddressLine1;

    private String workspaceAddressLine2;

    private String workspaceTownOrCity;

    private String workspaceCounty;

    private String workspacePostcode;

    private String workspaceRegulatoryBody; // display name

    private String workspaceRegistrationNumber;

    private String workspaceRegulatoryExemptionReason;

}

package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.enums.VisaType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Simplified response for legal case search and listing operations
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SimpleLegalCaseResponse {

    private String id;

    private String title;

    private String description;

    private String profileId;

    private String clientId;

    private String clientName;

    private String clientEmail;

    private String clientNationality;

    private String refNo;

    // Main lifecycle status (A/B/C)
    private CaseStatus mainStatus;

    // Documentation workflow status (formerly case status)
    private CaseDocumentationStatus status;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime travelDate;

    private VisaType visaType;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    // Basic document count without loading full documents
    private Long documentsCount;

    private String advisorMemberId;

    private String assistantMemberId;

    private String summary;

}

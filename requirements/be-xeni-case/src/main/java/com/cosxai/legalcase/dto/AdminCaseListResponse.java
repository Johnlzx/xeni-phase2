package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Admin-specific simplified response for cases listing operations Designed for
 * bizops/admin users with minimal required information
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Admin-specific simplified response for cases listing operations, designed for bizops/admin users")
public class AdminCaseListResponse {

    @Schema(description = "Unique case identifier", example = "4249a7ab-a568-419a-ae86-fc246909dbb3", required = true)
    private String id;

    @Schema(description = "Case title or description", example = "UK Skilled Worker Visa - John Smith", maxLength = 255)
    private String title;

    @Schema(description = "Case creation timestamp", example = "2025-01-15T10:30:00", required = true)
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @Schema(description = "User ID who created the case", example = "user-123", required = true)
    private String createdBy;

    @Schema(description = "Name of the user who created the case", example = "张三", nullable = true)
    private String createdByName;

    @Schema(description = "Client/applicant name", example = "John Smith", required = true, maxLength = 255)
    private String clientName;

    @Schema(description = "Case reference number used for email routing", example = "CLIENT-2025-001", required = true)
    private String refNo;

    @Schema(description = "Main lifecycle status", example = "READY_TO_FILL", required = true)
    private CaseStatus mainStatus;

    @Schema(description = "Current file analysis status", example = "DOCUMENTATION_IN_PROGRESS", required = true)
    private CaseDocumentationStatus status;

    @Schema(description = "Type of visa application", example = "SKILLED_WORKER", required = true)
    private VisaType visaType;

    @Schema(description = "Total number of documents associated with this case", example = "12", minimum = "0")
    private Long documentsCount;

    @Schema(description = "Assigned advisor member ID", example = "advisor-456", nullable = true)
    private String advisorMemberId;

    @Schema(description = "Assigned assistant member ID", example = "assistant-789", nullable = true)
    private String assistantMemberId;

}

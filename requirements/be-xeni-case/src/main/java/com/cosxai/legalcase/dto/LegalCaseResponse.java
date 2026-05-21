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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalCaseResponse {

    private String id;

    private String workspaceId;

    private String title;

    private String description;

    private String profileId;

    private String clientId;

    private String clientName;

    private String clientEmail;

    private String clientNationality;

    /**
     * Case reference number supplied by user and used in email routing Example:
     * CLIENT-2025-001
     */
    private String refNo;

    /**
     * Case email address for receiving inbound emails Format:
     * {workspace_domain}+{ref_no}@ginkgoo.ai Example: acme-law+CLIENT-2025-001@ginkgoo.ai
     */
    private String caseEmailAddress;

    // Main lifecycle status (PRE_CREATED/PENDING_ACTIVATION/READY_TO_FILL)
    private CaseStatus mainStatus;

    // Documentation workflow status (formerly case status)
    private CaseDocumentationStatus status;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime startDate;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime endDate;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime travelDate;

    private VisaType visaType;

    private String profileName;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    // Document groups are now queried via separate endpoint: GET /cases/{id}/groups
    // CaseDocument is now a backend-only entity, not exposed in API responses

    private long eventsCount;

    private Map<String, Object> additionalData;

    private Map<String, Object> profileData;

    private Map<String, Object> profileDummyData;

    private Set<String> dummyDataFields = new HashSet<>();

    private ProfileChecklistResponse profileChecklist;

    private DocumentChecklistResponse documentChecklist;

    private String advisorMemberId;

    private String assistantMemberId;

    private CaseMemberSummary advisor;

    private CaseMemberSummary assistant;

    private String summary;

}

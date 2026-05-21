package com.cosxai.legalcase.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.enums.VisaType;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.annotations.Type;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Legal case aggregate root
 */
@Entity
@Table(name = "legal_cases")
@Data
@Slf4j
@NoArgsConstructor
public class LegalCase extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * User-provided case reference number for email routing Format example:
     * {workspace_slug}+CLIENT-2025-001@ginkgoo.ai Unique per workspace and supplied
     * during case creation
     */
    @Column(name = "ref_no", nullable = false, length = 128)
    private String refNo;

    @Column(nullable = false)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(name = "client_id")
    private String clientId;

    @Column(name = "client_name")
    private String clientName;

    @Column(name = "client_email")
    private String clientEmail;

    @Column(name = "client_nationality")
    private String clientNationality;

    @Column(name = "profile_id")
    private String profileId;

    @Column(name = "travel_date")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime travelDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "visa_type")
    private VisaType visaType;

    // Main lifecycle status (A/B/C)
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private CaseStatus status = CaseStatus.PRE_CREATED;

    // File/document analysis workflow status (formerly case status)
    @Enumerated(EnumType.STRING)
    @Column(name = "doc_status", nullable = false)
    private CaseDocumentationStatus docStatus = CaseDocumentationStatus.DOCUMENTATION_COMPLETE;

    @Column(name = "doc_processing_started_at")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime docProcessingStartedAt;

    /**
     * Version counter for document changes (used by desktop sync app) Incremented
     * whenever documents are added, removed, or updated
     */
    @Column(name = "documents_version", nullable = false)
    private Long documentsVersion = 0L;

    /**
     * Timestamp of last document modification Used by desktop sync app to track when
     * documents were last changed
     */
    @Column(name = "documents_last_modified_at")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime documentsLastModifiedAt;

    /**
     * Additional unstructured case information as JSON
     */
    @Type(JsonType.class)
    @Column(name = "additional_data", columnDefinition = "jsonb")
    private Map<String, Object> additionalData;

    /**
     * Pre-assessment questionnaire answers as JSON
     */
    @Type(JsonType.class)
    @Column(name = "assessment_data", columnDefinition = "jsonb")
    private Map<String, Object> assessmentData;

    // @OneToMany(mappedBy = "legalCase", cascade = CascadeType.ALL, orphanRemoval = true)
    // @JsonIgnore
    // private List<CaseDocument> documents = new ArrayList<>();

    @Column(name = "advisor_member_id")
    private String advisorMemberId;

    @Column(name = "assistant_member_id")
    private String assistantMemberId;

    @Transient
    private static final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Create a new case
     * @param clientId Client ID
     * @param clientName Client name
     * @param clientEmail Client email
     * @param clientNationality Client nationality (ISO 3166-1 Alpha-3)
     * @param profileId Profile ID
     * @param title Case title
     * @param description Case description
     * @param travelDate Travel date
     * @param visaType Visa type
     */
    public LegalCase(String clientId, String clientName, String clientEmail, String clientNationality, String profileId,
            String title, String description, LocalDateTime travelDate, VisaType visaType) {
        this.clientId = clientId;
        this.clientName = clientName;
        this.clientEmail = clientEmail;
        this.clientNationality = clientNationality;
        this.profileId = profileId;
        this.title = Optional.ofNullable(title)
            .orElse((clientName != null && visaType != null) ? clientName + "'s " + visaType.getDisplayName() : "Case");
        this.description = description;
        this.travelDate = Optional.ofNullable(travelDate).orElse(LocalDateTime.now());
        this.visaType = visaType;
        this.docStatus = CaseDocumentationStatus.DOCUMENTATION_COMPLETE;
    }

    /**
     * Increment document version when documents change Called when documents are added,
     * removed, or updated
     */
    public void incrementDocumentsVersion() {
        this.documentsVersion++;
        this.documentsLastModifiedAt = LocalDateTime.now();
    }

}

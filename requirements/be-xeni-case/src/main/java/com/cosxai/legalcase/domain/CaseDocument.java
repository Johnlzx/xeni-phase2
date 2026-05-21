package com.cosxai.legalcase.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.cosxai.legalcase.enums.VisaType;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "case_documents")
@Getter
@Setter
@ToString(exclude = { "legalCase" })
@EqualsAndHashCode(callSuper = true, exclude = { "legalCase" })
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "document_category", discriminatorType = DiscriminatorType.STRING)
public class CaseDocument extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private String filePath;

    private String fileType;

    private Long fileSize;

    private String storageId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "case_id", nullable = false)
    @JsonIgnore
    private LegalCase legalCase;

    @Enumerated(EnumType.STRING)
    private DocumentType documentType;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "category")
    private DocumentCategory documentCategory;

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    private String metadataJson;

    @Transient
    private Map<String, Object> metadata = new HashMap<>();

    @Transient
    private String downloadUrl;

    /**
     * Source type tracking for documents created from external sources Values: UPLOAD
     * (user upload), EMAIL (from inbound email), GENERATED (system generated)
     */
    @Column(name = "source_type", length = 50)
    private String sourceType;

    /**
     * Reference ID to the source record For EMAIL type: messaging.email_inbox.id For
     * other types: may reference different source tables
     */
    @Column(name = "source_reference_id")
    private String sourceReferenceId;

    /**
     * Indicates whether this document is currently active for its document type Only one
     * document per document type should be active at a time
     */
    @Column(nullable = false)
    @Builder.Default
    private Boolean isActive = Boolean.FALSE;

    /**
     * Document category enumeration - corresponding to the three types required by users
     */
    public enum DocumentCategory {

        REFERENCE_DOCUMENT("Reference Document"), SUPPORTING_DOCUMENT("Supporting Document");

        private final String displayName;

        DocumentCategory(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        public static DocumentCategory fromDocumentType(DocumentType documentType) {
            if (documentType == null) {
                return SUPPORTING_DOCUMENT;
            }

            return switch (documentType) {
                case ADDITIONAL_DOCUMENT -> REFERENCE_DOCUMENT;
                default -> SUPPORTING_DOCUMENT;
            };
        }

    }

    public enum DocumentStatus {

        SUBMITTED("Submitted", "Document uploaded and ready for processing"),
        PENDING_CLASSIFICATION("Pending Classification", "Classification complete, awaiting user confirmation"),

        OCR_PROCESSING("OCR Processing", "Document OCR extraction is in progress"),
        OCR_COMPLETED("OCR Completed", "Document OCR extraction completed"),
        OCR_FAILED("OCR Failed", "Document OCR extraction failed"),

        VALIDATING("Validating", "Document content is being validated"),
        VALIDATION_COMPLETED("Validation Completed", "Document validation completed"),
        VALIDATION_FAILED("Validation Failed", "Document validation failed"),

        PROFILE_CONSOLIDATING("Profile Consolidating", "Consolidating data into profile"),
        COMPLETED("Completed", "Document processing completed successfully"),
        REJECTED("Rejected", "Document was rejected due to errors"), EXPIRED("Expired", "Document has expired");

        private final String displayName;

        private final String description;

        DocumentStatus(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        public boolean isProcessing() {
            return this == OCR_PROCESSING || this == VALIDATING || this == PROFILE_CONSOLIDATING;
        }

        public boolean isCompleted() {
            return this == COMPLETED || this == REJECTED || this == OCR_FAILED || this == VALIDATION_FAILED;
        }

        public boolean isSuccessful() {
            return this == COMPLETED;
        }

        public boolean isFailed() {
            return this == OCR_FAILED || this == VALIDATION_FAILED || this == REJECTED;
        }

        public boolean isPendingClassification() {
            return this == PENDING_CLASSIFICATION;
        }

        public boolean isReadyForProcessing() {
            return this == SUBMITTED || this == OCR_COMPLETED || this == VALIDATION_COMPLETED;
        }

        public boolean isSubmittedOrBeyond() {
            return this != PENDING_CLASSIFICATION;
        }

    }

    public boolean isComplete() {
        return DocumentStatus.COMPLETED.equals(this.status);
    }

}

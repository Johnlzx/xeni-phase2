package com.cosxai.legalcase.service.legal;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Service for cross-document validation using the simplified LegalRuleCategory structure
 * Detects conflicts between different documents (e.g., name mismatch between passport and
 * Certificate of Sponsorship)
 */
public interface CrossDocumentValidationService {

    /**
     * Validate all documents in a profile for cross-document conflicts
     * @param profile The profile containing extracted data from multiple documents
     * @param documents List of case documents to validate
     * @return Cross-document validation result
     */
    CrossDocumentValidationResult validateCrossDocumentConflicts(Profile profile, List<CaseDocument> documents);

    /**
     * Validate specific field conflicts between two document types
     * @param documentType1 First document type
     * @param documentType2 Second document type
     * @param fieldPath Field path to validate (e.g., "personalInfo.fullName")
     * @param value1 Value from first document
     * @param value2 Value from second document
     * @return Field conflict validation result
     */
    FieldConflictResult validateFieldConflict(DocumentType documentType1, DocumentType documentType2, String fieldPath,
            Object value1, Object value2);

    /**
     * Get all legal rules for cross-document validation
     * @return List of cross-document validation rules
     */
    List<LegalRule> getCrossDocumentValidationRules();

    /**
     * Get validation rules for a specific document type
     * @param documentType Document type to get rules for
     * @return List of document-specific validation rules
     */
    List<LegalRule> getDocumentSpecificValidationRules(DocumentType documentType);

    /**
     * Cross-document validation result
     */
    @Data
    @Builder
    class CrossDocumentValidationResult {

        private boolean hasConflicts;

        private List<DocumentConflict> conflicts;

        private List<DocumentValidationResult> documentResults;

        private String validationSummary;

        private long validationTimeMs;

    }

    /**
     * Document conflict information
     */
    @Data
    @Builder
    class DocumentConflict {

        private String conflictId;

        private DocumentType sourceDocumentType;

        private DocumentType targetDocumentType;

        private String fieldPath;

        private Object sourceValue;

        private Object targetValue;

        private String conflictDescription;

        private ConflictSeverity severity;

        private String ruleId; // Associated legal rule that detected this conflict

    }

    /**
     * Field conflict validation result
     */
    @Data
    @Builder
    class FieldConflictResult {

        private boolean hasConflict;

        private String fieldPath;

        private Object value1;

        private Object value2;

        private String conflictReason;

        private ConflictSeverity severity;

        private List<String> suggestedResolutions;

    }

    /**
     * Document-specific validation result
     */
    @Data
    @Builder
    class DocumentValidationResult {

        private String documentId;

        private DocumentType documentType;

        private boolean isValid;

        private List<ValidationIssue> issues;

        private Map<String, Object> extractedData;

    }

    /**
     * Validation issue
     */
    @Data
    @Builder
    class ValidationIssue {

        private String issueId;

        private String fieldPath;

        private String issueDescription;

        private IssueSeverity severity;

        private String ruleId;

        private Object currentValue;

        private Object expectedValue;

    }

    /**
     * Conflict severity levels
     */
    enum ConflictSeverity {

        CRITICAL("Critical", "Must be resolved before proceeding"),
        WARNING("Warning", "Should be reviewed and resolved"),
        INFO("Information", "Minor inconsistency that may be acceptable");

        private final String displayName;

        private final String description;

        ConflictSeverity(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

    }

    /**
     * Issue severity levels
     */
    enum IssueSeverity {

        ERROR("Error", "Prevents document validation"), WARNING("Warning", "Potential issue that should be reviewed"),
        INFO("Information", "Informational note");

        private final String displayName;

        private final String description;

        IssueSeverity(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

    }

}
package com.cosxai.legalcase.service.legal.impl;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.repository.LegalRuleRepository;
import com.cosxai.legalcase.service.legal.CrossDocumentValidationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Implementation of CrossDocumentValidationService demonstrating the new simplified
 * LegalRuleCategory structure
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CrossDocumentValidationServiceImpl implements CrossDocumentValidationService {

    private final LegalRuleRepository legalRuleRepository;

    @Override
    public CrossDocumentValidationResult validateCrossDocumentConflicts(Profile profile, List<CaseDocument> documents) {
        log.info("Starting cross-document validation for profile: {} with {} documents", profile.getId(),
                documents.size());

        long startTime = System.currentTimeMillis();
        List<DocumentConflict> conflicts = new ArrayList<>();
        List<DocumentValidationResult> documentResults = new ArrayList<>();

        // Get cross-document validation rules
        List<LegalRule> crossDocumentRules = getCrossDocumentValidationRules();
        log.debug("Found {} cross-document validation rules", crossDocumentRules.size());

        // Example: Check name consistency between Passport and Certificate of Sponsorship
        Optional<CaseDocument> passport = documents.stream()
            .filter(doc -> doc.getDocumentType() == DocumentType.PASSPORT)
            .findFirst();

        Optional<CaseDocument> cos = documents.stream()
            .filter(doc -> doc.getDocumentType() == DocumentType.CERTIFICATE_OF_SPONSORSHIP)
            .findFirst();

        if (passport.isPresent() && cos.isPresent()) {
            DocumentConflict nameConflict = validateNameConsistency(passport.get(), cos.get(), profile);
            if (nameConflict != null) {
                conflicts.add(nameConflict);
            }
        }

        // Validate each document individually using document-specific rules
        for (CaseDocument document : documents) {
            DocumentValidationResult result = validateSingleDocument(document, profile);
            documentResults.add(result);
        }

        // Build summary
        String summary = String.format("Validated %d documents. Found %d cross-document conflicts.", documents.size(),
                conflicts.size());

        long validationTime = System.currentTimeMillis() - startTime;

        return CrossDocumentValidationResult.builder()
            .hasConflicts(!conflicts.isEmpty())
            .conflicts(conflicts)
            .documentResults(documentResults)
            .validationSummary(summary)
            .validationTimeMs(validationTime)
            .build();
    }

    @Override
    public FieldConflictResult validateFieldConflict(DocumentType documentType1, DocumentType documentType2,
            String fieldPath, Object value1, Object value2) {
        log.debug("Validating field conflict between {} and {} for field: {}", documentType1, documentType2, fieldPath);

        // Simple string comparison for name fields
        if (fieldPath.contains("name") || fieldPath.contains("Name")) {
            return validateNameField(value1, value2, fieldPath);
        }

        // Date comparison for date fields
        if (fieldPath.contains("date") || fieldPath.contains("Date")) {
            return validateDateField(value1, value2, fieldPath);
        }

        // Default comparison
        return validateGenericField(value1, value2, fieldPath);
    }

    @Override
    public List<LegalRule> getCrossDocumentValidationRules() {
        return legalRuleRepository.findByCategoryAndVisaType(LegalRuleCategory.PROFILE_CONFLICTS.name(), null,
                LocalDate.now());
    }

    @Override
    public List<LegalRule> getDocumentSpecificValidationRules(DocumentType documentType) {
        LegalRuleCategory category = LegalRuleCategory.getByDocumentType(documentType);
        if (category == null) {
            return Collections.emptyList();
        }

        return legalRuleRepository.findByCategoryAndVisaType(category.name(), null, LocalDate.now());
    }

    /**
     * Validate name consistency between passport and Certificate of Sponsorship
     */
    private DocumentConflict validateNameConsistency(CaseDocument passport, CaseDocument cos, Profile profile) {
        try {
            // Extract name from profile data (simplified example)
            Map<String, Object> profileData = profile.getProfileData();
            Object passportName = extractFieldValue(profileData, "passport.personalInfo.fullName");
            Object cosName = extractFieldValue(profileData, "certificateOfSponsorship.applicantName");

            if (passportName != null && cosName != null && !normalizeNameForComparison(passportName.toString())
                .equals(normalizeNameForComparison(cosName.toString()))) {

                return DocumentConflict.builder()
                    .conflictId("NAME_MISMATCH_PASSPORT_COS")
                    .sourceDocumentType(DocumentType.PASSPORT)
                    .targetDocumentType(DocumentType.CERTIFICATE_OF_SPONSORSHIP)
                    .fieldPath("personalInfo.fullName")
                    .sourceValue(passportName)
                    .targetValue(cosName)
                    .conflictDescription("Name in passport does not match name in Certificate of Sponsorship")
                    .severity(ConflictSeverity.CRITICAL)
                    .ruleId("CROSS_DOC_NAME_CONSISTENCY")
                    .build();
            }
        }
        catch (Exception e) {
            log.warn("Error validating name consistency between passport and COS", e);
        }

        return null;
    }

    /**
     * Validate a single document using document-specific rules
     */
    private DocumentValidationResult validateSingleDocument(CaseDocument document, Profile profile) {
        List<ValidationIssue> issues = new ArrayList<>();
        boolean isValid = true;

        // Get document-specific validation rules
        List<LegalRule> rules = getDocumentSpecificValidationRules(document.getDocumentType());

        // Example validation logic for passport
        if (document.getDocumentType() == DocumentType.PASSPORT) {
            ValidationIssue expiryIssue = validatePassportExpiry(document, profile);
            if (expiryIssue != null) {
                issues.add(expiryIssue);
                if (expiryIssue.getSeverity() == IssueSeverity.ERROR) {
                    isValid = false;
                }
            }
        }

        return DocumentValidationResult.builder()
            .documentId(document.getId())
            .documentType(document.getDocumentType())
            .isValid(isValid)
            .issues(issues)
            .extractedData(Collections.emptyMap()) // Would contain actual extracted data
            .build();
    }

    /**
     * Validate passport expiry date
     */
    private ValidationIssue validatePassportExpiry(CaseDocument passport, Profile profile) {
        try {
            Map<String, Object> profileData = profile.getProfileData();
            Object expiryDate = extractFieldValue(profileData, "passport.expiryDate");

            // Simplified validation - passport should be valid for at least 6 months
            if (expiryDate instanceof String) {
                // Parse date and check if it expires within 6 months
                // This is a simplified example
                LocalDate expiry = LocalDate.parse(expiryDate.toString());
                LocalDate sixMonthsFromNow = LocalDate.now().plusMonths(6);

                if (expiry.isBefore(sixMonthsFromNow)) {
                    return ValidationIssue.builder()
                        .issueId("PASSPORT_EXPIRY_WARNING")
                        .fieldPath("passport.expiryDate")
                        .issueDescription("Passport expires within 6 months")
                        .severity(IssueSeverity.WARNING)
                        .ruleId("PASSPORT_VALIDITY_PERIOD")
                        .currentValue(expiryDate)
                        .expectedValue("Date at least 6 months in the future")
                        .build();
                }
            }
        }
        catch (Exception e) {
            log.warn("Error validating passport expiry", e);
        }

        return null;
    }

    /**
     * Validate name field consistency
     */
    private FieldConflictResult validateNameField(Object value1, Object value2, String fieldPath) {
        if (value1 == null || value2 == null) {
            return FieldConflictResult.builder()
                .hasConflict(true)
                .fieldPath(fieldPath)
                .value1(value1)
                .value2(value2)
                .conflictReason("One or both name values are missing")
                .severity(ConflictSeverity.CRITICAL)
                .suggestedResolutions(Arrays.asList("Verify name extraction", "Manual review required"))
                .build();
        }

        String name1 = normalizeNameForComparison(value1.toString());
        String name2 = normalizeNameForComparison(value2.toString());

        if (!name1.equals(name2)) {
            return FieldConflictResult.builder()
                .hasConflict(true)
                .fieldPath(fieldPath)
                .value1(value1)
                .value2(value2)
                .conflictReason("Name values do not match after normalization")
                .severity(ConflictSeverity.CRITICAL)
                .suggestedResolutions(
                        Arrays.asList("Check for spelling variations", "Verify document accuracy", "Manual review"))
                .build();
        }

        return FieldConflictResult.builder()
            .hasConflict(false)
            .fieldPath(fieldPath)
            .value1(value1)
            .value2(value2)
            .conflictReason("Names match")
            .severity(ConflictSeverity.INFO)
            .build();
    }

    /**
     * Validate date field consistency
     */
    private FieldConflictResult validateDateField(Object value1, Object value2, String fieldPath) {
        // Simplified date validation
        return FieldConflictResult.builder()
            .hasConflict(false)
            .fieldPath(fieldPath)
            .value1(value1)
            .value2(value2)
            .conflictReason("Date validation not implemented")
            .severity(ConflictSeverity.INFO)
            .build();
    }

    /**
     * Validate generic field consistency
     */
    private FieldConflictResult validateGenericField(Object value1, Object value2, String fieldPath) {
        boolean hasConflict = !Objects.equals(value1, value2);

        return FieldConflictResult.builder()
            .hasConflict(hasConflict)
            .fieldPath(fieldPath)
            .value1(value1)
            .value2(value2)
            .conflictReason(hasConflict ? "Values do not match" : "Values match")
            .severity(hasConflict ? ConflictSeverity.WARNING : ConflictSeverity.INFO)
            .build();
    }

    /**
     * Extract field value from nested map using dot notation
     */
    private Object extractFieldValue(Map<String, Object> data, String fieldPath) {
        String[] parts = fieldPath.split("\\.");
        Object current = data;

        for (String part : parts) {
            if (current instanceof Map) {
                current = ((Map<?, ?>) current).get(part);
            }
            else {
                return null;
            }
        }

        return current;
    }

    /**
     * Normalize name for comparison (remove extra spaces, convert to lowercase, etc.)
     */
    private String normalizeNameForComparison(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().toLowerCase().replaceAll("\\s+", " ");
    }

}
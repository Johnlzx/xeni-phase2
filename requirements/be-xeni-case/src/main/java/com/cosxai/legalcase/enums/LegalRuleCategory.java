package com.cosxai.legalcase.enums;

import com.cosxai.legalcase.domain.DocumentType;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Legal rule categories organized by document groups and cross-document validation. Each
 * category represents validation rules for specific document types or cross-document
 * conflicts.
 */
public enum LegalRuleCategory {

    // Identity document validation
    IDENTITY_VALIDATION("Identity Validation", "Validation rules for identity documents",
            EnumSet.of(DocumentType.PASSPORT, DocumentType.PREVIOUS_PASSPORT, DocumentType.NATIONAL_IDENTIFICATION_CARD,
                    DocumentType.BIOMETRIC_RESIDENCE_PERMIT, DocumentType.EVISA_SHARE_CODE)),

    // Civil status document validation
    CIVIL_STATUS_VALIDATION("Civil Status Validation", "Validation rules for civil status documents",
            EnumSet.of(DocumentType.BIRTH_CERTIFICATE, DocumentType.MARRIAGE_CERTIFICATE,
                    DocumentType.CIVIL_PARTNERSHIP_CERTIFICATE, DocumentType.DIVORCE_CERTIFICATE,
                    DocumentType.DEATH_CERTIFICATE)),

    // Visa & sponsor document validation
    VISA_SPECIFIC_VALIDATION("Visa Specific Validation", "Validation rules for visa and sponsor documents",
            EnumSet.of(DocumentType.CERTIFICATE_OF_SPONSORSHIP, DocumentType.TUBERCULOSIS_TEST_CERTIFICATE,
                    DocumentType.CRIMINAL_RECORD_CERTIFICATE, DocumentType.LIFE_IN_UK_TEST_CERTIFICATE,
                    DocumentType.INDEFINITE_LEAVE_DOCUMENT)),

    // English language document validation
    ENGLISH_LANGUAGE_VALIDATION("English Language Validation", "Validation rules for English language evidence",
            EnumSet.of(DocumentType.ENGLISH_LANGUAGE_CERTIFICATE, DocumentType.DEGREE_CERTIFICATE,
                    DocumentType.GCSE_A_LEVEL_CERTIFICATE)),

    // Financial document validation
    FINANCIAL_VALIDATION("Financial Validation", "Validation rules for financial documents",
            EnumSet.of(DocumentType.BANK_STATEMENT, DocumentType.BANK_LETTER, DocumentType.PAYSLIP,
                    DocumentType.P60_FORM, DocumentType.P45_FORM, DocumentType.TAX_RETURN_SA302,
                    DocumentType.COMPANY_TAX_RETURN_CT600, DocumentType.DIVIDEND_VOUCHER,
                    DocumentType.PENSION_STATEMENT, DocumentType.BENEFIT_LETTER, DocumentType.INVESTMENT_STATEMENT,
                    DocumentType.SAVINGS_CERTIFICATE, DocumentType.FINANCIAL_SPONSORSHIP_LETTER)),

    // Employment document validation
    EMPLOYMENT_VALIDATION("Employment Validation", "Validation rules for employment documents",
            EnumSet.of(DocumentType.EMPLOYMENT_CONTRACT, DocumentType.EMPLOYMENT_LETTER,
                    DocumentType.EMPLOYER_REFERENCE_LETTER, DocumentType.JOB_DESCRIPTION,
                    DocumentType.PROFESSIONAL_REGISTRATION, DocumentType.REDUNDANCY_LETTER)),

    // Accommodation document validation
    ACCOMMODATION_VALIDATION("Accommodation Validation", "Validation rules for accommodation documents",
            EnumSet.of(DocumentType.TENANCY_AGREEMENT, DocumentType.MORTGAGE_STATEMENT, DocumentType.COUNCIL_TAX_BILL,
                    DocumentType.UTILITY_BILL, DocumentType.LANDLORD_LETTER, DocumentType.LAND_REGISTRY_DOCUMENT,
                    DocumentType.HOTEL_BOOKING_CONFIRMATION)),

    // Qualification document validation
    QUALIFICATION_VALIDATION("Qualification Validation", "Validation rules for qualification documents",
            EnumSet.of(DocumentType.DEGREE_CERTIFICATE, DocumentType.DIPLOMA_CERTIFICATE,
                    DocumentType.ACADEMIC_TRANSCRIPT, DocumentType.PROFESSIONAL_QUALIFICATION)),

    // Business document validation
    BUSINESS_VALIDATION("Business Validation", "Validation rules for business documents",
            EnumSet.of(DocumentType.COMPANY_REGISTRATION, DocumentType.COMPANY_ACCOUNTS, DocumentType.VAT_REGISTRATION,
                    DocumentType.HMRC_CORRESPONDENCE)),

    // Relationship document validation
    RELATIONSHIP_VALIDATION("Relationship Validation", "Validation rules for relationship evidence",
            EnumSet.of(DocumentType.RELATIONSHIP_PHOTOS, DocumentType.COMMUNICATION_RECORDS,
                    DocumentType.JOINT_ADDRESS_EVIDENCE, DocumentType.JOINT_TRAVEL_RECORDS,
                    DocumentType.COHABITATION_PROOF, DocumentType.SPONSOR_PASSPORT)),

    // Medical document validation
    MEDICAL_VALIDATION("Medical Validation", "Validation rules for medical documents",
            EnumSet.noneOf(DocumentType.class)),

    // Supporting document validation (category kept but empty after removal of obsolete
    // types)
    SUPPORTING_VALIDATION("Supporting Document Validation", "Validation rules for supporting documents",
            EnumSet.noneOf(DocumentType.class)),

    // Visitor document validation
    VISITOR_VALIDATION("Visitor Document Validation", "Validation rules for visitor-specific documents",
            EnumSet.of(DocumentType.INVITATION_LETTER, DocumentType.SPONSOR_SUPPORT_LETTER, DocumentType.ITINERARY,
                    DocumentType.FLIGHT_BOOKING, DocumentType.ONWARD_JOURNEY_CONFIRMATION,
                    DocumentType.DESTINATION_COUNTRY_ENTRY_DOCUMENT, DocumentType.COURSE_ACCEPTANCE_LETTER,
                    DocumentType.GMC_NMC_CONFIRMATION, DocumentType.CLINICAL_ATTACHMENT_CONFIRMATION,
                    DocumentType.REGISTRAR_APPOINTMENT, DocumentType.RECEPTION_BOOKING)),

    // Intake form validation (category kept but empty after removal of obsolete types)
    INTAKE_FORM_VALIDATION("Intake Form Validation", "Validation rules for internal questionnaires and forms",
            EnumSet.noneOf(DocumentType.class)),

    // Case notes validation
    CASE_NOTES_VALIDATION("Case Notes Validation", "Validation rules for case notes and strategy documents",
            EnumSet.of(DocumentType.CASE_NOTE)),

    // Other document validation
    OTHER_DOCUMENT_VALIDATION("Other Document Validation", "Validation rules for other document types",
            EnumSet.of(DocumentType.ADDITIONAL_DOCUMENT)),

    // Cross-document conflict detection
    PROFILE_CONFLICTS("Profile Conflicts", "Validation rules for detecting conflicts between different documents",
            EnumSet.noneOf(DocumentType.class)),

    // Legacy categories for backward compatibility
    @Deprecated
    PASSPORT_VALIDATION("Passport Validation", "Validation rules for passport documents",
            EnumSet.of(DocumentType.PASSPORT)),
    @Deprecated
    NATIONAL_ID_VALIDATION("National ID Validation", "Validation rules for national identification cards",
            EnumSet.of(DocumentType.NATIONAL_IDENTIFICATION_CARD)),
    @Deprecated
    COS_VALIDATION("Certificate of Sponsorship Validation", "Validation rules for Certificate of Sponsorship",
            EnumSet.of(DocumentType.CERTIFICATE_OF_SPONSORSHIP)),
    @Deprecated
    TB_CERTIFICATE_VALIDATION("TB Certificate Validation", "Validation rules for tuberculosis test certificates",
            EnumSet.of(DocumentType.TUBERCULOSIS_TEST_CERTIFICATE)),
    @Deprecated
    CRIMINAL_RECORD_VALIDATION("Criminal Record Validation", "Validation rules for criminal record certificates",
            EnumSet.of(DocumentType.CRIMINAL_RECORD_CERTIFICATE));

    private final String displayName;

    private final String description;

    private final Set<DocumentType> associatedDocumentTypes;

    LegalRuleCategory(String displayName, String description, Set<DocumentType> associatedDocumentTypes) {
        this.displayName = displayName;
        this.description = description;
        this.associatedDocumentTypes = Collections.unmodifiableSet(associatedDocumentTypes);
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public Set<DocumentType> getAssociatedDocumentTypes() {
        return associatedDocumentTypes;
    }

    public boolean isAssociatedWith(DocumentType documentType) {
        return associatedDocumentTypes.contains(documentType);
    }

    public boolean isDocumentSpecificCategory() {
        return !associatedDocumentTypes.isEmpty() && this != PROFILE_CONFLICTS;
    }

    public boolean isDeprecatedCategory() {
        try {
            return getClass().getField(this.name()).isAnnotationPresent(Deprecated.class);
        }
        catch (NoSuchFieldException e) {
            return false;
        }
    }

    public static LegalRuleCategory getByDocumentType(DocumentType documentType) {
        if (documentType == null) {
            return null;
        }

        return switch (documentType.getCategory()) {
            case IDENTITY -> IDENTITY_VALIDATION;
            case CIVIL_STATUS -> CIVIL_STATUS_VALIDATION;
            case VISA_SPECIFIC -> VISA_SPECIFIC_VALIDATION;
            case ENGLISH_LANGUAGE -> ENGLISH_LANGUAGE_VALIDATION;
            case FINANCIAL -> FINANCIAL_VALIDATION;
            case EMPLOYMENT -> EMPLOYMENT_VALIDATION;
            case ACCOMMODATION -> ACCOMMODATION_VALIDATION;
            case QUALIFICATION -> QUALIFICATION_VALIDATION;
            case BUSINESS -> BUSINESS_VALIDATION;
            case RELATIONSHIP -> RELATIONSHIP_VALIDATION;
            case MEDICAL -> MEDICAL_VALIDATION;
            case SUPPORTING -> SUPPORTING_VALIDATION;
            case VISITOR -> VISITOR_VALIDATION;
            case INTAKE_FORM -> INTAKE_FORM_VALIDATION;
            case CASE_NOTES -> CASE_NOTES_VALIDATION;
            case UNCLASSIFIED -> OTHER_DOCUMENT_VALIDATION;
            case ADDITIONAL -> OTHER_DOCUMENT_VALIDATION;
        };
    }

    public static LegalRuleCategory[] getActiveCategories() {
        return Arrays.stream(values())
            .filter(category -> !category.isDeprecatedCategory())
            .toArray(LegalRuleCategory[]::new);
    }

    public static LegalRuleCategory[] getDocumentSpecificCategories() {
        return Arrays.stream(values())
            .filter(LegalRuleCategory::isDocumentSpecificCategory)
            .filter(category -> !category.isDeprecatedCategory())
            .toArray(LegalRuleCategory[]::new);
    }

    public static LegalRuleCategory fromDisplayName(String displayName) {
        if (displayName == null) {
            return null;
        }

        for (LegalRuleCategory category : values()) {
            if (category.getDisplayName().equalsIgnoreCase(displayName)) {
                return category;
            }
        }
        return null;
    }

    public boolean supportsIsolatedValidation() {
        return isDocumentSpecificCategory() && this != PROFILE_CONFLICTS;
    }

    public String getFieldPathPrefix() {
        return switch (this) {
            case IDENTITY_VALIDATION -> "identity.";
            case CIVIL_STATUS_VALIDATION -> "civilStatus.";
            case VISA_SPECIFIC_VALIDATION -> "visa.";
            case ENGLISH_LANGUAGE_VALIDATION -> "englishLanguage.";
            case FINANCIAL_VALIDATION -> "financial.";
            case EMPLOYMENT_VALIDATION -> "employment.";
            case ACCOMMODATION_VALIDATION -> "accommodation.";
            case QUALIFICATION_VALIDATION -> "qualification.";
            case BUSINESS_VALIDATION -> "business.";
            case RELATIONSHIP_VALIDATION -> "relationship.";
            case MEDICAL_VALIDATION -> "medical.";
            case SUPPORTING_VALIDATION -> "supporting.";
            case VISITOR_VALIDATION -> "visitor.";
            case INTAKE_FORM_VALIDATION -> "intakeForm.";
            case CASE_NOTES_VALIDATION -> "caseNotes.";
            case OTHER_DOCUMENT_VALIDATION -> "other.";
            case PASSPORT_VALIDATION -> "passport.";
            case NATIONAL_ID_VALIDATION -> "nationalId.";
            case COS_VALIDATION -> "certificateOfSponsorship.";
            case TB_CERTIFICATE_VALIDATION -> "tbCertificate.";
            case CRIMINAL_RECORD_VALIDATION -> "criminalRecord.";
            default -> null;
        };
    }

    public boolean shouldValidateFieldPath(String fieldPath) {
        if (fieldPath == null || fieldPath.isEmpty()) {
            return false;
        }

        String prefix = getFieldPathPrefix();
        if (prefix == null) {
            return false;
        }

        return fieldPath.startsWith(prefix);
    }

    public boolean isExcludedFromValidation() {
        return this == PROFILE_CONFLICTS;
    }

}

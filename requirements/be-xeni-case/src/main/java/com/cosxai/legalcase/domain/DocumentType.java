package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.VisaType;

import java.util.*;

/**
 * Document type enumeration with comprehensive UK visa document types. Based on official
 * UK.gov sources including Appendix FM-SE, Appendix Finance, and visa-specific guidance.
 *
 * @see <a href=
 * "https://www.gov.uk/guidance/immigration-rules/immigration-rules-appendix-fm-se-family-members-specified-evidence">Appendix
 * FM-SE</a>
 * @see <a href=
 * "https://www.gov.uk/guidance/immigration-rules/immigration-rules-appendix-finance">Appendix
 * Finance</a>
 */
public enum DocumentType {

    // ==================== IDENTITY DOCUMENTS ====================
    // Proof of identity and immigration status

    PASSPORT("Passport", DocumentCategory.IDENTITY, "Travel and identity documents", true, "passport", false),
    PREVIOUS_PASSPORT("Previous Passport", DocumentCategory.IDENTITY,
            "Previous travel documents showing immigration history", true, "previousPassport", false),
    NATIONAL_IDENTIFICATION_CARD("National Identification Card", DocumentCategory.IDENTITY,
            "Government-issued ID cards", true, "nationalIdCard", false),
    BIOMETRIC_RESIDENCE_PERMIT("Biometric Residence Permit", DocumentCategory.IDENTITY, "UK BRP cards", true, "brp",
            false),
    EVISA_SHARE_CODE("eVisa Share Code", DocumentCategory.IDENTITY, "Digital visa share codes", false, "evisaShareCode",
            false),

    // ==================== CIVIL STATUS DOCUMENTS ====================
    // Proof of birth, marriage, death, and family relationships

    BIRTH_CERTIFICATE("Birth Certificate", DocumentCategory.CIVIL_STATUS, "Official birth registration documents", true,
            "birthCertificate", false),
    // Disabled for now: ADOPTION_CERTIFICATE
    MARRIAGE_CERTIFICATE("Marriage Certificate", DocumentCategory.CIVIL_STATUS, "Official marriage registration", true,
            "marriageCertificate", false),
    CIVIL_PARTNERSHIP_CERTIFICATE("Civil Partnership Certificate", DocumentCategory.CIVIL_STATUS,
            "Civil partnership registration", true, "civilPartnershipCertificate", false),
    DIVORCE_CERTIFICATE("Divorce Certificate", DocumentCategory.CIVIL_STATUS, "Divorce decree documents", true,
            "divorceCertificate", false),
    DEATH_CERTIFICATE("Death Certificate", DocumentCategory.CIVIL_STATUS, "Death registration documents", true,
            "deathCertificate", false),
    // Disabled for now: DNA_TEST_RESULTS

    // ==================== VISA & SPONSOR DOCUMENTS ====================
    // Home Office and sponsorship-specific documents

    CERTIFICATE_OF_SPONSORSHIP("Certificate of Sponsorship", DocumentCategory.VISA_SPECIFIC,
            "Employer sponsorship certificate", false, "cos", false),
    TUBERCULOSIS_TEST_CERTIFICATE("Tuberculosis Test Certificate", DocumentCategory.VISA_SPECIFIC, "TB test results",
            true, "tbTestCertificate", false),
    // Disabled for now: NHS_SURCHARGE_CONFIRMATION
    CRIMINAL_RECORD_CERTIFICATE("Criminal Record Certificate", DocumentCategory.VISA_SPECIFIC,
            "Police clearance certificates", true, "criminalRecordCertificate", false),
    // Disabled for now: ACRO_CERTIFICATE
    LIFE_IN_UK_TEST_CERTIFICATE("Life in the UK Test Certificate", DocumentCategory.VISA_SPECIFIC,
            "Life in UK test pass certificate", true, "lifeInUkCertificate", false),
    INDEFINITE_LEAVE_DOCUMENT("Indefinite Leave to Remain/Enter Document", DocumentCategory.VISA_SPECIFIC,
            "ILR/ILE grant documents", true, "ilrDocument", false),
    // Disabled for now: CITIZENSHIP_CEREMONY_CONFIRMATION

    // ==================== ENGLISH LANGUAGE DOCUMENTS ====================
    // Proof of English language proficiency

    ENGLISH_LANGUAGE_CERTIFICATE("English Language Certificate (SELT)", DocumentCategory.ENGLISH_LANGUAGE,
            "SELT or other accepted English evidence", true, "englishCertificate", false),
    GCSE_A_LEVEL_CERTIFICATE("GCSE/A-Level Certificate", DocumentCategory.ENGLISH_LANGUAGE,
            "UK secondary education certificates", true, "gcseALevelCertificate", false),

    // ==================== FINANCIAL DOCUMENTS ====================
    // Evidence of income, savings, and financial support

    BANK_STATEMENT("Bank Statement", DocumentCategory.FINANCIAL, "Personal or business bank account statements", true,
            "bankStatement", true),
    BANK_LETTER("Bank Letter", DocumentCategory.FINANCIAL, "Bank confirmation letters", true, "bankLetter", false),
    P60_FORM("P60 Form", DocumentCategory.FINANCIAL, "Annual tax summary from employer", true, "p60", true),
    P45_FORM("P45 Form", DocumentCategory.FINANCIAL, "Employment end tax document", true, "p45", true),
    TAX_RETURN_SA302("Tax Return SA302", DocumentCategory.FINANCIAL, "Self-assessment tax calculation", true, "sa302",
            true),
    COMPANY_TAX_RETURN_CT600("Company Tax Return CT600", DocumentCategory.FINANCIAL, "Company corporation tax return",
            true, "ct600", true),
    DIVIDEND_VOUCHER("Dividend Voucher", DocumentCategory.FINANCIAL, "Dividend payment records", true,
            "dividendVoucher", true),
    PENSION_STATEMENT("Pension Statement", DocumentCategory.FINANCIAL, "Pension income statements", true,
            "pensionStatement", true),
    BENEFIT_LETTER("Benefit Letter", DocumentCategory.FINANCIAL, "Government benefit confirmation", true,
            "benefitLetter", true),
    INVESTMENT_STATEMENT("Investment Statement", DocumentCategory.FINANCIAL, "Investment portfolio statements", true,
            "investmentStatement", true),
    SAVINGS_CERTIFICATE("Savings Certificate", DocumentCategory.FINANCIAL, "Fixed deposit certificates", true,
            "savingsCertificate", false),
    FINANCIAL_SPONSORSHIP_LETTER("Financial Sponsorship Letter", DocumentCategory.FINANCIAL,
            "Third-party financial support letter", true, "financialSponsorshipLetter", false),
    // Disabled for now: STUDENT_LOAN_LETTER

    // ==================== EMPLOYMENT DOCUMENTS ====================
    // Work and professional evidence

    EMPLOYMENT_CONTRACT("Employment Contract", DocumentCategory.EMPLOYMENT, "Work contract documents", true,
            "employmentContract", false),
    EMPLOYMENT_LETTER("Employment Letter", DocumentCategory.EMPLOYMENT, "Employer confirmation letters", true,
            "employmentLetter", false),
    EMPLOYER_REFERENCE_LETTER("Employer Reference Letter", DocumentCategory.EMPLOYMENT, "Work reference letters", true,
            "employerReferenceLetter", false),
    JOB_DESCRIPTION("Job Description", DocumentCategory.EMPLOYMENT, "Role and responsibilities description", true,
            "jobDescription", false),
    PROFESSIONAL_REGISTRATION("Professional Registration", DocumentCategory.EMPLOYMENT,
            "Professional body registration", true, "professionalRegistration", false),
    REDUNDANCY_LETTER("Redundancy Letter", DocumentCategory.EMPLOYMENT, "Redundancy notification", true,
            "redundancyLetter", false),
    PAYSLIP("Payslip", DocumentCategory.EMPLOYMENT, "Salary payment records", true, "payslip", true),

    // ==================== ACCOMMODATION DOCUMENTS ====================
    // Housing and address evidence

    TENANCY_AGREEMENT("Tenancy Agreement", DocumentCategory.ACCOMMODATION, "Rental contracts", true, "tenancyAgreement",
            false),
    MORTGAGE_STATEMENT("Mortgage Statement", DocumentCategory.ACCOMMODATION, "Home loan statements", true,
            "mortgageStatement", true),
    COUNCIL_TAX_BILL("Council Tax Bill", DocumentCategory.ACCOMMODATION, "Council tax payment records", true,
            "councilTaxBill", true),
    UTILITY_BILL("Utility Bill", DocumentCategory.ACCOMMODATION, "Gas, electric, water bills", true, "utilityBill",
            true),
    LANDLORD_LETTER("Landlord Letter", DocumentCategory.ACCOMMODATION, "Landlord accommodation letter", true,
            "landlordLetter", false),
    LAND_REGISTRY_DOCUMENT("Land Registry Document", DocumentCategory.ACCOMMODATION, "Property ownership records", true,
            "landRegistryDocument", false),
    HOTEL_BOOKING_CONFIRMATION("Hotel Booking Confirmation", DocumentCategory.ACCOMMODATION,
            "Hotel reservation confirmation (typically for transit)", true, "hotelBookingConfirmation", false),

    // ==================== QUALIFICATION DOCUMENTS ====================
    // Education and qualification evidence

    DEGREE_CERTIFICATE("Degree Certificate", DocumentCategory.QUALIFICATION,
            "University degree certificates (including UK degrees)", true, "degreeCertificate", false),
    DIPLOMA_CERTIFICATE("Diploma Certificate", DocumentCategory.QUALIFICATION, "Diploma certificates", true,
            "diplomaCertificate", false),
    ACADEMIC_TRANSCRIPT("Academic Transcript", DocumentCategory.QUALIFICATION, "Academic records and grades", true,
            "academicTranscript", false),
    PROFESSIONAL_QUALIFICATION("Professional Qualification Certificate", DocumentCategory.QUALIFICATION,
            "Professional certifications", true, "professionalQualification", false),

    // ==================== BUSINESS DOCUMENTS ====================
    // Self-employment and business evidence

    COMPANY_REGISTRATION("Company Registration Certificate", DocumentCategory.BUSINESS, "Companies House registration",
            true, "companyRegistration", false),
    COMPANY_ACCOUNTS("Company Accounts", DocumentCategory.BUSINESS, "Annual company accounts", true, "companyAccounts",
            true),
    // Disabled for now: BUSINESS_PLAN
    VAT_REGISTRATION("VAT Registration Certificate", DocumentCategory.BUSINESS, "VAT registration confirmation", true,
            "vatRegistration", false),
    HMRC_CORRESPONDENCE("HMRC Correspondence", DocumentCategory.BUSINESS, "Tax authority letters", true,
            "hmrcCorrespondence", false),

    // ==================== RELATIONSHIP DOCUMENTS ====================
    // For spouse/partner/family visas

    RELATIONSHIP_PHOTOS("Relationship Photos", DocumentCategory.RELATIONSHIP, "Photos evidencing relationship", true,
            "relationshipPhotos", false),
    COMMUNICATION_RECORDS("Communication Records", DocumentCategory.RELATIONSHIP, "Messages, emails, call logs", true,
            "communicationRecords", false),
    JOINT_ADDRESS_EVIDENCE("Joint Address Evidence", DocumentCategory.RELATIONSHIP, "Shared address documents", true,
            "jointAddressEvidence", false),
    JOINT_TRAVEL_RECORDS("Joint Travel Records", DocumentCategory.RELATIONSHIP, "Travel together evidence", true,
            "jointTravelRecords", false),
    COHABITATION_PROOF("Cohabitation Proof", DocumentCategory.RELATIONSHIP, "Living together evidence", true,
            "cohabitationProof", false),
    SPONSOR_PASSPORT("Sponsor Passport", DocumentCategory.RELATIONSHIP, "UK sponsor passport or residence document",
            true, "sponsorPassport", false),

    // ==================== MEDICAL DOCUMENTS ====================
    // Health-related evidence

    // Disabled for now: MEDICAL_REPORT
    // Disabled for now: VACCINATION_RECORDS

    // ==================== VISITOR DOCUMENTS ====================
    // Documents specific to Standard Visitor, Marriage Visitor, and Transit visas

    INVITATION_LETTER("Invitation Letter", DocumentCategory.VISITOR, "Host invitation letters", true,
            "invitationLetter", false),
    SPONSOR_SUPPORT_LETTER("Sponsor Support Letter", DocumentCategory.VISITOR, "Financial support letters", true,
            "sponsorSupportLetter", false),
    ITINERARY("Itinerary/Travel Plan", DocumentCategory.VISITOR, "Travel plans and schedule", true, "itinerary", false),
    FLIGHT_BOOKING("Flight Booking Confirmation", DocumentCategory.VISITOR,
            "Flight reservations (required for transit)", true, "flightBooking", false),
    ONWARD_JOURNEY_CONFIRMATION("Onward Journey Confirmation", DocumentCategory.VISITOR,
            "Confirmed onward journey within 48 hours", true, "onwardJourneyConfirmation", false),
    DESTINATION_COUNTRY_ENTRY_DOCUMENT("Destination Country Entry Document", DocumentCategory.VISITOR,
            "Visa or residence permit for the destination country (transit)", true, "destinationCountryEntryDocument",
            false),
    COURSE_ACCEPTANCE_LETTER("Course Acceptance Letter", DocumentCategory.VISITOR, "Short course acceptance", true,
            "courseAcceptanceLetter", false),
    GMC_NMC_CONFIRMATION("GMC/NMC Confirmation Letter", DocumentCategory.VISITOR, "Medical registration confirmation",
            false, "gmcNmcConfirmation", false),
    CLINICAL_ATTACHMENT_CONFIRMATION("Clinical Attachment Confirmation", DocumentCategory.VISITOR,
            "Clinical observation placement", false, "clinicalAttachmentConfirmation", false),
    REGISTRAR_APPOINTMENT("Registrar Appointment Confirmation", DocumentCategory.VISITOR, "Marriage registrar booking",
            true, "registrarAppointment", false),
    RECEPTION_BOOKING("Reception Booking Confirmation", DocumentCategory.VISITOR, "Wedding reception booking", true,
            "receptionBooking", false),

    // ==================== CASE NOTES ====================
    // Internal case notes and strategy documents from lawyers

    CASE_NOTE("Case Note", DocumentCategory.CASE_NOTES, "Lawyer case notes and strategy assessment", false, "caseNote",
            false),

    // ==================== UNCLASSIFIED ====================
    // Fallback for documents that couldn't be classified

    UNCLASSIFIED("Unclassified", DocumentCategory.UNCLASSIFIED, "Documents pending classification", false,
            "unclassified", false),

    // ==================== OTHER ====================
    // Fallback for classified but miscellaneous documents

    ADDITIONAL_DOCUMENT("Additional Documents", DocumentCategory.ADDITIONAL, "Other supporting documents", true,
            "additionalDocument", false);

    private final String displayName;

    private final DocumentCategory category;

    private final String description;

    private final boolean userCreatable;

    /**
     * CamelCase name used for file naming convention. Example: "bankStatement",
     * "passport", "brp"
     */
    private final String camelCaseName;

    /**
     * Whether this document type requires a date suffix (MMYY) in naming. True for
     * time-sensitive documents like bank statements, payslips. False for identity
     * documents like passports.
     */
    private final boolean dateRequired;

    DocumentType(String displayName, DocumentCategory category, String description, boolean userCreatable,
            String camelCaseName, boolean dateRequired) {
        this.displayName = displayName;
        this.category = category;
        this.description = description;
        this.userCreatable = userCreatable;
        this.camelCaseName = camelCaseName;
        this.dateRequired = dateRequired;
    }

    /**
     * Get all document types required for a specific visa type. Based on official UK.gov
     * guidance for each visa route.
     * @param visaType The visa type to check
     * @return Set of required document types
     */
    public static Set<DocumentType> getRequiredDocumentsForVisa(VisaType visaType) {
        if (visaType == null) {
            return Collections.emptySet();
        }

        return switch (visaType) {
            case NATURALISATION -> EnumSet.of(
                    // Identity
                    PASSPORT, PREVIOUS_PASSPORT, BIRTH_CERTIFICATE, BIOMETRIC_RESIDENCE_PERMIT,
                    // Citizenship requirements
                    LIFE_IN_UK_TEST_CERTIFICATE, ENGLISH_LANGUAGE_CERTIFICATE, INDEFINITE_LEAVE_DOCUMENT,
                    // Security checks
                    CRIMINAL_RECORD_CERTIFICATE);

            case SKILLED_WORKER -> EnumSet.of(
                    // Identity
                    PASSPORT, NATIONAL_IDENTIFICATION_CARD,
                    // Sponsorship
                    CERTIFICATE_OF_SPONSORSHIP,
                    // Language
                    ENGLISH_LANGUAGE_CERTIFICATE,
                    // Conditional
                    TUBERCULOSIS_TEST_CERTIFICATE, CRIMINAL_RECORD_CERTIFICATE,
                    // Financial (if not employer-sponsored)
                    BANK_STATEMENT);

            case PARTNER_OUTSIDE_UK_VISA, PARTNER_IN_UK_VISA -> EnumSet.of(
                    // Identity
                    PASSPORT, PREVIOUS_PASSPORT, BIOMETRIC_RESIDENCE_PERMIT,
                    // Civil status
                    MARRIAGE_CERTIFICATE, CIVIL_PARTNERSHIP_CERTIFICATE, DIVORCE_CERTIFICATE,
                    // Language
                    ENGLISH_LANGUAGE_CERTIFICATE,
                    // Financial (6+ months of evidence)
                    BANK_STATEMENT, PAYSLIP, P60_FORM, EMPLOYMENT_LETTER, TAX_RETURN_SA302,
                    // Accommodation
                    TENANCY_AGREEMENT, MORTGAGE_STATEMENT, COUNCIL_TAX_BILL, UTILITY_BILL,
                    // Relationship evidence
                    RELATIONSHIP_PHOTOS, COMMUNICATION_RECORDS, JOINT_ADDRESS_EVIDENCE, COHABITATION_PROOF,
                    SPONSOR_PASSPORT,
                    // Conditional
                    TUBERCULOSIS_TEST_CERTIFICATE);

            case VISITOR_VISA -> EnumSet.of(
                    // Identity
                    PASSPORT,
                    // Financial (visitor's own or sponsor's)
                    BANK_STATEMENT, EMPLOYMENT_LETTER,
                    // Visitor-specific (depending on purpose)
                    INVITATION_LETTER, SPONSOR_SUPPORT_LETTER, ITINERARY,
                    // Conditional
                    TUBERCULOSIS_TEST_CERTIFICATE);

            default -> EnumSet.of(PASSPORT, NATIONAL_IDENTIFICATION_CARD);
        };
    }

    /**
     * Check if this document type requires OCR extraction. Documents in
     * getUploadOnlyTypes() only need storage without processing.
     * @return true if OCR extraction is required, false for upload-only
     */
    public boolean requiresExtraction() {
        return true;
    }

    /**
     * Get all document types in a specific category
     * @param category The document category to filter by
     * @return Set of document types in the specified category
     */
    public static Set<DocumentType> getDocumentsByCategory(DocumentCategory category) {
        return Arrays.stream(values())
            .filter(doc -> doc.getCategory() == category)
            .collect(HashSet::new, HashSet::add, HashSet::addAll);
    }

    /**
     * Get all document types required for a specific visa type, grouped by document
     * category
     * @param visaType The visa type to check
     * @return Map of document categories to their required document types
     */
    public static Map<DocumentCategory, Set<DocumentType>> getRequiredDocumentsByCategory(VisaType visaType) {
        Map<DocumentCategory, Set<DocumentType>> result = new EnumMap<>(DocumentCategory.class);
        Set<DocumentType> requiredDocs = getRequiredDocumentsForVisa(visaType);

        for (DocumentType doc : requiredDocs) {
            result.computeIfAbsent(doc.getCategory(), k -> EnumSet.noneOf(DocumentType.class)).add(doc);
        }

        return result;
    }

    public String getDisplayName() {
        return displayName;
    }

    public DocumentCategory getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public boolean isUserCreatable() {
        return userCreatable;
    }

    /**
     * Get the camelCase name for file naming convention. Example: "bankStatement",
     * "passport", "brp"
     * @return CamelCase name for this document type
     */
    public String getCamelCaseName() {
        return camelCaseName;
    }

    /**
     * Check if this document type requires a date suffix in naming.
     * @return true if MMYY suffix should be added, false otherwise
     */
    public boolean isDateRequired() {
        return dateRequired;
    }

    /**
     * Get all user-creatable document types. These types can be manually selected by
     * users to create document groups.
     * @return List of user-creatable document types
     */
    public static List<DocumentType> getUserCreatableTypes() {
        return Arrays.stream(values()).filter(DocumentType::isUserCreatable).toList();
    }

    /**
     * Get user-creatable document types appropriate for a specific visa type. Returns
     * document types filtered by categories relevant to the visa type, sorted by category
     * display order and then by display name.
     * @param visaType The visa type (can be null for common types only)
     * @return List of document types appropriate for the visa type
     */
    public static List<DocumentType> getDocumentTypesForVisa(VisaType visaType) {
        // Get categories appropriate for this visa type
        Set<DocumentCategory> relevantCategories = new HashSet<>(
                DocumentCategory.getTemplateCategoriesForVisa(visaType));

        // Filter user-creatable types by relevant categories
        return Arrays.stream(values())
            .filter(DocumentType::isUserCreatable)
            .filter(dt -> relevantCategories.contains(dt.getCategory()))
            .sorted(Comparator.comparingInt((DocumentType dt) -> dt.getCategory().getDisplayOrder())
                .thenComparing(DocumentType::getDisplayName))
            .toList();
    }

    /**
     * Check if this document type is required for a specific visa type
     * @param visaType The visa type to check
     * @return true if the document is required, false otherwise
     */
    public boolean isRequiredForVisa(VisaType visaType) {
        return getRequiredDocumentsForVisa(visaType).contains(this);
    }

    /**
     * Get the corresponding legal rule category for this document type. Domain logic:
     * Delegates to LegalRuleCategory's existing mapping to prevent cross-document chain
     * reactions.
     * @return LegalRuleCategory for isolated validation
     */
    public LegalRuleCategory getValidationCategory() {
        return LegalRuleCategory.getByDocumentType(this);
    }

    /**
     * Check if this document type should trigger isolated validation (prevent chain
     * reactions). Domain rule: All document types except OTHER should use isolated
     * validation.
     * @return true if isolated validation should be used
     */
    public boolean requiresIsolatedValidation() {
        return this != ADDITIONAL_DOCUMENT;
    }

    /**
     * Document category for better organization and visa requirements management. Based
     * on UK.gov document categories.
     *
     * Design: - isCommonCategory=true: Universal categories shown regardless of visa type
     * - displayOrder: Ordering when shown in UI - Use
     * getTemplateCategoriesForVisa(VisaType) to get appropriate categories
     */
    public enum DocumentCategory {

        // Common categories - shown regardless of visa type
        IDENTITY("Identity Documents", "Passport, ID cards, BRP", true, 1),
        FINANCIAL("Financial Documents", "Bank statements, payslips, tax returns", true, 2),

        // Visa-specific categories - shown based on visa type
        CIVIL_STATUS("Civil Status Documents", "Birth, marriage, divorce certificates", false, 3),
        ENGLISH_LANGUAGE("English Language Documents", "IELTS, SELT certificates", false, 4),
        EMPLOYMENT("Employment Documents", "Employment letters, contracts", false, 5),
        ACCOMMODATION("Accommodation Documents", "Utility bills, tenancy agreements", false, 6),
        RELATIONSHIP("Relationship Documents", "Photos, communication records", false, 7),
        QUALIFICATION("Qualification Documents", "Degrees, transcripts", false, 8),
        VISA_SPECIFIC("Visa & Sponsor Documents", "CoS, CAS, ILR documents", false, 9),
        VISITOR("Visitor Documents", "Itinerary, invitation letters", false, 10),
        SUPPORTING("Supporting Documents", "Referee statements, references", false, 11),
        BUSINESS("Business Documents", "Company registration, accounts", false, 12),
        MEDICAL("Medical Documents", "TB test, health records", false, 13),

        // Internal categories - not shown as templates
        CASE_NOTES("Case Notes", "Lawyer case notes and strategy", false, 14),
        INTAKE_FORM("Intake Forms", "Client intake forms", false, 0),
        UNCLASSIFIED("Unclassified", "Documents pending classification", false, 0),

        // Catch-all - always shown as last option
        ADDITIONAL("Additional Documents", "Other supporting documents", true, 99);

        private final String displayName;

        private final String description;

        private final boolean isCommonCategory;

        private final int displayOrder;

        DocumentCategory(String displayName, String description, boolean isCommonCategory, int displayOrder) {
            this.displayName = displayName;
            this.description = description;
            this.isCommonCategory = isCommonCategory;
            this.displayOrder = displayOrder;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        /**
         * Check if this is a common category shown regardless of visa type.
         */
        public boolean isCommonCategory() {
            return isCommonCategory;
        }

        /**
         * @deprecated Use {@link #isCommonCategory()} instead
         */
        @Deprecated
        public boolean isTemplateCategory() {
            return isCommonCategory;
        }

        public int getDisplayOrder() {
            return displayOrder;
        }

        /**
         * Get template categories for a specific visa type. When visaType is null,
         * returns only common categories.
         * @param visaType The visa type (can be null)
         * @return List of categories appropriate for the visa type, sorted by
         * displayOrder
         */
        public static List<DocumentCategory> getTemplateCategoriesForVisa(VisaType visaType) {
            List<DocumentCategory> categories;

            if (visaType == null) {
                // No visa type specified - show only common categories
                categories = List.of(IDENTITY, FINANCIAL, ADDITIONAL);
            }
            else {
                categories = switch (visaType) {
                    case SKILLED_WORKER ->
                        List.of(IDENTITY, FINANCIAL, ENGLISH_LANGUAGE, QUALIFICATION, VISA_SPECIFIC, ADDITIONAL);
                    case VISITOR_VISA -> List.of(IDENTITY, FINANCIAL, VISITOR, ACCOMMODATION, ADDITIONAL);
                    case NATURALISATION ->
                        List.of(IDENTITY, CIVIL_STATUS, ENGLISH_LANGUAGE, VISA_SPECIFIC, SUPPORTING, ADDITIONAL);
                    case PARTNER_OUTSIDE_UK_VISA, PARTNER_IN_UK_VISA -> List.of(IDENTITY, FINANCIAL, CIVIL_STATUS,
                            ENGLISH_LANGUAGE, EMPLOYMENT, ACCOMMODATION, RELATIONSHIP, ADDITIONAL);
                    default -> List.of(IDENTITY, FINANCIAL, ADDITIONAL);
                };
            }

            // Return sorted by displayOrder
            return categories.stream().sorted(Comparator.comparingInt(DocumentCategory::getDisplayOrder)).toList();
        }

        /**
         * Get common categories that should always be shown.
         * @deprecated Use {@link #getTemplateCategoriesForVisa(VisaType)} with null
         * instead
         */
        @Deprecated
        public static List<DocumentCategory> getTemplateCategories() {
            return getTemplateCategoriesForVisa(null);
        }

    }

}

package com.cosxai.legalcase.service.workflow.node.ocr;

import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.repository.ProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Extracts profile context for OCR to help LLM make better decisions. Provides existing
 * profile data (e.g., from passport) to help determine if new information should be
 * classified as "other" (different from official).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProfileContextExtractor {

    private final ProfileRepository profileRepository;

    /**
     * Extract profile context for OCR processing.
     * @param caseId The case ID
     * @return Map containing relevant profile context fields
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> extractForOcr(String caseId) {
        Map<String, Object> context = new LinkedHashMap<>();

        try {
            Profile profile = profileRepository.findByCaseId(caseId).orElse(null);
            if (profile == null || profile.getProfileData() == null || profile.getProfileData().isEmpty()) {
                log.debug("No existing profile data for case {} to use as OCR context", caseId);
                return context;
            }

            Map<String, Object> profileData = profile.getProfileData();

            // Extract personalDetails for name comparison
            extractPersonalDetailsContext(profileData, context);

            // Extract identityDocuments for ID card comparison
            extractIdentityDocumentsContext(profileData, context);

            // Extract finance-related context for public funds disambiguation
            extractFinanceContext(profileData, context);

            if (!context.isEmpty()) {
                log.info("Extracted profile context for OCR: {} top-level sections for case {}", context.size(),
                        caseId);
            }

        }
        catch (Exception e) {
            log.warn("Failed to extract profile context for OCR, case {}: {}", caseId, e.getMessage());
        }

        return context;
    }

    @SuppressWarnings("unchecked")
    private void extractPersonalDetailsContext(Map<String, Object> profileData, Map<String, Object> context) {
        Map<String, Object> personalDetails = (Map<String, Object>) profileData.get("personalDetails");
        if (personalDetails == null) {
            return;
        }

        Map<String, Object> personalContext = new LinkedHashMap<>();

        // Official name from passport - critical for "otherName" determination
        addIfPresent(personalContext, "fullNameAsOnPassport", personalDetails.get("fullNameAsOnPassport"));
        addIfPresent(personalContext, "givenName", personalDetails.get("givenName"));
        addIfPresent(personalContext, "familyName", personalDetails.get("familyName"));

        // Nationality for "otherNationality" determination
        addIfPresent(personalContext, "countryOfNationality", personalDetails.get("countryOfNationality"));

        // Date of birth for verification
        addIfPresent(personalContext, "dateOfBirth", personalDetails.get("dateOfBirth"));

        if (!personalContext.isEmpty()) {
            context.put("personalDetails", personalContext);
        }
    }

    @SuppressWarnings("unchecked")
    private void extractIdentityDocumentsContext(Map<String, Object> profileData, Map<String, Object> context) {
        Map<String, Object> identityDocuments = (Map<String, Object>) profileData.get("identityDocuments");
        if (identityDocuments == null) {
            return;
        }

        Map<String, Object> idContext = new LinkedHashMap<>();

        // Passport info
        Map<String, Object> passport = (Map<String, Object>) identityDocuments.get("passport");
        if (passport != null) {
            Map<String, Object> passportContext = new LinkedHashMap<>();
            addIfPresent(passportContext, "passportNumber", passport.get("passportNumber"));
            if (!passportContext.isEmpty()) {
                idContext.put("passport", passportContext);
            }
        }

        // Check if national ID card already exists
        Boolean hasNationalIdCard = (Boolean) identityDocuments.get("hasNationalIdentityCard");
        if (hasNationalIdCard != null) {
            idContext.put("hasNationalIdentityCard", hasNationalIdCard);
        }

        if (!idContext.isEmpty()) {
            context.put("identityDocuments", idContext);
        }
    }

    /**
     * Extract finance-related context to help distinguish between applicant and sponsor
     * public funds. Provides context about: - Applicant's public funds history (if
     * already extracted) - Sponsor information (name, public funds income)
     */
    @SuppressWarnings("unchecked")
    private void extractFinanceContext(Map<String, Object> profileData, Map<String, Object> context) {
        Map<String, Object> financeContext = new LinkedHashMap<>();

        // Extract applicant's public funds history if already exists
        Map<String, Object> applicantPublicFunds = (Map<String, Object>) profileData.get("applicantPublicFunds");
        if (applicantPublicFunds != null && !applicantPublicFunds.isEmpty()) {
            Map<String, Object> publicFundsContext = new LinkedHashMap<>();
            addIfPresent(publicFundsContext, "receivedPublicFunds", applicantPublicFunds.get("receivedPublicFunds"));

            Object publicFundRecords = applicantPublicFunds.get("publicFundRecords");
            if (publicFundRecords instanceof List && !((List<?>) publicFundRecords).isEmpty()) {
                publicFundsContext.put("hasRecords", true);
                publicFundsContext.put("recordCount", ((List<?>) publicFundRecords).size());
            }

            if (!publicFundsContext.isEmpty()) {
                financeContext.put("applicantPublicFunds", publicFundsContext);
            }
        }

        // Extract sponsor information to help identify sponsor-related questions
        Map<String, Object> sponsor = (Map<String, Object>) profileData.get("sponsor");
        if (sponsor != null && !sponsor.isEmpty()) {
            Map<String, Object> sponsorContext = new LinkedHashMap<>();

            // Sponsor name for identification
            Map<String, Object> sponsorName = (Map<String, Object>) sponsor.get("name");
            if (sponsorName != null) {
                Object givenName = sponsorName.get("givenName");
                Object familyName = sponsorName.get("familyName");
                if (givenName != null && familyName != null) {
                    sponsorContext.put("sponsorName", givenName + " " + familyName);
                }
            }

            // Sponsor's public funds income if already extracted
            Map<String, Object> sponsorFinance = (Map<String, Object>) sponsor.get("sponsorFinance");
            if (sponsorFinance != null) {
                Map<String, Object> publicFundsIncome = (Map<String, Object>) sponsorFinance.get("publicFundsIncome");
                if (publicFundsIncome != null && !publicFundsIncome.isEmpty()) {
                    Map<String, Object> publicFundsIncomeContext = new LinkedHashMap<>();
                    addIfPresent(publicFundsIncomeContext, "receivesPublicFunds",
                            publicFundsIncome.get("receivesPublicFunds"));

                    // Check if any benefit categories exist
                    if (publicFundsIncome.get("familyHelp") != null || publicFundsIncome.get("incomeHelp") != null) {
                        publicFundsIncomeContext.put("hasBenefitDetails", true);
                    }

                    if (!publicFundsIncomeContext.isEmpty()) {
                        sponsorContext.put("publicFundsIncome", publicFundsIncomeContext);
                    }
                }

                // Sponsor's permitted benefits if already extracted
                Map<String, Object> permittedBenefits = (Map<String, Object>) sponsorFinance.get("permittedBenefits");
                if (permittedBenefits != null && !permittedBenefits.isEmpty()) {
                    Map<String, Object> permittedBenefitsContext = new LinkedHashMap<>();

                    Object selectedBenefits = permittedBenefits.get("selectedBenefits");
                    if (selectedBenefits instanceof List && !((List<?>) selectedBenefits).isEmpty()) {
                        permittedBenefitsContext.put("hasBenefits", true);
                        permittedBenefitsContext.put("benefitCount", ((List<?>) selectedBenefits).size());
                        // Include benefit types for reference
                        permittedBenefitsContext.put("selectedBenefits", selectedBenefits);
                    }

                    if (!permittedBenefitsContext.isEmpty()) {
                        sponsorContext.put("permittedBenefits", permittedBenefitsContext);
                    }
                }
            }

            if (!sponsorContext.isEmpty()) {
                financeContext.put("sponsor", sponsorContext);
            }
        }

        if (!financeContext.isEmpty()) {
            context.put("financeContext", financeContext);
            log.debug("Extracted finance context with {} sections", financeContext.size());
        }
    }

    private void addIfPresent(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            if (value instanceof String && ((String) value).isBlank()) {
                return;
            }
            target.put(key, value);
        }
    }

}

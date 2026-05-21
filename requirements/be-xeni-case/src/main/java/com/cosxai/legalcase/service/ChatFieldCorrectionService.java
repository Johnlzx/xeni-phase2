package com.cosxai.legalcase.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.ProfileFieldUpdateRequest;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.legal.LegalValidationEngine;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.util.JsonParsingUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * AI-native chat field correction service with streaming support Processes natural
 * language messages to intelligently update profile fields
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ChatFieldCorrectionService {

    private final ProfileService profileService;

    private final LegalValidationEngine legalValidationEngine;

    private final PromptExecutionService promptExecutionService;

    private final LegalCaseRepository legalCaseRepository;

    private final ObjectMapper objectMapper;

    // Virtual thread executor for async operations
    @Qualifier("virtualExecutor")
    private final Executor executor;

    /**
     * Process user message for potential field corrections (existing non-streaming
     * method) This is the single entry point for AI-native field correction
     */
    public ConversationMessageDto processFieldCorrection(String caseId, String userMessage, String userId) {
        log.info("Processing field correction for case: {} - message: {}", caseId, userMessage);

        try {
            // 1. Get current context
            FieldCorrectionContext context = buildContext(caseId);

            // 2. AI analysis using existing prompt service
            FieldCorrectionAnalysis analysis = analyzeMessageWithAI(userMessage, context);

            if (!analysis.isFieldCorrection()) {
                return createNormalResponse(analysis.getResponseMessage());
            }

            // 3. Apply corrections using existing profile service
            List<AppliedCorrection> appliedCorrections = applyCorrections(caseId, analysis.getCorrections());

            // 4. Trigger isolated revalidation for affected fields only
            for (FieldCorrection correction : analysis.getCorrections()) {
                triggerIsolatedRevalidation(caseId, correction.getFieldPath());
            }

            // 5. Create response message
            return createCorrectionResponse(analysis, appliedCorrections);

        }
        catch (Exception e) {
            log.error("Error processing field correction for case: {}", caseId, e);
            return createErrorResponse(
                    "Sorry, I encountered an error while processing your message. Please try again.");
        }
    }

    /**
     * NEW: Streaming field correction processing with real-time feedback
     */
    public void processFieldCorrectionStream(String caseId, String userMessage, String userId,
            Consumer<String> chunkCallback, Consumer<ConversationMessageDto> resultCallback) {

        log.info("Processing streaming field correction for case: {} - message: {}", caseId, userMessage);

        // Use TTL-aware executor instead of ForkJoinPool.commonPool
        // The executor is already wrapped with TTL, so no need for TtlRunnable.get()
        CompletableFuture.runAsync(() -> {
            try {
                // 1. Get current context
                chunkCallback.accept("Analyzing your message");
                FieldCorrectionContext context = buildContext(caseId);

                chunkCallback.accept(" and checking current profile data...\n\n");

                // 2. Streaming AI analysis
                FieldCorrectionAnalysis analysis = analyzeMessageWithAIStream(userMessage, context, chunkCallback);

                if (!analysis.isFieldCorrection()) {
                    resultCallback.accept(createNormalResponse(analysis.getResponseMessage()));
                    return;
                }

                chunkCallback.accept("\n\n✅ **Found field corrections to apply:**\n\n");

                // 3. Apply corrections with progress feedback
                List<AppliedCorrection> corrections = applyCorrectionsWithProgress(caseId, analysis.getCorrections(),
                        chunkCallback);

                chunkCallback.accept("\n🔄 **Running validation checks...**\n");

                // 4. Trigger isolated revalidation for affected fields only
                for (FieldCorrection correction : analysis.getCorrections()) {
                    triggerIsolatedRevalidation(caseId, correction.getFieldPath());
                }

                chunkCallback.accept("\n");

                // 5. Return final result
                resultCallback.accept(createCorrectionResponse(analysis, corrections));

            }
            catch (Exception e) {
                log.error("Error in streaming field correction", e);
                resultCallback.accept(createErrorResponse("Processing failed: " + e.getMessage()));
            }
        }, executor);
    }

    /**
     * Build context for AI analysis
     */
    private FieldCorrectionContext buildContext(String caseId) {
        // Don't catch exceptions here - let them propagate to main error handler
        // Get profile data
        Optional<Profile> profileOpt = profileService.getProfileByCaseId(caseId);
        Map<String, Object> profileData = profileOpt.map(Profile::getProfileData).orElse(new HashMap<>());

        // Get validation issues (simplified)
        Map<String, Object> validationContext = buildValidationContext(caseId);

        return FieldCorrectionContext.builder()
            .profileData(profileData)
            .conflicts(new ArrayList<>())
            .validationContext(validationContext)
            .build();
    }

    /**
     * Use AI to analyze user message for field corrections (existing method)
     */
    private FieldCorrectionAnalysis analyzeMessageWithAI(String userMessage, FieldCorrectionContext context) {
        try {
            // Build prompt using existing template service
            Map<String, Object> promptParams = new HashMap<>();
            promptParams.put("userMessage", userMessage);
            promptParams.put("profileData", objectMapper.writeValueAsString(context.getProfileData()));
            promptParams.put("validationContext", objectMapper.writeValueAsString(context.getValidationContext()));

            // Execute AI analysis
            String aiResponse = promptExecutionService.executePrompt("Field Correction Analysis", promptParams)
                .getContent();

            // Parse AI response
            return parseAIResponse(aiResponse);

        }
        catch (Exception e) {
            log.error("Error in AI analysis", e);
            return FieldCorrectionAnalysis.builder()
                .isFieldCorrection(false)
                .confidence(0.0)
                .responseMessage("I couldn't understand your message. Could you please rephrase?")
                .corrections(new ArrayList<>())
                .build();
        }
    }

    /**
     * NEW: Streaming AI analysis with real-time feedback
     */
    private FieldCorrectionAnalysis analyzeMessageWithAIStream(String userMessage, FieldCorrectionContext context,
            Consumer<String> chunkCallback) {
        try {
            chunkCallback.accept("I understand you want to ");

            // Build prompt parameters
            Map<String, Object> promptParams = new HashMap<>();
            promptParams.put("userMessage", userMessage);
            promptParams.put("profileData", objectMapper.writeValueAsString(context.getProfileData()));
            promptParams.put("conflicts", objectMapper.writeValueAsString(context.getConflicts()));
            promptParams.put("validationContext", objectMapper.writeValueAsString(context.getValidationContext()));

            // Use streaming prompt execution - fallback to regular execution for now
            String aiResponse;
            try {
                aiResponse = promptExecutionService.executePromptWithStreaming("Field Correction Analysis",
                        promptParams, chunk -> chunkCallback.accept(chunk));
            }
            catch (NoSuchMethodError e) {
                // Fallback to regular execution
                log.warn("Streaming not implemented yet, using regular execution");
                chunkCallback.accept("update the following fields based on your message...\n\n");
                aiResponse = promptExecutionService.executePrompt("Field Correction Analysis", promptParams)
                    .getContent();
            }

            return parseAIResponse(aiResponse);

        }
        catch (Exception e) {
            log.error("Error in streaming AI analysis", e);
            chunkCallback.accept("analyze your request, but I encountered an issue. ");
            return FieldCorrectionAnalysis.builder()
                .isFieldCorrection(false)
                .confidence(0.0)
                .responseMessage("I couldn't understand your message. Could you please rephrase?")
                .corrections(new ArrayList<>())
                .build();
        }
    }

    /**
     * NEW: Apply corrections with progress feedback
     */
    private List<AppliedCorrection> applyCorrectionsWithProgress(String caseId, List<FieldCorrection> corrections,
            Consumer<String> progressCallback) {
        List<AppliedCorrection> applied = new ArrayList<>();

        for (FieldCorrection correction : corrections) {
            try {
                progressCallback.accept("• Updating " + correction.getFieldName() + "...\n");

                // Use existing profile field update
                ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder()
                    .value(correction.getNewValue())
                    .build();

                Profile updatedProfile = profileService.updateProfileFieldWithOperation(caseId,
                        correction.getFieldPath(), request);

                applied.add(AppliedCorrection.builder()
                    .fieldPath(correction.getFieldPath())
                    .fieldName(correction.getFieldName())
                    .oldValue(correction.getOldValue())
                    .newValue(correction.getNewValue())
                    .success(true)
                    .build());

                progressCallback.accept("  ✅ " + correction.getFieldName() + " updated successfully\n");

                log.info("Applied correction: {} = {} for case: {}", correction.getFieldPath(),
                        correction.getNewValue(), caseId);

            }
            catch (Exception e) {
                log.error("Failed to apply correction: {} for case: {}", correction.getFieldPath(), caseId, e);

                progressCallback.accept("  ❌ Failed to update " + correction.getFieldName() + "\n");

                applied.add(AppliedCorrection.builder()
                    .fieldPath(correction.getFieldPath())
                    .fieldName(correction.getFieldName())
                    .oldValue(correction.getOldValue())
                    .newValue(correction.getNewValue())
                    .success(false)
                    .errorMessage(e.getMessage())
                    .build());
            }
        }

        return applied;
    }

    /**
     * Trigger revalidation using existing validation engine with isolated scope Domain
     * logic: Only revalidate affected field categories to prevent chain reactions
     */
    private void triggerRevalidation(String caseId) {
        try {
            // Get profile and legal case
            Optional<Profile> profileOpt = profileService.getProfileByCaseId(caseId);
            if (profileOpt.isEmpty()) {
                log.warn("No profile found for case: {}", caseId);
                return;
            }

            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
            if (legalCase == null) {
                log.warn("No legal case found: {}", caseId);
                return;
            }

            // Execute isolated revalidation using fast mode to avoid chain reactions
            LegalValidationEngine.ValidationConfig config = LegalValidationEngine.ValidationConfig.fast();
            config.setIsolatedMode(false); // Use general validation as we don't know the
                                           // specific category here

            legalValidationEngine.validateProfile(profileOpt.get(), legalCase, config);

            log.info("Triggered isolated revalidation for case: {}", caseId);

        }
        catch (Exception e) {
            log.error("Error triggering revalidation for case: {}", caseId, e);
        }
    }

    /**
     * Trigger isolated revalidation for a specific field category Domain logic: Only
     * revalidate the affected category to prevent chain reactions
     */
    private void triggerIsolatedRevalidation(String caseId, String fieldPath) {
        try {
            // Get profile and legal case
            Optional<Profile> profileOpt = profileService.getProfileByCaseId(caseId);
            if (profileOpt.isEmpty()) {
                log.warn("No profile found for case: {}", caseId);
                return;
            }

            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
            if (legalCase == null) {
                log.warn("No legal case found: {}", caseId);
                return;
            }

            // Determine which category this field belongs to
            LegalRuleCategory affectedCategory = determineFieldCategory(fieldPath);
            if (affectedCategory != null && affectedCategory.supportsIsolatedValidation()) {
                // Execute isolated validation for the specific category only
                LegalValidationEngine.ValidationConfig config = LegalValidationEngine.ValidationConfig.fast();
                config.setIsolatedMode(true);
                config.setRestrictToSingleCategory(affectedCategory);

                legalValidationEngine.validateProfileForCategory(profileOpt.get(), legalCase, affectedCategory, config);

                log.info("Triggered isolated revalidation for field: {} -> category: {} in case: {}", fieldPath,
                        affectedCategory, caseId);
            }
            else {
                // Fallback to general validation if category cannot be determined
                triggerRevalidation(caseId);
            }

        }
        catch (Exception e) {
            log.error("Error triggering isolated revalidation for field: {} in case: {}", fieldPath, caseId, e);
        }
    }

    /**
     * Determine which legal rule category a field path belongs to Domain logic: Map field
     * paths to their responsible validation categories
     */
    private LegalRuleCategory determineFieldCategory(String fieldPath) {
        if (fieldPath == null || fieldPath.isEmpty()) {
            return null;
        }

        // Use the domain method from LegalRuleCategory to check field path responsibility
        for (LegalRuleCategory category : LegalRuleCategory.values()) {
            if (category.shouldValidateFieldPath(fieldPath)) {
                return category;
            }
        }

        log.debug("Could not determine category for field path: {}", fieldPath);
        return null;
    }

    /**
     * Apply corrections using existing profile service
     */
    private List<AppliedCorrection> applyCorrections(String caseId, List<FieldCorrection> corrections) {
        List<AppliedCorrection> applied = new ArrayList<>();

        for (FieldCorrection correction : corrections) {
            try {
                // Use existing profile field update
                ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder()
                    .value(correction.getNewValue())
                    .build();

                Profile updatedProfile = profileService.updateProfileFieldWithOperation(caseId,
                        correction.getFieldPath(), request);

                applied.add(AppliedCorrection.builder()
                    .fieldPath(correction.getFieldPath())
                    .fieldName(correction.getFieldName())
                    .oldValue(correction.getOldValue())
                    .newValue(correction.getNewValue())
                    .success(true)
                    .build());

                log.info("Applied correction: {} = {} for case: {}", correction.getFieldPath(),
                        correction.getNewValue(), caseId);

            }
            catch (Exception e) {
                log.error("Failed to apply correction: {} for case: {}", correction.getFieldPath(), caseId, e);

                applied.add(AppliedCorrection.builder()
                    .fieldPath(correction.getFieldPath())
                    .fieldName(correction.getFieldName())
                    .oldValue(correction.getOldValue())
                    .newValue(correction.getNewValue())
                    .success(false)
                    .errorMessage(e.getMessage())
                    .build());
            }
        }

        return applied;
    }

    private FieldCorrectionAnalysis parseAIResponse(String aiResponse) {
        try {
            Map<String, Object> response = objectMapper.readValue(aiResponse, new TypeReference<Map<String, Object>>() {
            });

            Boolean isFieldCorrection = (Boolean) response.get("isFieldCorrection");
            Double confidence = JsonParsingUtils.parseConfidenceAsDouble(response.get("confidence"));
            String responseMessage = (String) response.get("responseMessage");

            List<FieldCorrection> corrections = new ArrayList<>();
            List<Map<String, Object>> correctionsData = (List<Map<String, Object>>) response.get("corrections");

            if (correctionsData != null) {
                for (Map<String, Object> correctionData : correctionsData) {
                    corrections.add(FieldCorrection.builder()
                        .fieldPath((String) correctionData.get("fieldPath"))
                        .fieldName((String) correctionData.get("fieldName"))
                        .oldValue(correctionData.get("oldValue"))
                        .newValue(correctionData.get("newValue"))
                        .reason((String) correctionData.get("reason"))
                        .confidence(confidence)
                        .build());
                }
            }

            return FieldCorrectionAnalysis.builder()
                .isFieldCorrection(Boolean.TRUE.equals(isFieldCorrection))
                .confidence(confidence)
                .responseMessage(responseMessage)
                .corrections(corrections)
                .build();

        }
        catch (Exception e) {
            log.error("Error parsing AI response: {}", aiResponse, e);
            return FieldCorrectionAnalysis.builder()
                .isFieldCorrection(false)
                .confidence(0.0)
                .responseMessage("I couldn't process your request properly. Please try again.")
                .corrections(new ArrayList<>())
                .build();
        }
    }

    /**
     * Create conversation response for successful corrections
     */
    private ConversationMessageDto createCorrectionResponse(FieldCorrectionAnalysis analysis,
            List<AppliedCorrection> appliedCorrections) {

        // Build detailed response
        StringBuilder content = new StringBuilder(analysis.getResponseMessage());

        if (!appliedCorrections.isEmpty()) {
            content.append("\n\n**Updated fields:**");
            for (AppliedCorrection correction : appliedCorrections) {
                if (correction.isSuccess()) {
                    content.append(String.format("\n• %s: %s → %s", correction.getFieldName(), correction.getOldValue(),
                            correction.getNewValue()));
                }
                else {
                    content.append(String.format("\n• ❌ Failed to update %s: %s", correction.getFieldName(),
                            correction.getErrorMessage()));
                }
            }
        }

        return ConversationMessageDto.builder()
            .title("Field Correction Applied")
            .content(content.toString())
            .icon("edit")
            .messageType("FIELD_CORRECTION_RESULT")
            .status("success")
            .metadata(Map.of("appliedCorrections", appliedCorrections, "confidence", analysis.getConfidence()))
            .build();
    }

    /**
     * Create normal conversation response
     */
    private ConversationMessageDto createNormalResponse(String message) {
        return ConversationMessageDto.builder()
            .title("Assistant")
            .content(message)
            .icon("assistant")
            .messageType("ASSISTANT")
            .status("info")
            .build();
    }

    /**
     * Create error response
     */
    private ConversationMessageDto createErrorResponse(String errorMessage) {
        return ConversationMessageDto.builder()
            .title("Error")
            .content(errorMessage)
            .icon("error")
            .messageType("ASSISTANT")
            .status("error")
            .build();
    }

    private Map<String, Object> buildValidationContext(String caseId) {
        // Simplified validation context - can be enhanced
        return Map.of("hasValidationIssues", false, "lastValidationTime", LocalDateTime.now().toString());
    }

    // Inner classes for data structures

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class FieldCorrectionContext {

        private Map<String, Object> profileData;

        private List<ProfileService.DataConflict> conflicts;

        private Map<String, Object> validationContext;

    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class FieldCorrectionAnalysis {

        private boolean isFieldCorrection;

        private double confidence;

        private String responseMessage;

        private List<FieldCorrection> corrections;

    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class FieldCorrection {

        private String fieldPath;

        private String fieldName;

        private Object oldValue;

        private Object newValue;

        private String reason;

        private double confidence;

    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class AppliedCorrection {

        private String fieldPath;

        private String fieldName;

        private Object oldValue;

        private Object newValue;

        private boolean success;

        private String errorMessage;

    }

}

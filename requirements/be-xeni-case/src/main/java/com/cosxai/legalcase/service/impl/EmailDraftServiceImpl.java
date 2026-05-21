package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.*;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.util.MissingFieldsHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Implementation of EmailDraftService for AI-powered email drafting Uses prompt templates
 * for consistent email generation
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class EmailDraftServiceImpl implements EmailDraftService {

    private final PromptExecutionService promptExecutionService;

    private final LegalCaseRepository legalCaseRepository;

    private final ProfileService profileService;

    private final CaseDocumentService caseDocumentService;

    // Virtual thread executor for async operations
    @Qualifier("virtualExecutor")
    private final Executor executor;

    @Override
    public void processEmailDraftMessageWithStreaming(String caseId, String threadId, String parentMessageId,
            String content, List<String> fields, Consumer<String> chunkCallback,
            Consumer<ConversationMessageDto> resultCallback) {
        processEmailDraftMessageWithStreaming(caseId, threadId, parentMessageId, content, fields, null, chunkCallback,
                resultCallback);
    }

    @Override
    public void processEmailDraftMessageWithStreaming(String caseId, String threadId, String parentMessageId,
            String content, List<String> fields, List<MissingFieldOption> preloadedMissingFields,
            Consumer<String> chunkCallback, Consumer<ConversationMessageDto> resultCallback) {
        log.info("Processing streaming email draft message for case: {}, thread: {}", caseId, threadId);

        // Use TTL-aware executor instead of ForkJoinPool.commonPool
        // The executor is already wrapped with TTL, so no need for TtlRunnable.get()
        CompletableFuture.runAsync(() -> {
            try {
                // Build prompt parameters with preloaded missing fields to avoid
                // duplicate calls
                Map<String, Object> parameters = buildEmailPromptParameters(caseId, content, fields, List.of(), null,
                        preloadedMissingFields);

                // Create AI response message
                ConversationMessageDto emailMessage = ConversationMessageDto.builder()
                    .title("Generated Email Draft")
                    .content("")
                    .messageType(MessageType.ASSISTANT.name())
                    .conversationType(ConversationType.EMAIL)
                    .status("processing")
                    .metadata(Map.of("email_draft", true, "generated_at", LocalDateTime.now().toString(), "streaming",
                            true))
                    .build();

                // Execute email draft prompt template with real streaming, properly
                // separating system and user messages
                String execution = promptExecutionService.executePromptWithStreaming("Email Draft Generator",
                        parameters, content, // Pass user message separately
                        // Real-time chunk callback
                        chunkCallback);

                emailMessage.setContent(execution);

                log.info("Streaming email draft generated successfully for thread: {}", threadId);

                // Send final result
                resultCallback.accept(emailMessage);

            }
            catch (Exception e) {
                log.error("Error in streaming email draft processing for thread: {}", threadId, e);
                chunkCallback.accept("\n**Error generating email:** " + e.getMessage());

                // Create error response
                ConversationMessageDto errorResult = ConversationMessageDto.builder()
                    .title("Email Generation Failed")
                    .content(
                            "I apologize, but I encountered an error while generating the email. Please try again with a different approach.")
                    .messageType(MessageType.ASSISTANT.name())
                    .conversationType(ConversationType.EMAIL)
                    .icon("exclamation-triangle")
                    .status("error")
                    .metadata(Map.of("streaming", true, "error", true))
                    .build();

                resultCallback.accept(errorResult);
            }
        }, executor);
    }

    @Override
    public void markEmailDraftCompleted(String caseId, String threadId) {
        log.info("Email draft marked as completed for case: {}, thread: {}", caseId, threadId);
    }

    // ========== PRIVATE HELPER METHODS ==========

    private Map<String, Object> buildEmailPromptParameters(String caseId, String userMessage, List<String> fields,
            List<ConversationMessageDto> history, EmailDraftRequest emailRequest,
            List<MissingFieldOption> preloadedMissingFields) {

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("caseId", caseId);
        // Note: userMessage is now passed separately to executePromptWithStreaming, not
        // in parameters

        // Add conversation history
        if (history != null && !history.isEmpty()) {
            parameters.put("conversationHistory", history);
        }

        // Add case and client information
        try {
            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
            if (legalCase != null) {
                parameters.put("caseType", legalCase.getVisaType());
                parameters.put("caseTitle", legalCase.getTitle());

                // Add missing documents analysis
                List<String> missingDocuments = caseDocumentService.getMissingDocumentsForCase(legalCase);
                if (!missingDocuments.isEmpty()) {
                    parameters.put("missingDocuments", missingDocuments);
                }

                // Add missing fields analysis - use preloaded data if available to avoid
                // duplicate calls
                List<MissingFieldOption> missingFields;
                if (preloadedMissingFields != null) {
                    missingFields = preloadedMissingFields;
                }
                else {
                    missingFields = MissingFieldsHelper.getFilteredMissingFields(profileService, caseId, fields);
                }

                if (!missingFields.isEmpty()) {
                    parameters.put("missingFields", missingFields);
                    // Create a formatted string for the prompt
                    String fieldsDescription = MissingFieldsHelper.buildMissingFieldsDescription(missingFields);
                    parameters.put("missingFieldsDescription", fieldsDescription);
                }

                String clientName = legalCase.getClientName();
                parameters.put("clientName", clientName);
            }
        }
        catch (Exception e) {
            log.warn("Could not load case information for email draft: {}", caseId, e);
        }

        return parameters;
    }

}

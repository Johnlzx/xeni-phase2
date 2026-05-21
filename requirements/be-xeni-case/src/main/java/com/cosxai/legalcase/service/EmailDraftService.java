package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.*;

import java.util.List;

/**
 * Service interface for Email Draft functionality Provides thread-based email drafting
 * with AI assistance
 */
public interface EmailDraftService {

    /**
     * Process a user message in email draft thread with streaming response
     * @param caseId Case ID
     * @param threadId Thread ID
     * @param parentMessageId Parent message ID
     * @param request Conversation message request
     * @param chunkCallback Callback for receiving streaming chunks
     * @param resultCallback Callback for receiving final result
     */
    void processEmailDraftMessageWithStreaming(String caseId, String threadId, String parentMessageId, String content,
            List<String> fields, java.util.function.Consumer<String> chunkCallback,
            java.util.function.Consumer<ConversationMessageDto> resultCallback);

    /**
     * Process a user message in email draft thread with streaming response This overload
     * accepts preloaded missing fields to avoid duplicate database calls
     * @param caseId Case ID
     * @param threadId Thread ID
     * @param parentMessageId Parent message ID
     * @param request Conversation message request
     * @param preloadedMissingFields Preloaded missing fields data
     * @param chunkCallback Callback for receiving streaming chunks
     * @param resultCallback Callback for receiving final result
     */
    void processEmailDraftMessageWithStreaming(String caseId, String threadId, String parentMessageId, String content,
            List<String> fields, List<MissingFieldOption> preloadedMissingFields,
            java.util.function.Consumer<String> chunkCallback,
            java.util.function.Consumer<ConversationMessageDto> resultCallback);

    /**
     * Mark email draft as completed
     * @param caseId Case ID
     * @param threadId Thread ID
     */
    void markEmailDraftCompleted(String caseId, String threadId);

}

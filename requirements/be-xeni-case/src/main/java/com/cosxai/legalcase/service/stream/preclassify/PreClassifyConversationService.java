package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.preclassify.DocumentGroupResponse;
import com.cosxai.legalcase.dto.preclassify.PreClassifyResponse;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CLASSIFICATION_STARTED;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;

@Component
@RequiredArgsConstructor
public class PreClassifyConversationService {

    private final CaseMessageFactory caseMessageFactory;

    private final ConversationStreamSupport support;

    public void emitInitialMessages(PreClassifyWorkflowContext ctx, List<CaseDocument> documents) {
        List<String> documentIds = documents.stream().map(CaseDocument::getId).toList();

        List<Map<String, Object>> attachments = documents.stream().map(doc -> {
            Map<String, Object> attachment = new HashMap<>();
            attachment.put("id", doc.getId());
            attachment.put("storageId", doc.getStorageId());
            attachment.put("name", doc.getTitle());
            attachment.put("type", doc.getFileType());
            attachment.put("path", doc.getFilePath());
            attachment.put("size", doc.getFileSize());
            return attachment;
        }).toList();

        Map<String, Object> userMetadata = new HashMap<>();
        userMetadata.put("documentCount", documentIds.size());
        userMetadata.put("documentIds", documentIds);
        userMetadata.put("attachments", attachments);

        ConversationMessageDto userMessageDto = caseMessageFactory.buildPreClassifyUserMessage(ctx.getCaseId(), null,
                userMetadata);
        support.emit(ctx.getSink(), EVENT_CONVERSATION_MESSAGE, userMessageDto);

        Map<String, Object> processingMetadata = Map.of("documentCount", documentIds.size(), "documentIds", documentIds,
                "status", "classifying");
        ConversationMessageDto processingMessageDto = caseMessageFactory
            .buildBatchProcessingStartedMessage(ctx.getCaseId(), null, processingMetadata);
        ctx.setCurrentMessageId(processingMessageDto.getId());

        support.emit(ctx.getSink(), EVENT_CONVERSATION_MESSAGE, processingMessageDto);

        support.emitStarted(ctx.getSink(), EVENT_CLASSIFICATION_STARTED, documentIds.size(), ctx.getCaseId());
    }

    public void updateConversationWithResults(PreClassifyWorkflowContext ctx, PreClassifyResponse response) {
        if (ctx.getCurrentMessageId() == null) {
            return;
        }

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("totalDocuments", response.getTotalDocuments());
        metadata.put("classifiedCount", response.getClassifiedCount());
        metadata.put("unclassifiedCount", response.getUnclassifiedCount());
        metadata.put("groupCount", response.getGroups().size());
        metadata.put("groupIds",
                response.getGroups().stream().map(DocumentGroupResponse::getGroupId).filter(Objects::nonNull).toList());

        ConversationMessageDto finalDto = caseMessageFactory.buildPreClassifyCompleteMessage(ctx.getCaseId(), null,
                metadata);
        finalDto.setId(ctx.getCurrentMessageId());
        support.emit(ctx.getSink(), EVENT_CONVERSATION_MESSAGE, finalDto);
    }

}

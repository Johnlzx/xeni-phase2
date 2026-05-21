package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.dto.preclassify.DocumentGroupResponse;
import com.cosxai.legalcase.dto.preclassify.GroupedDocumentResponse;
import com.cosxai.legalcase.dto.preclassify.PreClassifyResponse;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CLASSIFICATION_COMPLETE;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreClassifyFinalizePhase {

    private final DocumentGroupService documentGroupService;

    private final PreClassifyConversationService conversationService;

    private final ConversationStreamSupport support;

    public PreClassifyResponse finalizeWorkflow(PreClassifyWorkflowContext ctx, List<DocumentGroup> groups,
            List<DocumentPage> pages, Map<String, CaseDocument> documentMap) {
        PreClassifyResponse response = buildResponse(groups, pages, documentMap);
        conversationService.updateConversationWithResults(ctx, response);
        support.emit(ctx.getSink(), EVENT_CLASSIFICATION_COMPLETE, response);
        return response;
    }

    private PreClassifyResponse buildResponse(List<DocumentGroup> groups, List<DocumentPage> allPages,
            Map<String, CaseDocument> documentMap) {
        Map<String, List<DocumentPage>> pagesByGroupId = allPages.stream()
            .filter(p -> p.getEffectiveGroupId() != null)
            .collect(java.util.stream.Collectors.groupingBy(DocumentPage::getEffectiveGroupId));

        List<DocumentGroupResponse> groupResponses = groups.stream()
            .map(group -> buildGroupResponse(group, pagesByGroupId.getOrDefault(group.getId(), List.of()), documentMap))
            .toList();

        int totalDocuments = documentMap.size();

        int classifiedPageCount = groups.stream()
            .filter(g -> !documentGroupService.isUnclassifiedGroup(g))
            .mapToInt(g -> pagesByGroupId.getOrDefault(g.getId(), List.of()).size())
            .sum();

        DocumentGroup unclassifiedGroup = groups.stream()
            .filter(documentGroupService::isUnclassifiedGroup)
            .findFirst()
            .orElse(null);

        int unclassifiedPageCount = unclassifiedGroup != null
                ? pagesByGroupId.getOrDefault(unclassifiedGroup.getId(), List.of()).size() : 0;

        return PreClassifyResponse.builder()
            .groups(groupResponses)
            .unclassified(List.of())
            .totalDocuments(totalDocuments)
            .classifiedCount(classifiedPageCount)
            .unclassifiedCount(unclassifiedPageCount)
            .build();
    }

    private DocumentGroupResponse buildGroupResponse(DocumentGroup group, List<DocumentPage> groupPages,
            Map<String, CaseDocument> documentMap) {
        List<GroupedDocumentResponse> documentResponses = groupPages.stream()
            .map(page -> page.getSourceDocument().getId())
            .distinct()
            .map(docId -> {
                CaseDocument doc = documentMap.get(docId);
                return GroupedDocumentResponse.builder()
                    .documentId(docId)
                    .storageId(doc != null ? doc.getStorageId() : null)
                    .filename(doc != null ? doc.getTitle() : "Unknown")
                    .fileType(doc != null ? doc.getFileType() : null)
                    .fileSize(doc != null ? doc.getFileSize() : null)
                    .orderIndex(0)
                    .build();
            })
            .toList();

        return DocumentGroupResponse.builder()
            .groupId(group.getId())
            .groupName(group.getGroupName())
            .suggestedType(null)
            .confidence(group.getClassificationConfidence())
            .reasoning(group.getClassificationReasoning())
            .status(group.getStatus())
            .mergeRecommended(Boolean.TRUE.equals(group.getMergeRecommended()))
            .mergeReasoning(group.getMergeReasoning())
            .isEvidenceOnly(false)
            .suggestedOrder(List.of())
            .documents(documentResponses)
            .build();
    }

}

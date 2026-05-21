package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;

@Component
@RequiredArgsConstructor
public class ConfirmProcessConversationService {

    private final DocumentGroupRepository documentGroupRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final CaseMessageFactory caseMessageFactory;

    private final ConversationStreamSupport support;

    public ConversationMessageDto emitUserConfirmationRequest(ConfirmProcessWorkflowContext ctx, List<String> groupIds,
            String userDescription) {
        List<Map<String, Object>> groupInfoList = buildGroupInfo(groupIds);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("processingType", "confirm_and_process");
        metadata.put("caseId", ctx.getCaseId());
        metadata.put("groupCount", groupIds.size());
        metadata.put("groupIds", groupIds);
        if (!groupInfoList.isEmpty()) {
            metadata.put("groups", groupInfoList);
        }

        ConversationMessageDto userRequestDto = caseMessageFactory.buildUserCommandConfirmAndProcess(ctx.getCaseId(),
                userDescription, metadata);
        support.emit(ctx.getSink(), EVENT_CONVERSATION_MESSAGE, userRequestDto);
        return userRequestDto;
    }

    public ConversationMessageDto emitProcessingStarted(ConfirmProcessWorkflowContext ctx, List<String> groupIds,
            String batchId) {
        Map<String, Object> processingVariables = new HashMap<>();
        processingVariables.put("batchId", batchId);
        processingVariables.put("totalGroups", groupIds.size());
        processingVariables.put("groupIds", groupIds);

        ConversationMessageDto initialMessageDto = caseMessageFactory
            .buildBatchProcessingStartedMessage(ctx.getCaseId(), null, processingVariables);
        support.emit(ctx.getSink(), EVENT_CONVERSATION_MESSAGE, initialMessageDto);
        return initialMessageDto;
    }

    private List<Map<String, Object>> buildGroupInfo(List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return List.of();
        }

        List<DocumentGroup> groups = documentGroupRepository.findAllById(groupIds);
        Map<String, DocumentGroup> groupMap = groups.stream()
            .collect(Collectors.toMap(DocumentGroup::getId, Function.identity(), (a, b) -> a));
        Map<String, Long> pageCountByGroupId = pageGroupMappingRepository.findByGroupIdsOrdered(groupIds)
            .stream()
            .filter(mapping -> mapping.getMoveStatus() != PageMoveStatus.MOVED_OUT)
            .collect(Collectors.groupingBy(PageGroupMapping::getGroupId, Collectors.counting()));

        List<Map<String, Object>> groupInfoList = new ArrayList<>();
        for (String groupId : groupIds) {
            DocumentGroup group = groupMap.get(groupId);
            if (group == null) {
                continue;
            }

            Map<String, Object> groupInfo = new HashMap<>();
            groupInfo.put("id", group.getId());
            groupInfo.put("category",
                    group.getConfirmedCategory() != null ? group.getConfirmedCategory() : group.getSuggestedCategory());
            groupInfo.put("status", group.getStatus().name());
            groupInfo.put("pageCount", pageCountByGroupId.getOrDefault(groupId, 0L));
            groupInfoList.add(groupInfo);
        }

        return groupInfoList;
    }

}

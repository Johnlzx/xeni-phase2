package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConfirmProcessConfirmationPhase {

    private final DocumentGroupService documentGroupService;

    private final DocumentPageService documentPageService;

    public ConfirmationResult confirmGroups(List<GroupConfirmation> groupConfirmations) {
        List<String> groupsToProcess = new ArrayList<>();

        for (GroupConfirmation groupConfirmation : groupConfirmations) {
            String groupId = groupConfirmation.getGroupId();

            // Confirm pending page mappings in this group (PageGroupMapping with
            // PENDING_IN status)
            // This makes the page assignments permanent before processing
            int confirmedMappings = documentPageService.confirmPendingPagesInGroup(groupId);
            if (confirmedMappings > 0) {
                log.info("Confirmed {} pending page mappings in group {} during confirmation phase", confirmedMappings,
                        groupId);
            }

            DocumentGroup group = documentGroupService.confirmGroup(groupId, groupConfirmation.getConfirmedCategory(),
                    groupConfirmation.isEvidence(), groupConfirmation.getMergeOrder());

            if (!groupConfirmation.isEvidence()) {
                groupsToProcess.add(group.getId());
            }
            else {
                documentGroupService.updateStatus(group.getId(), DocumentGroup.GroupStatus.COMPLETED);
            }
        }

        return new ConfirmationResult(groupsToProcess);
    }

    public record ConfirmationResult(List<String> groupsToProcess) {
    }

}

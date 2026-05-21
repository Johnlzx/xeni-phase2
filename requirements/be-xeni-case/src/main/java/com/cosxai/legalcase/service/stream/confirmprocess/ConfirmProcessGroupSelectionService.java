package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.dto.preclassify.ClassificationConfirmationPayload;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConfirmProcessGroupSelectionService {

    private final DocumentGroupRepository documentGroupRepository;

    public List<GroupConfirmation> resolveGroupConfirmations(String caseId, ClassificationConfirmationPayload payload) {
        if (payload == null || payload.getGroups() == null || payload.getGroups().isEmpty()) {
            List<DocumentGroup> pendingGroups = documentGroupRepository.findByCaseIdAndStatus(caseId,
                    GroupStatus.MERGED);

            if (pendingGroups.isEmpty()) {
                log.info("No MERGED groups found for case: {}", caseId);
                return List.of();
            }

            log.info("Processing {} MERGED groups for case: {}", pendingGroups.size(), caseId);
            return pendingGroups.stream()
                .map(group -> GroupConfirmation.builder()
                    .groupId(group.getId())
                    .confirmedCategory(null)
                    .isEvidence(false)
                    .mergeOrder(null)
                    .build())
                .toList();
        }

        return payload.getGroups();
    }

}

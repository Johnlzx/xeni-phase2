package com.cosxai.legalcase.service.scheduler;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyTaskTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Fallback scheduler for resetting stuck case processing states.
 *
 * <p>
 * <strong>Architecture Note:</strong> This scheduler acts as a safety net for rare edge
 * cases where no SSE observer ever connects to a stuck case. The primary timeout handling
 * mechanism is observer-driven, implemented in
 * {@code CaseActivityServiceImpl.buildCurrentStatus()}.
 *
 * <p>
 * <strong>Observer-Driven vs Scheduler:</strong>
 * <ul>
 * <li>Observer-driven (primary): When SSE client connects, stuck groups are detected and
 * reset immediately. Client sees the state transition in real-time.</li>
 * <li>Scheduler (fallback): Runs infrequently (30 min) with longer timeout (30 min) to
 * clean up cases that were never observed. No real-time notification since no one is
 * watching.</li>
 * </ul>
 *
 * <p>
 * <strong>Configuration:</strong>
 * <ul>
 * <li>{@code case.processing.timeout-minutes} - Timeout threshold (default: 30
 * minutes)</li>
 * <li>{@code case.processing.timeout-scan-interval-ms} - Scan interval (default: 30
 * minutes)</li>
 * </ul>
 *
 * @see com.cosxai.legalcase.service.impl.CaseActivityServiceImpl#buildCurrentStatus(String)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CaseProcessingTimeoutScheduler {

    private final LegalCaseRepository legalCaseRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final CaseService caseService;

    private final PreClassifyTaskTracker taskTracker;

    /**
     * Timeout threshold in minutes (default: 15 minutes). This should be longer than the
     * SSE observer timeout to avoid conflicts.
     */
    @Value("${case.processing.timeout-minutes:15}")
    private long processingTimeoutMinutes;

    /**
     * Fallback scheduler to reset stuck cases, groups, and pages. Runs every 30 minutes
     * by default (configurable via case.processing.timeout-scan-interval-ms). This is a
     * safety net for cases where no SSE observer ever connects.
     *
     * <p>
     * Uses lock-free batch updates with timestamp conditions to avoid interfering with
     * actively running processes.
     */
    @Scheduled(fixedDelayString = "${case.processing.timeout-scan-interval-ms:60000}")
    @Transactional
    public void releaseTimedOutProcessing() {
        if (processingTimeoutMinutes <= 0) {
            return;
        }

        LocalDateTime threshold = LocalDateTime.now().minusMinutes(processingTimeoutMinutes);

        // 1. Reset stuck CLASSIFYING mappings to NONE (lock-free batch update)
        int mappingsReset = pageGroupMappingRepository.resetStuckClassifyingMappings(threshold);
        if (mappingsReset > 0) {
            log.warn("Timeout cleanup: reset {} stuck CLASSIFYING mappings to NONE (threshold: {} minutes)",
                    mappingsReset, processingTimeoutMinutes);
        }

        // 2. Reset stuck CLASSIFYING groups (lock-free batch update)
        // Regular groups -> PENDING_REVIEW, UNCLASSIFIED groups -> DRAFT
        int classifyingGroupsReset = documentGroupRepository.resetStuckClassifyingGroups(threshold);
        if (classifyingGroupsReset > 0) {
            log.warn("Timeout cleanup: reset {} stuck CLASSIFYING groups to PENDING_REVIEW (threshold: {} minutes)",
                    classifyingGroupsReset, processingTimeoutMinutes);
        }
        int unclassifiedGroupsReset = documentGroupRepository.resetStuckClassifyingUnclassifiedGroups(threshold);
        if (unclassifiedGroupsReset > 0) {
            log.warn("Timeout cleanup: reset {} stuck CLASSIFYING UNCLASSIFIED groups to DRAFT (threshold: {} minutes)",
                    unclassifiedGroupsReset, processingTimeoutMinutes);
        }

        // 3. Reset stuck PROCESSING groups to MERGED (lock-free batch update)
        int processingGroupsReset = documentGroupRepository.resetStuckProcessingGroups(threshold);
        if (processingGroupsReset > 0) {
            log.warn("Timeout cleanup: reset {} stuck PROCESSING groups to MERGED (threshold: {} minutes)",
                    processingGroupsReset, processingTimeoutMinutes);
        }

        // 4. Reset stuck cases (existing logic for DOCUMENTATION_IN_PROGRESS)
        resetStuckCases(threshold);

        // 5. Reset stuck CLASSIFYING cases
        resetStuckClassifyingCases(threshold);
    }

    /**
     * Reset cases stuck in DOCUMENTATION_IN_PROGRESS status.
     */
    private void resetStuckCases(LocalDateTime threshold) {
        List<LegalCase> stuckCases = legalCaseRepository.findByDocStatusAndDocProcessingStartedAtBefore(
                CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS, threshold);

        if (stuckCases.isEmpty()) {
            return;
        }

        log.info("Timeout cleanup: found {} stuck DOCUMENTATION_IN_PROGRESS cases", stuckCases.size());
        stuckCases.forEach(this::resetCaseToComplete);
    }

    /**
     * Reset cases stuck in CLASSIFYING status. Skip reset when active PreClassify tasks
     * are detected to avoid prematurely completing still-running workflows.
     */
    private void resetStuckClassifyingCases(LocalDateTime threshold) {
        List<LegalCase> stuckCases = legalCaseRepository
            .findByDocStatusAndDocProcessingStartedAtBefore(CaseDocumentationStatus.CLASSIFYING, threshold);

        if (stuckCases.isEmpty()) {
            return;
        }

        log.info("Timeout cleanup: found {} stuck CLASSIFYING cases", stuckCases.size());
        for (LegalCase legalCase : stuckCases) {
            long activeCount = taskTracker.getCaseActiveCount(legalCase.getId());
            if (activeCount > 0) {
                log.warn("Timeout cleanup: skipping case {} reset; {} active tasks still running (threshold {} min)",
                        legalCase.getId(), activeCount, processingTimeoutMinutes);
                continue;
            }
            resetCaseToComplete(legalCase);
        }
    }

    private void resetCaseToComplete(LegalCase legalCase) {
        try {
            caseService.updateCaseStatus(legalCase.getId(), CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            log.warn("Timeout cleanup: case {} reset to DOCUMENTATION_COMPLETE after {} minutes", legalCase.getId(),
                    processingTimeoutMinutes);
        }
        catch (Exception e) {
            log.error("Failed to reset case {} after timeout", legalCase.getId(), e);
        }
    }

}

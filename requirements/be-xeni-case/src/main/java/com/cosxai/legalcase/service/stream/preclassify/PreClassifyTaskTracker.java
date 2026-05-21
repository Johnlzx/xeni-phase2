package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.lock.annotation.DistributedLock;
import com.cosxai.legalcase.service.DocumentGroupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Tracks active PreClassify tasks using Redis atomic counters to manage concurrent
 * workflow execution.
 * <p>
 * When multiple PreClassifyWorkflow instances run concurrently for the same Case or
 * DocumentGroup:
 * <ul>
 * <li>Case level: CLASSIFYING status maintained until ALL tasks complete</li>
 * <li>Group level: CLASSIFYING status maintained until ALL tasks for that group
 * complete</li>
 * </ul>
 * <p>
 * Uses Redis INCR/DECR for atomic counting with distributed locks to ensure
 * race-condition-free status transitions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PreClassifyTaskTracker {

    private final RedissonClient redissonClient;

    private final DocumentGroupService documentGroupService;

    private static final String CASE_KEY_PREFIX = "preclassify:case:";

    private static final String GROUP_KEY_PREFIX = "preclassify:group:";

    private static final String KEY_SUFFIX = ":active-count";

    private static final Duration KEY_TTL = Duration.ofMinutes(15);

    // ==================== Case Level ====================

    /**
     * Register a case task start. Sets CLASSIFYING status if this is the first task.
     * @param caseId the case ID
     * @return true if this is the first task for this case
     */
    @DistributedLock(key = "'preclassify-case:' + #caseId", waitTime = 10, leaseTime = 30)
    public boolean registerCaseTaskStart(String caseId) {
        RAtomicLong counter = redissonClient.getAtomicLong(buildCaseKey(caseId));
        long count = counter.incrementAndGet();

        if (count == 1) {
            counter.expire(KEY_TTL);
            documentGroupService.setCaseDocStatusClassifying(caseId);
            log.info("Case {} first task started, status -> CLASSIFYING", caseId);
            return true;
        }

        log.info("Case {} task started, active count: {}", caseId, count);
        return false;
    }

    /**
     * Register a case task end. Sets DOCUMENTATION_COMPLETE status if this is the last
     * task.
     * @param caseId the case ID
     * @return true if this was the last task for this case
     */
    @DistributedLock(key = "'preclassify-case:' + #caseId", waitTime = 10, leaseTime = 30)
    public boolean registerCaseTaskEnd(String caseId) {
        RAtomicLong counter = redissonClient.getAtomicLong(buildCaseKey(caseId));
        long count = counter.decrementAndGet();

        if (count <= 0) {
            counter.delete();
            documentGroupService.setCaseDocStatusComplete(caseId);
            log.info("Case {} last task ended, status -> DOCUMENTATION_COMPLETE", caseId);
            return true;
        }

        log.info("Case {} task ended, remaining: {}", caseId, count);
        return false;
    }

    // ==================== Group Level ====================

    /**
     * Register a group task start. Sets CLASSIFYING status if this is the first task.
     * @param groupId the group ID (may be null if no target group specified)
     * @return true if this is the first task for this group
     */
    @DistributedLock(key = "'preclassify-group:' + #groupId", waitTime = 10, leaseTime = 30)
    public boolean registerGroupTaskStart(String groupId) {
        if (groupId == null) {
            return false;
        }

        RAtomicLong counter = redissonClient.getAtomicLong(buildGroupKey(groupId));
        long count = counter.incrementAndGet();

        if (count == 1) {
            counter.expire(KEY_TTL);
            documentGroupService.updateStatus(groupId, DocumentGroup.GroupStatus.CLASSIFYING);
            log.info("Group {} first task started, status -> CLASSIFYING", groupId);
            return true;
        }

        log.info("Group {} task started, active count: {}", groupId, count);
        return false;
    }

    /**
     * Register a group task end. Sets PENDING_REVIEW status if this is the last task. For
     * UNCLASSIFIED groups, resets to DRAFT status instead.
     * @param groupId the group ID (may be null if no target group specified)
     * @param isUnclassified whether the group is UNCLASSIFIED (to avoid redundant DB
     * query)
     * @return true if this was the last task for this group
     */
    @DistributedLock(key = "'preclassify-group:' + #groupId", waitTime = 10, leaseTime = 30)
    public boolean registerGroupTaskEnd(String groupId, boolean isUnclassified) {
        if (groupId == null) {
            return false;
        }

        RAtomicLong counter = redissonClient.getAtomicLong(buildGroupKey(groupId));
        long count = counter.decrementAndGet();

        if (count <= 0) {
            counter.delete();

            // Determine target status based on group type
            DocumentGroup.GroupStatus targetStatus = isUnclassified ? DocumentGroup.GroupStatus.DRAFT
                    : DocumentGroup.GroupStatus.PENDING_REVIEW;

            documentGroupService.updateStatus(groupId, targetStatus);
            log.info("Group {} last task ended, status -> {}", groupId, targetStatus);
            return true;
        }

        log.info("Group {} task ended, remaining: {}", groupId, count);
        return false;
    }

    // ==================== Utility Methods ====================

    /**
     * Get the current active task count for a case.
     * @param caseId the case ID
     * @return the number of active tasks
     */
    public long getCaseActiveCount(String caseId) {
        return redissonClient.getAtomicLong(buildCaseKey(caseId)).get();
    }

    /**
     * Get the current active task count for a group.
     * @param groupId the group ID
     * @return the number of active tasks
     */
    public long getGroupActiveCount(String groupId) {
        return redissonClient.getAtomicLong(buildGroupKey(groupId)).get();
    }

    /**
     * Force-cleanup a stale case counter left by a crashed workflow. Only call this when
     * the timeout has been significantly exceeded and the counter is assumed to be stale
     * (no workflow is actually running).
     * @param caseId the case ID
     */
    public void forceCleanupCase(String caseId) {
        RAtomicLong counter = redissonClient.getAtomicLong(buildCaseKey(caseId));
        long staleCount = counter.get();
        counter.delete();
        log.warn("Force-cleaned stale case counter for case {}, was: {}", caseId, staleCount);
    }

    /**
     * Force-cleanup a stale group counter left by a crashed workflow. Only call this when
     * the timeout has been significantly exceeded and the counter is assumed to be stale
     * (no workflow is actually running).
     * @param groupId the group ID
     */
    public void forceCleanupGroup(String groupId) {
        if (groupId == null) {
            return;
        }
        RAtomicLong counter = redissonClient.getAtomicLong(buildGroupKey(groupId));
        long staleCount = counter.get();
        counter.delete();
        log.warn("Force-cleaned stale group counter for group {}, was: {}", groupId, staleCount);
    }

    private String buildCaseKey(String caseId) {
        return CASE_KEY_PREFIX + caseId + KEY_SUFFIX;
    }

    private String buildGroupKey(String groupId) {
        return GROUP_KEY_PREFIX + groupId + KEY_SUFFIX;
    }

}

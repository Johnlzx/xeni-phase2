package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.dto.StatisticsByRoleInterface;
import com.cosxai.legalcase.repository.base.WorkspaceAwareRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository for accessing LegalCase entities with Specification support for dynamic
 * queries
 */
@Repository
public interface LegalCaseRepository
        extends WorkspaceAwareRepository<LegalCase, String>, JpaSpecificationExecutor<LegalCase> {

    /**
     * Find case by workspace ID and reference number (for email routing) Format:
     * {workspace_domain}+{ref_no}@ginkgoo.ai
     */
    Optional<LegalCase> findByWorkspaceIdAndRefNo(String workspaceId, String refNo);

    /**
     * Check if a reference number already exists in the given workspace
     */
    boolean existsByWorkspaceIdAndRefNo(String workspaceId, String refNo);

    /**
     * Find cases by profile ID
     */
    Page<LegalCase> findByProfileId(String profileId, Pageable pageable);

    /**
     * Find cases by client ID
     */
    Page<LegalCase> findByClientId(String clientId, Pageable pageable);

    /**
     * Find all cases for a specific workspace (for admin/bizops explicit filtering) This
     * is only used when admin explicitly wants to filter by a specific workspace
     */
    Page<LegalCase> findByWorkspaceId(String workspaceId, Pageable pageable);

    /**
     * Search cases by multiple fields using Spring Data JPA naming convention Workspace
     * filtering will be applied automatically via WorkspaceAwareRepository
     */
    Page<LegalCase> findByTitleContainingIgnoreCaseOrClientNameContainingIgnoreCaseOrIdContaining(String title,
            String clientName, String id, Pageable pageable);

    // Use Spring Data JPA naming convention - will be auto-filtered by
    // WorkspaceAwareRepository
    List<LegalCase> findByProfileIdAndDocStatus(String profileId, CaseDocumentationStatus docStatus);

    // Remove @Query - use Spring Data JPA methods instead for auto workspace filtering
    // Service layer will route to findByTitleContainingIgnoreCase or findAll based on
    // searchTerm

    Page<LegalCase> findByTitleContainingIgnoreCase(String searchTerm, Pageable pageable);

    /**
     * Get document count for a specific case
     */
    @Query("SELECT COUNT(d) FROM CaseDocument d WHERE d.legalCase.id = :caseId")
    Long getDocumentCountByCaseId(@Param("caseId") String caseId);

    long countByProfileId(String profileId);

    long countByClientId(String clientId);

    /**
     * Find documents belonging to a case
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId")
    List<CaseDocument> findDocumentsByCaseId(@Param("caseId") String caseId);

    /**
     * Count total cases by workspace (only READY_TO_FILL status)
     */
    @Query("SELECT COUNT(lc) FROM LegalCase lc WHERE lc.workspaceId = :workspaceId AND lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL")
    long countByWorkspaceId(@Param("workspaceId") String workspaceId);

    /**
     * Count cases created in current month by workspace (only READY_TO_FILL status)
     */
    @Query("SELECT COUNT(lc) FROM LegalCase lc WHERE lc.workspaceId = :workspaceId "
            + "AND lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL "
            + "AND YEAR(lc.createdAt) = YEAR(CURRENT_DATE) " + "AND MONTH(lc.createdAt) = MONTH(CURRENT_DATE)")
    long countByWorkspaceIdAndCurrentMonth(@Param("workspaceId") String workspaceId);

    /**
     * Count all cases (for admin) - only READY_TO_FILL status
     */
    @Query("SELECT COUNT(lc) FROM LegalCase lc WHERE lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL")
    long countAllCases();

    /**
     * Count all cases created in current month (for admin) - only READY_TO_FILL status
     */
    @Query("SELECT COUNT(lc) FROM LegalCase lc WHERE lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL "
            + "AND YEAR(lc.createdAt) = YEAR(CURRENT_DATE) " + "AND MONTH(lc.createdAt) = MONTH(CURRENT_DATE)")
    long countAllCasesCurrentMonth();

    /**
     * Count total cases by workspace (only READY_TO_FILL status)
     */
    @Query("SELECT lc.workspaceId as workspaceId,COUNT(lc) as caseCount FROM LegalCase lc WHERE lc.workspaceId in :workspaceIdList AND lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL GROUP BY lc.workspaceId")
    List<CaseStatistics> countByWorkspaceIdList(@Param("workspaceIdList") List<String> workspaceIdList);

    /**
     * Count cases created in current month by workspace (only READY_TO_FILL status)
     */
    @Query("SELECT lc.workspaceId as workspaceId,COUNT(lc) as caseCount FROM LegalCase lc WHERE lc.workspaceId IN :workspaceIdList "
            + "AND lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL "
            + "AND YEAR(lc.createdAt) = YEAR(CURRENT_DATE) " + "AND MONTH(lc.createdAt) = MONTH(CURRENT_DATE) "
            + "GROUP BY lc.workspaceId")
    List<CaseStatistics> countByWorkspaceIdListAndCurrentMonth(@Param("workspaceIdList") List<String> workspaceIdList);

    /**
     * Find all cases in a workspace that are assigned to a specific advisor member. This
     * method does not rely on workspace context filter to allow background consumers to
     * target a workspace explicitly.
     */
    List<LegalCase> findByWorkspaceIdAndAdvisorMemberId(String workspaceId, String advisorMemberId);

    /**
     * Find all cases in a workspace that are assigned to a specific advisor member with
     * specific status. This method does not rely on workspace context filter to allow
     * background consumers to target a workspace explicitly. Used for syncing adviser
     * context - only sync READY_TO_FILL cases, not CLOSED cases.
     */
    List<LegalCase> findByWorkspaceIdAndAdvisorMemberIdAndStatus(String workspaceId, String advisorMemberId,
            CaseStatus status);

    /**
     * Find all cases in a workspace that have an advisor assigned. Used for syncing
     * adviser context when workspace information changes. This method does not rely on
     * workspace context filter to allow background consumers to target a workspace
     * explicitly.
     */
    @Query("SELECT lc FROM LegalCase lc WHERE lc.workspaceId = :workspaceId AND lc.advisorMemberId IS NOT NULL")
    List<LegalCase> findByWorkspaceIdWithAdvisor(@Param("workspaceId") String workspaceId);

    /**
     * Find all cases in a workspace that have an advisor assigned with specific status.
     * Used for syncing adviser context when workspace information changes. This method
     * does not rely on workspace context filter to allow background consumers to target a
     * workspace explicitly. Only sync READY_TO_FILL cases, not CLOSED cases.
     */
    @Query("SELECT lc FROM LegalCase lc WHERE lc.workspaceId = :workspaceId AND lc.advisorMemberId IS NOT NULL AND lc.status = :status")
    List<LegalCase> findByWorkspaceIdWithAdvisorAndStatus(@Param("workspaceId") String workspaceId,
            @Param("status") CaseStatus status);

    /**
     * Find a legal case by ID and workspace ID explicitly. This method bypasses
     * ThreadLocal workspace filtering to prevent pollution issues.
     *
     * HOTFIX: Use this method when ThreadLocal workspaceId might be polluted.
     * @param id Case ID
     * @param workspaceId Workspace ID
     * @return Optional containing the case if found in the specified workspace
     */
    Optional<LegalCase> findByIdAndWorkspaceId(String id, String workspaceId);

    /**
     * Count cases by member role (only READY_TO_FILL status)
     */
    @Query("SELECT SUM(tmp.cnt) as manageCaseCount, tmp.memberId as memberId FROM ("
            + "SELECT COUNT(1) as cnt, lc.advisorMemberId as memberId FROM LegalCase lc WHERE lc.advisorMemberId in :memberIdList AND lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL GROUP BY lc.advisorMemberId "
            + "UNION ALL "
            + "SELECT COUNT(1) as cnt, lc.assistantMemberId as memberId FROM LegalCase lc WHERE lc.assistantMemberId in :memberIdList AND lc.status = com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL GROUP BY lc.assistantMemberId "
            + ")tmp GROUP BY tmp.memberId")
    List<StatisticsByRoleInterface> statisticsManageCaseCount(@Param("memberIdList") List<String> memberIdList);

    List<LegalCase> findByDocStatusAndDocProcessingStartedAtBefore(CaseDocumentationStatus status,
            LocalDateTime threshold);

    /**
     * Atomically update only assessment_data JSONB column. Prevents stale-entity
     * overwrites of unrelated fields (e.g. case status) when the entity was loaded before
     * a long AI call.
     */
    @Modifying
    @Transactional
    @Query(value = "UPDATE legal_cases SET assessment_data = CAST(:data AS jsonb) WHERE id = :caseId",
            nativeQuery = true)
    int updateAssessmentData(@Param("caseId") String caseId, @Param("data") String data);

    /**
     * Atomically update client info from passport OCR. Only applies to PRE_CREATED and
     * PENDING_ACTIVATION cases. READY_TO_FILL and CLOSED are protected by the WHERE
     * clause, eliminating the race condition with activateCase().
     */
    @Modifying
    @Transactional
    @Query("UPDATE LegalCase c SET " + "c.clientName = COALESCE(:name, c.clientName), "
            + "c.clientNationality = COALESCE(:nationality, c.clientNationality), "
            + "c.status = com.cosxai.legalcase.domain.CaseStatus.PENDING_ACTIVATION " + "WHERE c.id = :caseId "
            + "AND c.status IN (com.cosxai.legalcase.domain.CaseStatus.PRE_CREATED, "
            + "com.cosxai.legalcase.domain.CaseStatus.PENDING_ACTIVATION)")
    int updateClientInfoFromPassport(@Param("caseId") String caseId, @Param("name") String name,
            @Param("nationality") String nationality);

}

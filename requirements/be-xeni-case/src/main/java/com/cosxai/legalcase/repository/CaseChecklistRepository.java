package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.CaseChecklist;
import com.cosxai.legalcase.repository.base.WorkspaceAwareRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Repository for CaseChecklist entities with workspace-aware filtering.
 */
public interface CaseChecklistRepository extends WorkspaceAwareRepository<CaseChecklist, String> {

    @EntityGraph(attributePaths = { "sections", "sections.evidence" })
    @Query("SELECT DISTINCT c FROM CaseChecklist c WHERE c.caseId = :caseId")
    Optional<CaseChecklist> findByCaseId(@Param("caseId") String caseId);

    boolean existsByCaseId(String caseId);

}

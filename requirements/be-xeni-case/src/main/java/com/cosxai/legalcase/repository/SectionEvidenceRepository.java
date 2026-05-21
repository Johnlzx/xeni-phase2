package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.SectionEvidence;
import com.cosxai.legalcase.enums.DocumentAnalysisStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repository for SectionEvidence entities.
 */
public interface SectionEvidenceRepository extends JpaRepository<SectionEvidence, String> {

    List<SectionEvidence> findBySectionId(String sectionId);

    List<SectionEvidence> findBySectionIdAndAnalysisStatus(String sectionId, DocumentAnalysisStatus status);

    boolean existsBySectionIdAndDocumentId(String sectionId, String documentId);

    Optional<SectionEvidence> findBySectionIdAndDocumentId(String sectionId, String documentId);

    @Modifying
    @Query("UPDATE SectionEvidence e SET e.analysisStatus = 'ANALYZED', e.analyzedAt = CURRENT_TIMESTAMP "
            + "WHERE e.section.id = :sectionId AND e.analysisStatus = com.cosxai.legalcase.enums.DocumentAnalysisStatus.PENDING")
    int markPendingAsAnalyzed(@Param("sectionId") String sectionId);

    // --- Case-level evidence queries (for assessment) ---

    List<SectionEvidence> findByCaseId(String caseId);

    boolean existsByCaseIdAndDocumentId(String caseId, String documentId);

    Optional<SectionEvidence> findByCaseIdAndDocumentId(String caseId, String documentId);

    void deleteByCaseIdAndDocumentId(String caseId, String documentId);

    @Modifying
    @Query("UPDATE SectionEvidence e SET e.analysisStatus = 'ANALYZED', e.analyzedAt = CURRENT_TIMESTAMP "
            + "WHERE e.caseId = :caseId AND e.analysisStatus = com.cosxai.legalcase.enums.DocumentAnalysisStatus.PENDING")
    int markPendingAsAnalyzedByCaseId(@Param("caseId") String caseId);

    @Modifying
    @Query("DELETE FROM SectionEvidence e WHERE e.caseId = :caseId "
            + "AND e.analysisStatus = com.cosxai.legalcase.enums.DocumentAnalysisStatus.STALE")
    int deleteStaleByCase(@Param("caseId") String caseId);

}

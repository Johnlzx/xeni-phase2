package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for case documents
 */
@Repository
public interface CaseDocumentRepository extends JpaRepository<CaseDocument, String> {

    /**
     * Find all documents for a case with pagination
     * @param caseId Case ID
     * @param pageable Pagination parameters
     * @return Page of documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId")
    Page<CaseDocument> findByCaseId(@Param("caseId") String caseId, Pageable pageable);

    /**
     * Find all documents for a case
     * @param caseId Case ID
     * @return List of documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId")
    List<CaseDocument> findAllByCaseId(@Param("caseId") String caseId);

    /**
     * Find a specific document in a case
     * @param caseId Case ID
     * @param documentId Document ID
     * @return The document, if found
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.id = :documentId")
    Optional<CaseDocument> findByCaseIdAndDocumentId(@Param("caseId") String caseId,
            @Param("documentId") String documentId);

    /**
     * Count documents for a case
     * @param caseId Case ID
     * @return Number of documents
     */
    @Query("SELECT COUNT(d) FROM CaseDocument d WHERE d.legalCase.id = :caseId")
    long countByCaseId(@Param("caseId") String caseId);

    /**
     * Find documents by type for a case
     * @param caseId Case ID
     * @param documentType Document type
     * @return List of documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.documentType = :documentType")
    List<CaseDocument> findByCaseIdAndDocumentType(@Param("caseId") String caseId,
            @Param("documentType") DocumentType documentType);

    /**
     * Find document by ID with legal case eagerly loaded
     * @param documentId Document ID
     * @return The document with eagerly loaded legal case, if found
     */
    @Query("SELECT d FROM CaseDocument d JOIN FETCH d.legalCase WHERE d.id = :documentId")
    Optional<CaseDocument> findByIdWithLegalCase(@Param("documentId") String documentId);

    /**
     * Find documents by storage ID for a case
     * @param caseId Case ID
     * @param storageId Storage ID
     * @return List of documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.storageId = :storageId")
    List<CaseDocument> findByCaseIdAndStorageId(@Param("caseId") String caseId, @Param("storageId") String storageId);

    /**
     * Find documents for a case that are currently being processed Upload phase removed -
     * documents start in SUBMITTED status
     * @param caseId Case ID
     * @return List of documents with processing status
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND "
            + "(d.status = 'SUBMITTED' OR d.status = 'OCR_PROCESSING' OR d.status = 'VALIDATING' OR d.status = 'PROFILE_CONSOLIDATING')")
    List<CaseDocument> findByCaseIdAndStatusIsProcessing(@Param("caseId") String caseId);

    /**
     * Find only active documents for a case
     * @param caseId Case ID
     * @return List of active documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.isActive = true")
    List<CaseDocument> findActiveByCaseId(@Param("caseId") String caseId);

    /**
     * Find documents by case ID that are successfully processed (excludes failed and
     * rejected documents for deduplication purposes) Upload phase removed - documents
     * start in SUBMITTED status
     * @param caseId Case ID
     * @return List of successfully processed documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND "
            + "d.status NOT IN ('REJECTED', 'OCR_FAILED', 'VALIDATION_FAILED') " + "AND d.storageId IS NOT NULL")
    List<CaseDocument> findSuccessfullyProcessedByCaseId(@Param("caseId") String caseId);

    /**
     * Find all documents for a case (both active and inactive) with pagination
     * @param caseId Case ID
     * @param pageable Pagination parameters
     * @return Page of all documents
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId ORDER BY d.isActive DESC, d.createdAt DESC")
    Page<CaseDocument> findAllByCaseIdOrderByActiveAndDate(@Param("caseId") String caseId, Pageable pageable);

    /**
     * Find active documents by type for a case
     * @param caseId Case ID
     * @param documentType Document type
     * @return List of active documents of the specified type
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.documentType = :documentType AND d.isActive = true")
    List<CaseDocument> findActiveByCaseIdAndDocumentType(@Param("caseId") String caseId,
            @Param("documentType") DocumentType documentType);

    /**
     * Find all documents (active and inactive) by type for a case
     * @param caseId Case ID
     * @param documentType Document type
     * @return List of all documents of the specified type
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.documentType = :documentType ORDER BY d.isActive DESC, d.createdAt DESC")
    List<CaseDocument> findAllByCaseIdAndDocumentTypeOrderByActiveAndDate(@Param("caseId") String caseId,
            @Param("documentType") DocumentType documentType);

    /**
     * Find documents by case ID and specific status
     * @param caseId Case ID
     * @param status Document status
     * @return List of documents with the specified status
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.status = :status")
    List<CaseDocument> findByCaseIdAndStatus(@Param("caseId") String caseId,
            @Param("status") CaseDocument.DocumentStatus status);

    /**
     * Find documents by case ID with VALIDATION_COMPLETED status (for consolidation)
     * @param caseId Case ID
     * @return List of validation completed documents ready for consolidation
     */
    @Query("SELECT d FROM CaseDocument d WHERE d.legalCase.id = :caseId AND d.status = 'VALIDATION_COMPLETED' AND d.metadataJson IS NOT NULL")
    List<CaseDocument> findValidationCompletedByCaseId(@Param("caseId") String caseId);

    /**
     * Deactivate all documents of a specific type for a case
     * @param caseId Case ID
     * @param documentType Document type
     * @return Number of documents updated
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CaseDocument d SET d.isActive = false WHERE d.legalCase.id = :caseId AND d.documentType = :documentType AND d.isActive = true")
    int deactivateDocumentsByType(@Param("caseId") String caseId, @Param("documentType") DocumentType documentType);

    /**
     * Find documents by storage ID (across all cases). Used for storage deletion event
     * cleanup.
     * @param storageId Storage ID
     * @return List of documents with matching storage ID
     */
    List<CaseDocument> findByStorageId(@Param("storageId") String storageId);

    /**
     * Find documents by storage IDs (across all cases). Used for batch storage deletion
     * event cleanup.
     * @param storageIds List of storage IDs
     * @return List of documents with matching storage IDs
     */
    List<CaseDocument> findByStorageIdIn(List<String> storageIds);

    /**
     * Delete documents by storage ID. Uses native query with soft delete for consistency.
     * @param storageId Storage ID
     * @return Number of documents deleted
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE case_documents SET deleted = true WHERE storage_id = :storageId AND deleted = false",
            nativeQuery = true)
    int deleteByStorageId(@Param("storageId") String storageId);

}
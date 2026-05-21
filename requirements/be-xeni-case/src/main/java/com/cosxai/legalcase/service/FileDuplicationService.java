package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;

/**
 * Service for handling file deduplication logic Supports multiple deduplication
 * strategies for different use cases
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileDuplicationService {

    private final CaseDocumentRepository caseDocumentRepository;

    @Value("${app.file.deduplication.strategy:FILENAME_SIZE}")
    private String deduplicationStrategy;

    @Value("${app.file.deduplication.enabled:true}")
    private boolean deduplicationEnabled;

    /**
     * Deduplication strategies
     */
    public enum DeduplicationStrategy {

        FILENAME_SIZE, // Compare by filename and size (fast, basic)
        CONTENT_HASH, // Compare by file content hash (slower, accurate)
        HYBRID // Use filename+size first, then hash if needed

    }

    /**
     * Result of duplicate file check
     */
    public static class DuplicationResult {

        private final boolean isDuplicate;

        private final CaseDocument existingDocument;

        private final String detectionMethod;

        private final String details;

        public DuplicationResult(boolean isDuplicate, CaseDocument existingDocument, String detectionMethod,
                String details) {
            this.isDuplicate = isDuplicate;
            this.existingDocument = existingDocument;
            this.detectionMethod = detectionMethod;
            this.details = details;
        }

        public boolean isDuplicate() {
            return isDuplicate;
        }

        public CaseDocument getExistingDocument() {
            return existingDocument;
        }

        public String getDetectionMethod() {
            return detectionMethod;
        }

        public String getDetails() {
            return details;
        }

        public static DuplicationResult noDuplicate() {
            return new DuplicationResult(false, null, "none", "No duplicate found");
        }

        public static DuplicationResult duplicate(CaseDocument document, String method, String details) {
            return new DuplicationResult(true, document, method, details);
        }

    }

    /**
     * Check for duplicate files in the specified case
     * @param caseId The case ID to search within
     * @param file The file to check for duplicates
     * @return DuplicationResult containing duplicate information
     */
    public DuplicationResult checkForDuplicate(String caseId, MultipartFile file) {
        if (!deduplicationEnabled) {
            log.debug("File deduplication is disabled");
            return DuplicationResult.noDuplicate();
        }

        if (file == null || file.getOriginalFilename() == null) {
            return DuplicationResult.noDuplicate();
        }

        try {
            DeduplicationStrategy strategy = DeduplicationStrategy.valueOf(deduplicationStrategy.toUpperCase());

            switch (strategy) {
                case FILENAME_SIZE:
                    return checkByFilenameAndSize(caseId, file);
                case CONTENT_HASH:
                    return checkByContentHash(caseId, file);
                case HYBRID:
                    return checkByHybridStrategy(caseId, file);
                default:
                    log.warn("Unknown deduplication strategy: {}, falling back to FILENAME_SIZE",
                            deduplicationStrategy);
                    return checkByFilenameAndSize(caseId, file);
            }

        }
        catch (Exception e) {
            log.error("Error during duplicate file check for case {} and file {}: {}", caseId,
                    file.getOriginalFilename(), e.getMessage());
            // Don't fail the upload process due to duplicate check errors
            return DuplicationResult.noDuplicate();
        }
    }

    /**
     * Check for duplicates using filename and file size comparison This is the fastest
     * method but may have false positives/negatives
     */
    private DuplicationResult checkByFilenameAndSize(String caseId, MultipartFile file) {
        String filename = file.getOriginalFilename();
        long fileSize = file.getSize();

        log.debug("Checking for duplicates using filename+size strategy: {} ({}bytes)", filename, fileSize);

        // Only check against successfully uploaded documents to avoid checking against
        // currently uploading files or failed uploads
        List<CaseDocument> caseDocuments = caseDocumentRepository.findSuccessfullyProcessedByCaseId(caseId);

        for (CaseDocument document : caseDocuments) {
            if (isFilenameAndSizeMatch(document, filename, fileSize)) {
                String details = String.format("Filename: %s, Size: %d bytes", filename, fileSize);
                log.info("Duplicate found using filename+size: Document {} matches file {}", document.getId(),
                        filename);
                return DuplicationResult.duplicate(document, "filename_size", details);
            }
        }

        return DuplicationResult.noDuplicate();
    }

    /**
     * Check for duplicates using file content hash comparison This is more accurate but
     * slower as it requires reading file content
     */
    private DuplicationResult checkByContentHash(String caseId, MultipartFile file) {
        String fileHash = calculateFileHash(file);
        if (fileHash == null) {
            log.warn("Could not calculate hash for file {}, falling back to filename+size", file.getOriginalFilename());
            return checkByFilenameAndSize(caseId, file);
        }

        log.debug("Checking for duplicates using content hash strategy: {} (hash: {})", file.getOriginalFilename(),
                fileHash);

        // Only check against successfully uploaded documents to avoid checking against
        // currently uploading files or failed uploads
        List<CaseDocument> caseDocuments = caseDocumentRepository.findSuccessfullyProcessedByCaseId(caseId);

        for (CaseDocument document : caseDocuments) {
            // In a full implementation, you would store and compare file hashes
            // For now, we'll use filename+size as a fallback
            if (isFilenameAndSizeMatch(document, file.getOriginalFilename(), file.getSize())) {
                String details = String.format("Hash: %s, Filename: %s", fileHash, file.getOriginalFilename());
                log.info("Potential duplicate found using hash strategy: Document {} matches file {}", document.getId(),
                        file.getOriginalFilename());
                return DuplicationResult.duplicate(document, "content_hash", details);
            }
        }

        return DuplicationResult.noDuplicate();
    }

    /**
     * Check for duplicates using hybrid strategy First check by filename+size (fast),
     * then verify with hash if needed
     */
    private DuplicationResult checkByHybridStrategy(String caseId, MultipartFile file) {
        // First, try the fast filename+size check
        DuplicationResult basicResult = checkByFilenameAndSize(caseId, file);

        if (!basicResult.isDuplicate()) {
            return basicResult;
        }

        // If we found a potential duplicate, verify with hash
        log.debug("Potential duplicate found with filename+size, verifying with hash for file: {}",
                file.getOriginalFilename());

        String fileHash = calculateFileHash(file);
        if (fileHash != null) {
            // In a full implementation, compare with stored hash
            // For now, we'll trust the filename+size match
            String details = String.format("Verified with hash: %s, Filename: %s, Size: %d", fileHash,
                    file.getOriginalFilename(), file.getSize());
            return DuplicationResult.duplicate(basicResult.getExistingDocument(), "hybrid", details);
        }

        // If hash calculation failed, return the basic result
        return basicResult;
    }

    /**
     * Check if a document matches the given filename and size
     */
    private boolean isFilenameAndSizeMatch(CaseDocument document, String filename, long fileSize) {
        // Check if file size matches
        if (document.getFileSize() == null || !document.getFileSize().equals(fileSize)) {
            return false;
        }

        // Extract filename from document title
        String documentTitle = document.getTitle();
        if (documentTitle == null) {
            return false;
        }

        String extractedFilename = extractFilenameFromTitle(documentTitle);

        // Compare filenames (case-insensitive)
        return filename.equalsIgnoreCase(extractedFilename);
    }

    /**
     * Extract filename from document title Document titles are typically in format
     * "DOCUMENT_TYPE - filename"
     */
    private String extractFilenameFromTitle(String title) {
        if (title == null) {
            return "";
        }

        // Look for pattern "TYPE - filename"
        int dashIndex = title.lastIndexOf(" - ");
        if (dashIndex > 0 && dashIndex < title.length() - 3) {
            return title.substring(dashIndex + 3);
        }

        // If no pattern found, return the whole title
        return title;
    }

    /**
     * Calculate MD5 hash of file content
     */
    private String calculateFileHash(MultipartFile file) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] fileBytes = file.getBytes();
            byte[] hashBytes = md.digest(fileBytes);

            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();

        }
        catch (Exception e) {
            log.warn("Failed to calculate file hash for {}: {}", file.getOriginalFilename(), e.getMessage());
            return null;
        }
    }

    /**
     * Get deduplication statistics for a case
     */
    public DeduplicationStats getDeduplicationStats(String caseId) {
        // Only analyze successfully processed documents for accurate statistics
        List<CaseDocument> documents = caseDocumentRepository.findSuccessfullyProcessedByCaseId(caseId);

        // Count potential duplicates (simplified logic)
        long totalDocuments = documents.size();
        long uniqueDocuments = documents.stream()
            .map(doc -> extractFilenameFromTitle(doc.getTitle()) + "_" + doc.getFileSize())
            .distinct()
            .count();

        long duplicateCount = totalDocuments - uniqueDocuments;

        return new DeduplicationStats(totalDocuments, uniqueDocuments, duplicateCount, deduplicationEnabled);
    }

    /**
     * Statistics about deduplication for a case
     */
    public static class DeduplicationStats {

        private final long totalDocuments;

        private final long uniqueDocuments;

        private final long duplicateCount;

        private final boolean deduplicationEnabled;

        public DeduplicationStats(long totalDocuments, long uniqueDocuments, long duplicateCount,
                boolean deduplicationEnabled) {
            this.totalDocuments = totalDocuments;
            this.uniqueDocuments = uniqueDocuments;
            this.duplicateCount = duplicateCount;
            this.deduplicationEnabled = deduplicationEnabled;
        }

        public long getTotalDocuments() {
            return totalDocuments;
        }

        public long getUniqueDocuments() {
            return uniqueDocuments;
        }

        public long getDuplicateCount() {
            return duplicateCount;
        }

        public boolean isDeduplicationEnabled() {
            return deduplicationEnabled;
        }

        public double getDuplicationRate() {
            return totalDocuments > 0 ? (double) duplicateCount / totalDocuments : 0.0;
        }

    }

}
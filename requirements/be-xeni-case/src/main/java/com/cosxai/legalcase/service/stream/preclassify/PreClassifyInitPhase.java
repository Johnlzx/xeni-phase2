package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.CaseDocument.DocumentStatus;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreClassifyInitPhase {

    private final CaseDocumentRepository caseDocumentRepository;

    private final LegalCaseRepository legalCaseRepository;

    private final StorageClient storageClient;

    private final DocumentGroupService documentGroupService;

    public InitSnapshot initializeWorkflow(String caseId, String targetGroupId) {
        VisaType visaType = getVisaType(caseId);
        DocumentGroup targetGroup = validateTargetGroup(caseId, targetGroupId);
        DocumentGroup initialGroup = determineInitialGroup(caseId, targetGroup);
        // Status updates moved to PreClassifyTaskTracker for concurrent task tracking

        return new InitSnapshot(visaType, targetGroup, initialGroup);
    }

    public InitResult initializeDocuments(String caseId, List<String> storageIds, DocumentGroup targetGroup) {
        try {
            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
            if (legalCase == null) {
                log.error("Legal case not found: {}", caseId);
                return new InitResult(List.of(), Map.of());
            }

            DocumentDetailsRequest request = DocumentDetailsRequest.builder()
                .documentIds(storageIds)
                .includePages(true)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(3600)
                .build();
            ResponseEntity<List<CloudFileResponse>> response = storageClient.getDocumentDetails(request);
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                log.error("Failed to get file details from storage service");
                return new InitResult(List.of(), Map.of());
            }

            List<CloudFileResponse> cloudFiles = response.getBody();
            Map<String, CloudFileResponse> cloudFilesByStorageId = cloudFiles.stream()
                .collect(Collectors.toMap(CloudFileResponse::getId, f -> f));

            if (targetGroup != null) {
                int incomingPages = cloudFiles.stream()
                    .mapToInt(file -> file.getPages() != null ? file.getPages().size() : 0)
                    .sum();
                documentGroupService.validateGroupPageCapacity(targetGroup.getId(), incomingPages,
                        "pre-classify upload");
            }

            int filesWithPages = (int) cloudFiles.stream()
                .filter(f -> f.getPages() != null && !f.getPages().isEmpty())
                .count();
            log.info("Phase INIT: {} of {} files have pre-extracted pages from storage service", filesWithPages,
                    cloudFiles.size());

            List<CaseDocument> documents = cloudFiles.stream()
                .map(file -> CaseDocument.builder()
                    .legalCase(legalCase)
                    .title(file.getOriginalName())
                    .filePath(file.getStoragePath())
                    .fileType(file.getFileType())
                    .fileSize(file.getFileSize())
                    .storageId(file.getId())
                    .status(DocumentStatus.PENDING_CLASSIFICATION)
                    .documentType(DocumentType.UNCLASSIFIED)
                    .documentCategory(CaseDocument.DocumentCategory.fromDocumentType(DocumentType.UNCLASSIFIED))
                    .isActive(false)
                    .build())
                .toList();

            List<CaseDocument> savedDocuments = caseDocumentRepository.saveAll(documents);
            legalCase.incrementDocumentsVersion();
            legalCaseRepository.save(legalCase);

            log.info("Phase INIT: Created {} pending documents", savedDocuments.size());
            return new InitResult(savedDocuments, cloudFilesByStorageId);

        }
        catch (IllegalStateException e) {
            throw e;
        }
        catch (Exception e) {
            log.error("Failed to initialize documents: {}", e.getMessage(), e);
            return new InitResult(List.of(), Map.of());
        }
    }

    private VisaType getVisaType(String caseId) {
        return legalCaseRepository.findById(caseId).map(LegalCase::getVisaType).orElse(null);
    }

    private DocumentGroup determineInitialGroup(String caseId, DocumentGroup targetGroup) {
        if (targetGroup != null) {
            log.info("Target group specified: {}. Pages will go directly to target.", targetGroup.getId());
            return targetGroup;
        }

        DocumentGroup initialGroup = documentGroupService.findOrCreateUnclassifiedGroup(caseId);
        log.info("Pages will be placed in UNCLASSIFIED group {} before classification", initialGroup.getId());
        return initialGroup;
    }

    private DocumentGroup validateTargetGroup(String caseId, String targetGroupId) {
        if (targetGroupId == null || targetGroupId.isBlank()) {
            return null;
        }

        DocumentGroup group = documentGroupService.findById(targetGroupId)
            .orElseThrow(() -> new IllegalArgumentException("Target group not found: " + targetGroupId));

        if (!caseId.equals(group.getLegalCase().getId())) {
            throw new IllegalArgumentException("Target group does not belong to this case");
        }

        if (group.getStatus() == DocumentGroup.GroupStatus.PROCESSING) {
            throw new IllegalArgumentException("Cannot add files to a group that is currently processing");
        }

        return group;
    }

    public record InitSnapshot(VisaType visaType, DocumentGroup targetGroup, DocumentGroup initialGroup) {
    }

    public record InitResult(List<CaseDocument> documents, Map<String, CloudFileResponse> cloudFilesByStorageId) {
    }

}

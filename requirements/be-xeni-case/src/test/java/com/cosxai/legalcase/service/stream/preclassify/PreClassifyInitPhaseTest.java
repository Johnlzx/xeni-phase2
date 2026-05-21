package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.PageInfo;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PreClassifyInitPhaseTest {

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private StorageClient storageClient;

    @Mock
    private DocumentGroupService documentGroupService;

    private PreClassifyInitPhase preClassifyInitPhase;

    private static final String CASE_ID = "case-id";

    @BeforeEach
    void setUp() {
        preClassifyInitPhase = new PreClassifyInitPhase(caseDocumentRepository, legalCaseRepository, storageClient,
                documentGroupService);
    }

    @Test
    void initializeDocuments_shouldThrowException_whenTargetGroupExceedsPageLimit() {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = new DocumentGroup();
        targetGroup.setId("target-group-id");

        CloudFileResponse file1 = CloudFileResponse.builder()
            .id("storage-1")
            .pages(List.of(PageInfo.builder().pageIndex(0).build(), PageInfo.builder().pageIndex(1).build()))
            .build();
        CloudFileResponse file2 = CloudFileResponse.builder()
            .id("storage-2")
            .pages(List.of(PageInfo.builder().pageIndex(0).build(), PageInfo.builder().pageIndex(1).build(),
                    PageInfo.builder().pageIndex(2).build()))
            .build();

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(storageClient.getDocumentDetails(any())).thenReturn(ResponseEntity.ok(List.of(file1, file2)));
        doThrow(new IllegalStateException(
                "Let's keep it under 100. The current selection exceeds our single-merge capacity."))
            .when(documentGroupService)
            .validateGroupPageCapacity("target-group-id", 5, "pre-classify upload");

        assertThatThrownBy(
                () -> preClassifyInitPhase.initializeDocuments(CASE_ID, List.of("storage-1", "storage-2"), targetGroup))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Let's keep it under 100. The current selection exceeds our single-merge capacity.");

        verify(caseDocumentRepository, never()).saveAll(anyList());
    }

}

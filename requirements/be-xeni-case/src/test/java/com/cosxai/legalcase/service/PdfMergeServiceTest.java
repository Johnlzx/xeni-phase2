package com.cosxai.legalcase.service;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PdfMergeServiceTest {

    @Mock
    private StorageFileDownloader storageFileDownloader;

    @Mock
    private StorageClient storageClient;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    private PdfMergeService pdfMergeService;

    private static final String CASE_ID = "test-case-id";

    private static final String DOC_ID_1 = "doc-1";

    private static final String DOC_ID_2 = "doc-2";

    @BeforeEach
    void setUp() {
        pdfMergeService = new PdfMergeService(storageFileDownloader, storageClient, caseDocumentRepository,
                legalCaseRepository);
    }

    @Test
    void mergePdfs_shouldMergeAndUpload_whenValidDocuments() throws Exception {
        // Given
        LegalCase legalCase = new LegalCase();
        CaseDocument doc1 = createMockDocument(DOC_ID_1, "doc1.pdf", "storage-1");
        CaseDocument doc2 = createMockDocument(DOC_ID_2, "doc2.pdf", "storage-2");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(caseDocumentRepository.findById(DOC_ID_1)).thenReturn(Optional.of(doc1));
        when(caseDocumentRepository.findById(DOC_ID_2)).thenReturn(Optional.of(doc2));
        when(storageFileDownloader.downloadFileAsBytes("storage-1")).thenReturn(createSimplePdf(1));
        when(storageFileDownloader.downloadFileAsBytes("storage-2")).thenReturn(createSimplePdf(2));

        CloudFileResponse uploadResponse = CloudFileResponse.builder()
            .id("merged-storage-id")
            .storagePath("/merged/path")
            .originalName("PASSPORT_Merged_20260105.pdf")
            .fileSize(5000L)
            .build();
        when(storageClient.uploadFile(any(MultipartFile.class))).thenReturn(ResponseEntity.ok(uploadResponse));
        when(caseDocumentRepository.save(any(CaseDocument.class))).thenAnswer(invocation -> {
            CaseDocument doc = invocation.getArgument(0);
            doc.setId("merged-doc-id");
            return doc;
        });
        when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(legalCase);

        // When
        CaseDocument result = pdfMergeService.mergePdfs(List.of(DOC_ID_1, DOC_ID_2), CASE_ID, DocumentType.PASSPORT,
                null);

        // Then
        assertThat(result.getId()).isEqualTo("merged-doc-id");
        assertThat(result.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
        assertThat(result.getSourceType()).isEqualTo("MERGED");
        assertThat(result.getStatus()).isEqualTo(CaseDocument.DocumentStatus.SUBMITTED);

        verify(storageClient).uploadFile(any(MultipartFile.class));
        verify(caseDocumentRepository).save(any(CaseDocument.class));
    }

    @Test
    void mergePdfs_shouldInvokeProgressCallback() throws Exception {
        // Given
        LegalCase legalCase = new LegalCase();
        CaseDocument doc1 = createMockDocument(DOC_ID_1, "doc1.pdf", "storage-1");
        CaseDocument doc2 = createMockDocument(DOC_ID_2, "doc2.pdf", "storage-2");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(caseDocumentRepository.findById(DOC_ID_1)).thenReturn(Optional.of(doc1));
        when(caseDocumentRepository.findById(DOC_ID_2)).thenReturn(Optional.of(doc2));
        when(storageFileDownloader.downloadFileAsBytes(anyString())).thenReturn(createSimplePdf(1));

        CloudFileResponse uploadResponse = CloudFileResponse.builder()
            .id("merged-storage-id")
            .storagePath("/merged/path")
            .originalName("merged.pdf")
            .fileSize(5000L)
            .build();
        when(storageClient.uploadFile(any(MultipartFile.class))).thenReturn(ResponseEntity.ok(uploadResponse));
        when(caseDocumentRepository.save(any(CaseDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(legalCase);

        AtomicInteger callCount = new AtomicInteger(0);

        // When
        pdfMergeService.mergePdfs(List.of(DOC_ID_1, DOC_ID_2), CASE_ID, DocumentType.PASSPORT, (current, total) -> {
            callCount.incrementAndGet();
            assertThat(total).isEqualTo(2);
        });

        // Then
        assertThat(callCount.get()).isEqualTo(2);
    }

    @Test
    void mergePdfs_shouldThrowException_whenCaseNotFound() {
        // Given
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> pdfMergeService.mergePdfs(List.of(DOC_ID_1), CASE_ID, DocumentType.PASSPORT, null))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void mergePdfs_shouldThrowException_whenDocumentNotFound() {
        // Given
        LegalCase legalCase = new LegalCase();
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(caseDocumentRepository.findById(DOC_ID_1)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> pdfMergeService.mergePdfs(List.of(DOC_ID_1), CASE_ID, DocumentType.PASSPORT, null))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void mergePdfs_shouldThrowException_whenDownloadFails() throws Exception {
        // Given
        LegalCase legalCase = new LegalCase();
        CaseDocument doc = createMockDocument(DOC_ID_1, "doc1.pdf", "storage-1");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(caseDocumentRepository.findById(DOC_ID_1)).thenReturn(Optional.of(doc));
        when(storageFileDownloader.downloadFileAsBytes("storage-1")).thenThrow(new IOException("Download failed"));

        // When & Then
        assertThatThrownBy(() -> pdfMergeService.mergePdfs(List.of(DOC_ID_1), CASE_ID, DocumentType.PASSPORT, null))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Failed to download");
    }

    @Test
    void mergePdfs_shouldUseDocumentTypeInFilename() throws Exception {
        // Given
        LegalCase legalCase = new LegalCase();
        CaseDocument doc1 = createMockDocument(DOC_ID_1, "doc1.pdf", "storage-1");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(caseDocumentRepository.findById(DOC_ID_1)).thenReturn(Optional.of(doc1));
        when(storageFileDownloader.downloadFileAsBytes("storage-1")).thenReturn(createSimplePdf(1));

        CloudFileResponse uploadResponse = CloudFileResponse.builder()
            .id("merged-storage-id")
            .storagePath("/merged/path")
            .originalName("UTILITY_BILL_Merged_20260105.pdf")
            .fileSize(5000L)
            .build();
        when(storageClient.uploadFile(any(MultipartFile.class))).thenReturn(ResponseEntity.ok(uploadResponse));
        when(caseDocumentRepository.save(any(CaseDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(legalCase);

        // When
        pdfMergeService.mergePdfs(List.of(DOC_ID_1), CASE_ID, DocumentType.UTILITY_BILL, null);

        // Then
        ArgumentCaptor<MultipartFile> captor = ArgumentCaptor.forClass(MultipartFile.class);
        verify(storageClient).uploadFile(captor.capture());
        assertThat(captor.getValue().getOriginalFilename()).contains("UTILITY_BILL");
    }

    @Test
    void countPagesInPdf_shouldReturnPageCount() throws Exception {
        // Given
        byte[] pdfBytes = createSimplePdf(3);

        // When
        int count = pdfMergeService.countPagesInPdf(pdfBytes);

        // Then
        assertThat(count).isEqualTo(3);
    }

    @Test
    void countPagesInPdf_shouldReturnZero_whenInvalidPdf() {
        // Given
        byte[] invalidPdf = "not a pdf".getBytes();

        // When
        int count = pdfMergeService.countPagesInPdf(invalidPdf);

        // Then
        assertThat(count).isEqualTo(0);
    }

    private CaseDocument createMockDocument(String id, String title, String storageId) {
        CaseDocument doc = new CaseDocument();
        doc.setId(id);
        doc.setTitle(title);
        doc.setStorageId(storageId);
        doc.setFileType("application/pdf");
        return doc;
    }

    private byte[] createSimplePdf(int pageCount) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pageCount; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

}

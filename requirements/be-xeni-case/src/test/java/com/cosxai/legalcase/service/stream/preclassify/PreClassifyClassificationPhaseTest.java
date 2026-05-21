package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PreClassifyClassificationPhaseTest {

    @Test
    @DisplayName("should update in-memory pages with classification results")
    void shouldUpdateInMemoryPagesWithClassificationResults() {
        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            pages.add(createDocumentPage("page-" + i, i));
        }

        List<PageClassificationResult> results = List.of(
                createClassificationResult("page-0", DocumentType.PASSPORT, 0.95),
                createClassificationResult("page-1", DocumentType.BANK_STATEMENT, 0.88),
                createClassificationResult("page-2", DocumentType.EMPLOYMENT_CONTRACT, 0.92));

        PreClassifyClassificationPhase.updateInMemoryPages(pages, results);

        assertThat(pages.get(0).getDetectedDocumentType()).isEqualTo(DocumentType.PASSPORT);
        assertThat(pages.get(0).getClassificationConfidence()).isEqualTo(0.95);

        assertThat(pages.get(1).getDetectedDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
        assertThat(pages.get(1).getClassificationConfidence()).isEqualTo(0.88);

        assertThat(pages.get(2).getDetectedDocumentType()).isEqualTo(DocumentType.EMPLOYMENT_CONTRACT);
        assertThat(pages.get(2).getClassificationConfidence()).isEqualTo(0.92);
    }

    @Test
    @DisplayName("should handle missing results gracefully")
    void shouldHandleMissingResultsGracefully() {
        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            pages.add(createDocumentPage("page-" + i, i));
        }

        List<PageClassificationResult> results = List.of(
                createClassificationResult("page-0", DocumentType.PASSPORT, 0.95),
                createClassificationResult("page-2", DocumentType.BANK_STATEMENT, 0.88));

        PreClassifyClassificationPhase.updateInMemoryPages(pages, results);

        assertThat(pages.get(0).getDetectedDocumentType()).isEqualTo(DocumentType.PASSPORT);
        assertThat(pages.get(1).getDetectedDocumentType()).isNull();
        assertThat(pages.get(2).getDetectedDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
    }

    private DocumentPage createDocumentPage(String pageId, int pageIndex) {
        DocumentPage page = new DocumentPage();
        page.setId(pageId);
        page.setPageIndex(pageIndex);
        return page;
    }

    private PageClassificationResult createClassificationResult(String pageId, DocumentType type, double confidence) {
        return PageClassificationResult.builder()
            .pageId(pageId)
            .documentType(type)
            .confidence(confidence)
            .isDocumentBoundary(false)
            .build();
    }

}

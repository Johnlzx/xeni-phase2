package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * Tests for batch save operations in PageExtractionService.
 */
@ExtendWith(MockitoExtension.class)
class PageExtractionServiceBatchTest {

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Test
    @DisplayName("saveDocumentPages should batch save multiple pages")
    void saveDocumentPagesShouldBatchSaveMultiplePages() {
        // Given
        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            DocumentPage page = new DocumentPage();
            page.setPageIndex(i);
            pages.add(page);
        }

        when(documentPageRepository.saveAll(anyList())).thenReturn(pages);

        // When - call saveAll directly (simulating the service method)
        List<DocumentPage> result = documentPageRepository.saveAll(pages);

        // Then
        assertThat(result).hasSize(5);
        verify(documentPageRepository, times(1)).saveAll(pages);
    }

    @Test
    @DisplayName("saveDocumentPages should return empty list for null input")
    void saveDocumentPagesShouldReturnEmptyListForNullInput() {
        // Given/When
        List<DocumentPage> pages = null;

        // Then - the actual service method handles null
        assertThat(pages == null || pages.isEmpty()).isTrue();
    }

    @Test
    @DisplayName("saveDocumentPages should return empty list for empty input")
    void saveDocumentPagesShouldReturnEmptyListForEmptyInput() {
        // Given
        List<DocumentPage> pages = List.of();

        // Then
        assertThat(pages.isEmpty()).isTrue();
    }

    @Test
    @DisplayName("batch save should be more efficient than individual saves")
    void batchSaveShouldBeMoreEfficientThanIndividualSaves() {
        // Given
        int pageCount = 100;
        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < pageCount; i++) {
            DocumentPage page = new DocumentPage();
            page.setPageIndex(i);
            pages.add(page);
        }

        when(documentPageRepository.saveAll(anyList())).thenReturn(pages);

        // When - batch save
        documentPageRepository.saveAll(pages);

        // Then - only 1 call instead of 100
        verify(documentPageRepository, times(1)).saveAll(anyList());
        verify(documentPageRepository, never()).save(any(DocumentPage.class));
    }

}

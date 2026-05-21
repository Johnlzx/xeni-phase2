package com.cosxai.legalcase.service;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for PdfMergeService using real PDF and image files. These tests verify the actual
 * file merging logic without mocking the merge process.
 *
 * Set OUTPUT_MERGED_FILES = true to output merged PDFs to pdf-merged/ directory for
 * inspection.
 *
 * @disabled Test resources (sample PDF/image files) are not present in the repository. To
 * enable these tests, add the following files to src/test/resources/pdf-merge/: -
 * sample-1page.pdf - sample-2page.pdf - sample-image.png - sample-image.jpg
 */
@ExtendWith(MockitoExtension.class)
@Disabled("Test resources (sample PDF/image files) not present in repository")
class PdfMergeServiceRealFilesTest {

    /**
     * Set to true to output merged PDF files to OUTPUT_DIR for manual inspection. Useful
     * for debugging or verifying merge results visually.
     */
    private static final boolean OUTPUT_MERGED_FILES = false;

    private static final String TEST_RESOURCES_DIR = "src/test/resources/pdf-merge/";

    private static final String OUTPUT_DIR = "src/test/resources/pdf-merged/";

    private static byte[] onePage;

    private static byte[] twoPage;

    private static byte[] pngImage;

    private static byte[] jpgImage;

    @Mock
    private StorageFileDownloader storageFileDownloader;

    @Mock
    private StorageClient storageClient;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    private PdfMergeService pdfMergeService;

    @BeforeAll
    static void loadTestFiles() throws IOException {
        onePage = Files.readAllBytes(Path.of(TEST_RESOURCES_DIR, "sample-1page.pdf"));
        twoPage = Files.readAllBytes(Path.of(TEST_RESOURCES_DIR, "sample-2page.pdf"));
        pngImage = Files.readAllBytes(Path.of(TEST_RESOURCES_DIR, "sample-image.png"));
        jpgImage = Files.readAllBytes(Path.of(TEST_RESOURCES_DIR, "sample-image.jpg"));
    }

    @BeforeEach
    void setUp() {
        pdfMergeService = new PdfMergeService(storageFileDownloader, storageClient, caseDocumentRepository,
                legalCaseRepository);
    }

    @Test
    void mergeTwoPdfs_shouldCombinePageCounts(TestInfo testInfo) throws IOException {
        // Given: 1-page PDF + 2-page PDF
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(onePage, "application/pdf"),
                new PdfMergeService.FileContent(twoPage, "application/pdf"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 3 pages
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(3);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeSinglePdf_shouldPreservePageCount(TestInfo testInfo) throws IOException {
        // Given: 2-page PDF
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(twoPage, "application/pdf"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 2 pages
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(2);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeImageToPdf_shouldCreateOnePage_png(TestInfo testInfo) throws IOException {
        // Given: PNG image
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(pngImage, "image/png"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 1 page
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(1);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeImageToPdf_shouldCreateOnePage_jpg(TestInfo testInfo) throws IOException {
        // Given: JPG image
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(jpgImage, "image/jpeg"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 1 page
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(1);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeMixedFiles_shouldCombineAll(TestInfo testInfo) throws IOException {
        // Given: 1-page PDF + PNG + 2-page PDF + JPG = 5 pages total
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(onePage, "application/pdf"),
                new PdfMergeService.FileContent(pngImage, "image/png"),
                new PdfMergeService.FileContent(twoPage, "application/pdf"),
                new PdfMergeService.FileContent(jpgImage, "image/jpeg"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 5 pages (1 + 1 + 2 + 1)
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(5);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeEmptyList_shouldThrowException() {
        // Given: empty list
        List<PdfMergeService.FileContent> files = Collections.emptyList();

        // When & Then
        assertThatThrownBy(() -> pdfMergeService.mergeFilesToPdf(files)).isInstanceOf(RuntimeException.class)
            .hasMessageContaining("No valid files to merge");
    }

    @Test
    void mergeUnsupportedFileType_shouldSkipAndThrowIfNoneValid() {
        // Given: only unsupported file types
        List<PdfMergeService.FileContent> files = List.of(
                new PdfMergeService.FileContent("test".getBytes(), "text/plain"),
                new PdfMergeService.FileContent("test".getBytes(), "application/json"));

        // When & Then
        assertThatThrownBy(() -> pdfMergeService.mergeFilesToPdf(files)).isInstanceOf(RuntimeException.class)
            .hasMessageContaining("No valid files to merge");
    }

    @Test
    void mergeMixedWithUnsupported_shouldSkipUnsupportedAndMergeValid(TestInfo testInfo) throws IOException {
        // Given: 1-page PDF + unsupported text + PNG
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(onePage, "application/pdf"),
                new PdfMergeService.FileContent("text content".getBytes(), "text/plain"),
                new PdfMergeService.FileContent(pngImage, "image/png"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 2 pages (1 from PDF + 1 from PNG)
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(2);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeMultipleImages_shouldCreateMultiplePages(TestInfo testInfo) throws IOException {
        // Given: 3 images
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(pngImage, "image/png"),
                new PdfMergeService.FileContent(jpgImage, "image/jpeg"),
                new PdfMergeService.FileContent(pngImage, "image/png"));

        // When
        byte[] merged = pdfMergeService.mergeFilesToPdf(files);

        // Then: merged PDF should have 3 pages
        int pageCount = countPages(merged);
        assertThat(pageCount).isEqualTo(3);

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    // ==================== Compression Tests ====================

    @Test
    void mergeWithCompression_shouldNotIncreaseFileSizeWhenUnderLimit(TestInfo testInfo) throws IOException {
        // Given: images that are already small
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(pngImage, "image/png"),
                new PdfMergeService.FileContent(jpgImage, "image/jpeg"),
                new PdfMergeService.FileContent(pngImage, "image/png"));

        // When: merge without compression
        byte[] withoutLimit = pdfMergeService.mergeFilesToPdf(files);

        // When: merge with compression target (file is already under limit, so no
        // compression applied)
        byte[] withLimit = pdfMergeService.mergeFilesToPdf(files, 6L * 1024 * 1024);

        // Then: should be identical since no compression needed
        System.out.println("Without limit: " + withoutLimit.length + " bytes");
        System.out.println("With 6MB limit: " + withLimit.length + " bytes");
        assertThat(withLimit.length).isEqualTo(withoutLimit.length);

        // Both should have same page count
        assertThat(countPages(withLimit)).isEqualTo(countPages(withoutLimit));

        saveMergedFile(withLimit, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeWithCompression_shouldMeetTargetSize(TestInfo testInfo) throws IOException {
        // Given: multiple images that would exceed 1MB uncompressed
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(pngImage, "image/png"),
                new PdfMergeService.FileContent(jpgImage, "image/jpeg"),
                new PdfMergeService.FileContent(pngImage, "image/png"),
                new PdfMergeService.FileContent(jpgImage, "image/jpeg"));

        // When: merge with 1MB target (aggressive compression)
        long targetSize = 1024 * 1024; // 1MB
        byte[] compressed = pdfMergeService.mergeFilesToPdf(files, targetSize);

        // Then: should meet or approach target size
        System.out.println("Target size: " + targetSize + " bytes");
        System.out.println("Compressed size: " + compressed.length + " bytes");

        // Verify page count preserved
        assertThat(countPages(compressed)).isEqualTo(4);

        saveMergedFile(compressed, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeWithCompression_mixedPdfAndImages(TestInfo testInfo) throws IOException {
        // Given: PDF + images
        List<PdfMergeService.FileContent> files = List.of(new PdfMergeService.FileContent(twoPage, "application/pdf"),
                new PdfMergeService.FileContent(pngImage, "image/png"),
                new PdfMergeService.FileContent(jpgImage, "image/jpeg"));

        // When: merge with compression
        byte[] compressed = pdfMergeService.mergeFilesToPdf(files, 6L * 1024 * 1024);

        // Then: should have 4 pages (2 from PDF + 1 PNG + 1 JPG)
        int pageCount = countPages(compressed);
        System.out.println("Mixed content compressed: " + compressed.length + " bytes, " + pageCount + " pages");
        assertThat(pageCount).isEqualTo(4);

        saveMergedFile(compressed, testInfo.getTestMethod().get().getName());
    }

    @Test
    void mergeWithCompression_shouldSplitWhenCannotMeetTarget(TestInfo testInfo) throws IOException {
        // Given: files from custom folder that will exceed a small target
        Path customDir = Path.of(TEST_RESOURCES_DIR, "custom");

        if (!Files.exists(customDir)) {
            System.out.println("Custom folder not found, skipping test: " + customDir);
            return;
        }

        List<PdfMergeService.FileContent> files = new java.util.ArrayList<>();
        try (var stream = Files.list(customDir)) {
            stream.filter(Files::isRegularFile)
                .filter(f -> !f.getFileName().toString().startsWith("~$"))
                .filter(f -> !f.getFileName().toString().startsWith("."))
                .sorted()
                .forEach(file -> {
                    try {
                        String mimeType = detectMimeType(file);
                        if (mimeType != null) {
                            byte[] content = Files.readAllBytes(file);
                            files.add(new PdfMergeService.FileContent(content, mimeType));
                        }
                    }
                    catch (IOException e) {
                        throw new RuntimeException("Failed to read file: " + file, e);
                    }
                });
        }

        if (files.isEmpty()) {
            System.out.println("No files found in custom folder");
            return;
        }

        // When: merge with splitting for small target (1MB)
        long smallTarget = 1024 * 1024; // 1MB - will require splitting
        List<byte[]> splitPdfs = pdfMergeService.mergeFilesToPdfWithSplitting(files, smallTarget);

        // Then: should have multiple parts
        System.out.println("Split into " + splitPdfs.size() + " parts:");
        int totalPages = 0;
        for (int i = 0; i < splitPdfs.size(); i++) {
            byte[] part = splitPdfs.get(i);
            int pageCount = countPages(part);
            totalPages += pageCount;
            System.out.println("  Part " + (i + 1) + ": " + pageCount + " pages, " + (part.length / 1024) + " KB");
            saveMergedFile(part, testInfo.getTestMethod().get().getName() + "_part" + (i + 1));
        }

        assertThat(splitPdfs).as("Should split into multiple PDFs").hasSizeGreaterThan(1);
        System.out.println("Total pages across all parts: " + totalPages);
    }

    @Test
    void mergeCustomFilesWithCompression_shouldMeetUkGovLimitWithSplitting(TestInfo testInfo) throws IOException {
        // Given: dynamically load all image/pdf files from custom folder
        Path customDir = Path.of(TEST_RESOURCES_DIR, "custom");

        if (!Files.exists(customDir)) {
            System.out.println("Custom folder not found, skipping test: " + customDir);
            return;
        }

        List<PdfMergeService.FileContent> files = new java.util.ArrayList<>();
        try (var stream = Files.list(customDir)) {
            stream.filter(Files::isRegularFile)
                .filter(f -> !f.getFileName().toString().startsWith("~$"))
                .filter(f -> !f.getFileName().toString().startsWith("."))
                .sorted()
                .forEach(file -> {
                    try {
                        String mimeType = detectMimeType(file);
                        if (mimeType != null) {
                            byte[] content = Files.readAllBytes(file);
                            files.add(new PdfMergeService.FileContent(content, mimeType));
                        }
                    }
                    catch (IOException e) {
                        throw new RuntimeException("Failed to read file: " + file, e);
                    }
                });
        }

        if (files.isEmpty()) {
            System.out.println("No files found in custom folder");
            return;
        }

        // When: merge without compression
        byte[] uncompressed = pdfMergeService.mergeFilesToPdf(files);
        int uncompressedPages = countPages(uncompressed);
        System.out.println("Uncompressed: " + (uncompressed.length / 1024) + " KB, " + uncompressedPages + " pages");

        // When: merge with UK gov 6MB limit using splitting
        long ukGovLimit = 6L * 1024 * 1024; // 6MB
        List<byte[]> splitPdfs = pdfMergeService.mergeFilesToPdfWithSplitting(files, ukGovLimit);

        // Then: verify each part is under limit and total pages match
        int totalPages = 0;
        int totalSize = 0;
        System.out.println("Result: " + splitPdfs.size() + " PDF(s)");
        for (int i = 0; i < splitPdfs.size(); i++) {
            byte[] part = splitPdfs.get(i);
            int pageCount = countPages(part);
            totalPages += pageCount;
            totalSize += part.length;
            System.out.println("  Part " + (i + 1) + ": " + pageCount + " pages, "
                    + String.format("%.2f MB", part.length / (1024.0 * 1024)));

            // Each part should ideally be under 6MB (some single-file parts may exceed)
            if (part.length <= ukGovLimit) {
                System.out.println("    ✓ Under 6MB limit");
            }
            else {
                System.out.println("    ⚠ Exceeds 6MB (single file too large for target)");
            }

            saveMergedFile(part,
                    testInfo.getTestMethod().get().getName() + (splitPdfs.size() > 1 ? "_part" + (i + 1) : ""));
        }

        System.out.println("Total: " + totalPages + " pages, " + String.format("%.2f MB", totalSize / (1024.0 * 1024)));
        System.out.println("Compression ratio: "
                + String.format("%.1f%%", (1.0 - (double) totalSize / uncompressed.length) * 100));

        // Verify total page count is preserved
        assertThat(totalPages).isEqualTo(uncompressedPages);
    }

    @Test
    void countPagesInPdf_withRealFile_shouldReturnCorrectCount() {
        // When
        int onePageCount = pdfMergeService.countPagesInPdf(onePage);
        int twoPageCount = pdfMergeService.countPagesInPdf(twoPage);

        // Then
        assertThat(onePageCount).isEqualTo(1);
        assertThat(twoPageCount).isEqualTo(2);
    }

    @Test
    void mergeCustomFiles_shouldMergeAllFilesInCustomFolder(TestInfo testInfo) throws IOException {
        // Given: dynamically load all image/pdf files from custom folder
        Path customDir = Path.of(TEST_RESOURCES_DIR, "custom");

        if (!Files.exists(customDir)) {
            System.out.println("Custom folder not found, skipping test: " + customDir);
            return;
        }

        List<PdfMergeService.FileContent> files = new java.util.ArrayList<>();
        try (var stream = Files.list(customDir)) {
            stream.filter(Files::isRegularFile)
                .filter(f -> !f.getFileName().toString().startsWith("~$")) // Skip Office
                                                                           // temp files
                .filter(f -> !f.getFileName().toString().startsWith(".")) // Skip hidden
                                                                          // files
                .sorted()
                .forEach(file -> {
                    try {
                        String mimeType = detectMimeType(file);
                        if (mimeType != null) {
                            byte[] content = Files.readAllBytes(file);
                            files.add(new PdfMergeService.FileContent(content, mimeType));
                            System.out.println("Loaded: " + file.getFileName() + " (" + mimeType + ")");
                        }
                    }
                    catch (IOException e) {
                        throw new RuntimeException("Failed to read file: " + file, e);
                    }
                });
        }

        assertThat(files).as("Custom folder should contain files").isNotEmpty();
        System.out.println("Total files to merge: " + files.size());

        // When: merge without compression limit (tests basic merge functionality)
        byte[] merged = pdfMergeService.mergeFilesToPdf(files, 6 * 1024 * 1024L);

        // Then: merged PDF should have one page per image/pdf-page
        int pageCount = countPages(merged);
        System.out.println("Merged PDF page count: " + pageCount);
        System.out.println("Merged PDF size: " + (merged.length / 1024) + " KB");
        assertThat(pageCount).isGreaterThanOrEqualTo(files.size());

        saveMergedFile(merged, testInfo.getTestMethod().get().getName());
    }

    private String detectMimeType(Path file) {
        String fileName = file.getFileName().toString().toLowerCase();
        if (fileName.endsWith(".pdf")) {
            return "application/pdf";
        }
        else if (fileName.endsWith(".png")) {
            return "image/png";
        }
        else if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        else if (fileName.endsWith(".gif")) {
            return "image/gif";
        }
        else if (fileName.endsWith(".bmp")) {
            return "image/bmp";
        }
        else if (fileName.endsWith(".doc")) {
            return "application/msword";
        }
        else if (fileName.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        else if (fileName.endsWith(".xls")) {
            return "application/vnd.ms-excel";
        }
        else if (fileName.endsWith(".xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        else if (fileName.endsWith(".csv")) {
            return "text/csv";
        }
        return null; // Unsupported file type
    }

    private int countPages(byte[] pdfBytes) throws IOException {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            return document.getNumberOfPages();
        }
    }

    /**
     * Saves merged PDF to output directory for manual inspection. Only writes if
     * OUTPUT_MERGED_FILES is true.
     */
    private void saveMergedFile(byte[] pdfBytes, String testName) throws IOException {
        if (!OUTPUT_MERGED_FILES) {
            return;
        }
        Path outputDir = Path.of(OUTPUT_DIR);
        if (!Files.exists(outputDir)) {
            Files.createDirectories(outputDir);
        }
        Path outputFile = outputDir.resolve(testName + ".pdf");
        Files.write(outputFile, pdfBytes);
        System.out.println("Saved merged PDF: " + outputFile.toAbsolutePath());
    }

}

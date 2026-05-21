package com.cosxai.legalcase.service;

import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests to verify Word document processing works correctly. Validates POI +
 * commons-compress compatibility.
 */
class WordDocumentExtractionTest {

    @Test
    @DisplayName("Should create and load DOCX document successfully")
    void shouldCreateAndLoadDocx() throws Exception {
        // Create a DOCX document in memory
        XWPFDocument doc = new XWPFDocument();
        XWPFParagraph para1 = doc.createParagraph();
        para1.createRun().setText("Hello World");

        XWPFParagraph para2 = doc.createParagraph();
        para2.createRun().setText("This is a test document");

        // Write to bytes
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.write(baos);
        doc.close();

        byte[] docxBytes = baos.toByteArray();
        System.out.println("Created DOCX: " + docxBytes.length + " bytes");

        // Verify it's a valid ZIP (DOCX is a ZIP archive)
        assertThat(docxBytes.length).isGreaterThan(0);
        assertThat(docxBytes[0]).isEqualTo((byte) 0x50); // 'P'
        assertThat(docxBytes[1]).isEqualTo((byte) 0x4B); // 'K'

        // Read the document back
        XWPFDocument loadedDoc = new XWPFDocument(new ByteArrayInputStream(docxBytes));

        // Verify content
        assertThat(loadedDoc.getBodyElements()).isNotEmpty();
        assertThat(loadedDoc.getBodyElements().size()).isEqualTo(2);

        String fullText = loadedDoc.getParagraphs()
            .stream()
            .map(XWPFParagraph::getText)
            .reduce("", (a, b) -> a + " " + b)
            .trim();

        System.out.println("Loaded DOCX with " + loadedDoc.getBodyElements().size() + " elements");
        System.out.println("Content: " + fullText);

        assertThat(fullText).contains("Hello World");
        assertThat(fullText).contains("test document");

        loadedDoc.close();
    }

    @Test
    @DisplayName("Should estimate page count from DOCX body elements")
    void shouldEstimatePageCountFromDocx() throws Exception {
        // Create a DOCX with multiple paragraphs
        XWPFDocument doc = new XWPFDocument();

        // Add 25 paragraphs (should estimate ~2-3 pages with /10 formula)
        for (int i = 0; i < 25; i++) {
            XWPFParagraph para = doc.createParagraph();
            para.createRun().setText("Paragraph " + (i + 1) + ": Lorem ipsum dolor sit amet.");
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.write(baos);
        doc.close();

        byte[] docxBytes = baos.toByteArray();

        // Load and count elements
        XWPFDocument loadedDoc = new XWPFDocument(new ByteArrayInputStream(docxBytes));
        int bodyElements = loadedDoc.getBodyElements().size();
        int estimatedPages = Math.max(1, bodyElements / 10);

        System.out.println("DOCX body elements: " + bodyElements);
        System.out.println("Estimated pages: " + estimatedPages);

        assertThat(bodyElements).isEqualTo(25);
        assertThat(estimatedPages).isGreaterThanOrEqualTo(2);

        loadedDoc.close();
    }

    @Test
    @DisplayName("Should detect DOCX format from bytes")
    void shouldDetectDocxFormat() throws Exception {
        XWPFDocument doc = new XWPFDocument();
        doc.createParagraph().createRun().setText("Test");

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.write(baos);
        doc.close();

        byte[] bytes = baos.toByteArray();

        // DOCX files are ZIP archives with PK signature
        boolean isZip = bytes.length >= 4 && bytes[0] == 0x50 // P
                && bytes[1] == 0x4B // K
                && bytes[2] == 0x03 && bytes[3] == 0x04;

        System.out.println("Is ZIP/DOCX format: " + isZip);
        assertThat(isZip).isTrue();
    }

    @Test
    @DisplayName("commons-compress 1.26.0 should be compatible with POI 5.3.0")
    void shouldBeCompatibleWithCommonsCompress() throws Exception {
        // This test verifies that POI 5.3.0 works with commons-compress 1.26.0
        // The specific issue was NoSuchMethodError on
        // ZipArchiveInputStream.getNextEntry()

        // Create document
        XWPFDocument doc = new XWPFDocument();
        for (int i = 0; i < 5; i++) {
            doc.createParagraph().createRun().setText("Line " + i);
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.write(baos);
        doc.close();

        // This line would fail with NoSuchMethodError if versions are incompatible
        XWPFDocument loaded = new XWPFDocument(new ByteArrayInputStream(baos.toByteArray()));

        assertThat(loaded.getBodyElements()).hasSize(5);
        System.out.println("POI 5.3.0 + commons-compress 1.26.0 compatibility: OK");

        loaded.close();
    }

}

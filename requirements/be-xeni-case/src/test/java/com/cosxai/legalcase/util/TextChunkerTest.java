package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for TextChunker utility class.
 */
class TextChunkerTest {

    @Test
    void testSplitText_EmptyText() {
        List<String> chunks = TextChunker.splitText("", 1000, 100);
        assertTrue(chunks.isEmpty(), "Empty text should produce no chunks");
    }

    @Test
    void testSplitText_NullText() {
        List<String> chunks = TextChunker.splitText(null, 1000, 100);
        assertTrue(chunks.isEmpty(), "Null text should produce no chunks");
    }

    @Test
    void testSplitText_BasicChunking() {
        String text = "A".repeat(15000); // 15k characters
        List<String> chunks = TextChunker.splitText(text, 5000, 200);

        // With overlap of 200, stride = 5000-200 = 4800
        // Chunks: [0-5000], [4800-9800], [9600-14600], [14400-15000]
        assertEquals(4, chunks.size(), "15k chars with 5k chunk size and 200 overlap should create 4 chunks");
        assertEquals(5000, chunks.get(0).length());
        assertEquals(5000, chunks.get(1).length());
        assertEquals(5000, chunks.get(2).length());
        assertEquals(600, chunks.get(3).length()); // Last chunk: 15000-14400
    }

    @Test
    void testSplitText_SentenceBoundary() {
        String text = "First sentence with many words to fill space. " + "Second sentence also with many words. "
                + "Third sentence continues the pattern. " + "Fourth sentence adds more content. "
                + "Fifth sentence completes the first chunk potentially.";

        List<String> chunks = TextChunker.splitText(text, 100, 20);

        // Verify chunks were created
        assertTrue(chunks.size() >= 2, "Should create multiple chunks");

        // Verify that chunks try to break at sentence boundaries
        // Most chunks should end with a period (except possibly the last one)
        for (int i = 0; i < chunks.size() - 1; i++) {
            String chunk = chunks.get(i);
            assertTrue(chunk.endsWith(".") || chunk.contains("."),
                    "Chunk " + i + " should contain at least one sentence");
        }
    }

    @Test
    void testSplitText_NoOverlap() {
        String text = "A".repeat(1000);
        List<String> chunks = TextChunker.splitText(text, 300, 0);

        assertEquals(4, chunks.size(), "1000 chars with 300 chunk size and no overlap = 4 chunks");
        assertEquals(300, chunks.get(0).length());
        assertEquals(300, chunks.get(1).length());
        assertEquals(300, chunks.get(2).length());
        assertEquals(100, chunks.get(3).length()); // Last chunk
    }

    @Test
    void testSplitText_LargeOverlap() {
        String text = "A".repeat(500);
        List<String> chunks = TextChunker.splitText(text, 200, 100);

        assertTrue(chunks.size() >= 2, "Should create multiple overlapping chunks");
        // With 100 char overlap, position advances by 100 each time
        // So we get chunks at: 0-200, 100-300, 200-400, 300-500
        assertTrue(chunks.size() <= 5, "Should not create too many chunks");
    }

    @Test
    void testSplitText_InvalidChunkSize() {
        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitText("test", 0, 0),
                "Chunk size of 0 should throw exception");

        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitText("test", -100, 0),
                "Negative chunk size should throw exception");
    }

    @Test
    void testSplitText_InvalidOverlap() {
        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitText("test", 100, -10),
                "Negative overlap should throw exception");

        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitText("test", 100, 100),
                "Overlap equal to chunk size should throw exception");

        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitText("test", 100, 150),
                "Overlap greater than chunk size should throw exception");
    }

    @Test
    void testSplitText_TextShorterThanChunkSize() {
        String text = "Short text";
        List<String> chunks = TextChunker.splitText(text, 1000, 100);

        assertEquals(1, chunks.size(), "Text shorter than chunk size should create single chunk");
        assertEquals("Short text", chunks.get(0));
    }

    @Test
    void testSplitBySentences_EmptyText() {
        List<String> chunks = TextChunker.splitBySentences("", 100, 20);
        assertTrue(chunks.isEmpty(), "Empty text should produce no chunks");
    }

    @Test
    void testSplitBySentences_NullText() {
        List<String> chunks = TextChunker.splitBySentences(null, 100, 20);
        assertTrue(chunks.isEmpty(), "Null text should produce no chunks");
    }

    @Test
    void testSplitBySentences_MultipleSentences() {
        String text = "First sentence. Second sentence. Third sentence. Fourth sentence. Fifth sentence.";
        List<String> chunks = TextChunker.splitBySentences(text, 30, 10);

        assertTrue(chunks.size() >= 2, "Should split into multiple chunks");

        // Verify no mid-sentence breaks (each chunk should end with proper punctuation or
        // be the last chunk)
        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i).trim();
            assertTrue(chunk.endsWith(".") || chunk.endsWith("!") || chunk.endsWith("?") || i == chunks.size() - 1,
                    "Chunk " + i + " should end with sentence punctuation: " + chunk);
        }
    }

    @Test
    void testSplitBySentences_LongSingleSentence() {
        // Single very long sentence that exceeds target + deviation
        String text = "This is a very long sentence that contains many words and will definitely exceed the target size plus maximum deviation parameter, forcing the algorithm to split it even though it's a single sentence.";

        List<String> chunks = TextChunker.splitBySentences(text, 50, 20);

        // Since it's a single sentence exceeding limits, it should be in its own chunk
        assertEquals(1, chunks.size(), "Single long sentence should create one chunk");
        assertEquals(text.trim(), chunks.get(0).trim());
    }

    @Test
    void testSplitBySentences_MixedPunctuation() {
        String text = "First sentence. Second question? Third exclamation! Fourth sentence.";
        List<String> chunks = TextChunker.splitBySentences(text, 30, 10);

        assertTrue(chunks.size() >= 2, "Should create multiple chunks");

        // Verify all chunks end with proper punctuation
        for (String chunk : chunks) {
            String trimmed = chunk.trim();
            assertTrue(trimmed.endsWith(".") || trimmed.endsWith("?") || trimmed.endsWith("!"),
                    "Chunk should end with sentence punctuation: " + trimmed);
        }
    }

    @Test
    void testSplitBySentences_InvalidTargetSize() {
        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitBySentences("test", 0, 10),
                "Zero target size should throw exception");

        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitBySentences("test", -100, 10),
                "Negative target size should throw exception");
    }

    @Test
    void testSplitBySentences_InvalidMaxDeviation() {
        assertThrows(IllegalArgumentException.class, () -> TextChunker.splitBySentences("test", 100, -10),
                "Negative max deviation should throw exception");
    }

    @Test
    void testSplitText_RealWorldScenario() {
        // Simulate extracted text from a PDF
        String text = "This is the first paragraph of a document. "
                + "It contains multiple sentences that describe important information. "
                + "The second paragraph begins here. " + "It also has several sentences with various content. "
                + "Finally, the third paragraph wraps up the document. "
                + "This ensures we have enough text to test chunking behavior properly.";

        List<String> chunks = TextChunker.splitText(text, 150, 30);

        // Verify basic properties
        assertTrue(chunks.size() >= 2, "Should create multiple chunks for this text");
        assertFalse(chunks.get(0).isEmpty(), "First chunk should not be empty");

        // Verify total content is preserved (accounting for trimming and overlap)
        int totalChunkLength = chunks.stream().mapToInt(String::length).sum();
        assertTrue(totalChunkLength >= text.length(), "Total chunk content should cover original text");
    }

}

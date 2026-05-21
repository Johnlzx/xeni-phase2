package com.cosxai.legalcase.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility class for splitting large text into manageable chunks. Supports overlap to
 * avoid cutting semantic context and smart boundary detection.
 *
 * Used by PreprocessingNode to split large electronic PDFs and Office documents before
 * OCR processing.
 */
public class TextChunker {

    /**
     * Split text into chunks with specified size and overlap. Attempts to break at
     * sentence boundaries when possible to preserve context.
     * @param text The text to split
     * @param chunkSize Maximum characters per chunk
     * @param overlap Number of characters to overlap between chunks
     * @return List of text chunks
     * @throws IllegalArgumentException if chunkSize <= 0 or overlap is invalid
     */
    public static List<String> splitText(String text, int chunkSize, int overlap) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }

        if (chunkSize <= 0) {
            throw new IllegalArgumentException("Chunk size must be positive");
        }

        if (overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("Overlap must be non-negative and less than chunk size");
        }

        List<String> chunks = new ArrayList<>();
        int textLength = text.length();
        int position = 0;

        while (position < textLength) {
            int end = Math.min(position + chunkSize, textLength);

            // Extract chunk
            String chunk = text.substring(position, end);

            // Try to break at sentence boundary if not at end
            if (end < textLength && end - position == chunkSize) {
                int lastPeriod = chunk.lastIndexOf('.');
                int lastNewline = chunk.lastIndexOf('\n');
                int lastBreak = Math.max(lastPeriod, lastNewline);

                // Only use the break point if it's in the second half of the chunk
                // This ensures we don't create very small chunks
                if (lastBreak > chunkSize / 2) {
                    // Found good break point in second half of chunk
                    end = position + lastBreak + 1;
                    chunk = text.substring(position, end);
                }
            }

            chunks.add(chunk.trim());

            // If we've processed the entire text, we're done
            if (end >= textLength) {
                break;
            }

            // Move position forward, accounting for overlap
            position = end - overlap;

            // Ensure position is valid and makes progress
            if (position < 0) {
                position = 0;
            }
        }

        return chunks;
    }

    /**
     * Split text with smart sentence boundary detection. Ensures chunks don't break
     * mid-sentence when possible. This method is more sophisticated than splitText() but
     * may produce chunks of varying sizes.
     * @param text The text to split
     * @param targetSize Target characters per chunk
     * @param maxDeviation Maximum allowed deviation from target size
     * @return List of text chunks
     * @throws IllegalArgumentException if targetSize <= 0 or maxDeviation < 0
     */
    public static List<String> splitBySentences(String text, int targetSize, int maxDeviation) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }

        if (targetSize <= 0) {
            throw new IllegalArgumentException("Target size must be positive");
        }

        if (maxDeviation < 0) {
            throw new IllegalArgumentException("Max deviation must be non-negative");
        }

        // Split by sentence boundaries (period, exclamation, question mark followed by
        // whitespace)
        String[] sentences = text.split("(?<=[.!?])\\s+");

        List<String> chunks = new ArrayList<>();
        StringBuilder currentChunk = new StringBuilder();

        for (String sentence : sentences) {
            // Check if adding this sentence would exceed target + deviation
            if (currentChunk.length() + sentence.length() > targetSize + maxDeviation) {
                // Current chunk is full, save it and start a new one
                if (currentChunk.length() > 0) {
                    chunks.add(currentChunk.toString().trim());
                    currentChunk = new StringBuilder();
                }
            }

            currentChunk.append(sentence).append(" ");

            // If a single sentence exceeds target + deviation, split it immediately
            if (currentChunk.length() > targetSize + maxDeviation) {
                chunks.add(currentChunk.toString().trim());
                currentChunk = new StringBuilder();
            }
        }

        // Add remaining chunk if not empty
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }

        return chunks;
    }

}

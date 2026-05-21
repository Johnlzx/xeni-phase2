package com.cosxai.legalcase.service.workflow.node.ocr;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.util.JsonParsingUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.*;

/**
 * Assesses OCR extraction quality based on confidence scores and document quality labels.
 */
@Slf4j
@Component
public class OcrQualityAssessor {

    private static final double MIN_CONFIDENCE_THRESHOLD = 0.85;

    private static final Set<String> LOW_QUALITY_LABELS = Set.of("FAIR", "FAIRE", "POOR");

    /**
     * c Quality assessment result.
     */
    public record QualityAssessment(boolean acceptable, String message) {
        public static QualityAssessment accept() {
            return new QualityAssessment(true, null);
        }

        public static QualityAssessment reject(String message) {
            return new QualityAssessment(false, message);
        }
    }

    /**
     * Assess OCR quality from response data.
     * @param context The document context (updated with confidence metadata)
     * @param response The OCR response containing quality metrics
     * @param metadataSetter Callback to set metadata on the context
     * @return Quality assessment result
     */
    public QualityAssessment assess(DocumentContext context, Map<String, Object> response,
            MetadataSetter metadataSetter) {
        Map<String, Object> ocr = JsonParsingUtils.castToMap(response.get("ocr_extraction"));
        if (ocr == null) {
            return QualityAssessment.accept();
        }

        String extractionConfidence = JsonParsingUtils.getStringValue(ocr, "extraction_confidence");
        String documentQuality = JsonParsingUtils.getStringValue(ocr, "document_quality");

        if (StringUtils.hasText(extractionConfidence)) {
            context.setExtractionConfidence(extractionConfidence);
        }

        // Build quality metadata
        Map<String, Object> qualityMetadata = new HashMap<>();
        if (StringUtils.hasText(extractionConfidence)) {
            qualityMetadata.put("extraction_confidence", extractionConfidence);
        }
        if (StringUtils.hasText(documentQuality)) {
            qualityMetadata.put("document_quality", documentQuality);
        }
        if (!qualityMetadata.isEmpty() && metadataSetter != null) {
            metadataSetter.setMetadata("ocr_quality_metrics", qualityMetadata);
        }

        // Evaluate quality
        Double confidenceScore = parseConfidenceScore(extractionConfidence);
        boolean lowConfidence = confidenceScore != null && confidenceScore < MIN_CONFIDENCE_THRESHOLD;
        boolean poorQuality = isLowQualityLabel(documentQuality);

        if (lowConfidence || poorQuality) {
            log.warn("Typed OCR quality check failed for case {} document {}: confidence={}, quality={}",
                    context.getCaseId(), context.getDocumentId(), extractionConfidence, documentQuality);
            return QualityAssessment
                .reject(buildQualityFailureMessage(extractionConfidence, documentQuality, lowConfidence, poorQuality));
        }

        return QualityAssessment.accept();
    }

    private Double parseConfidenceScore(String rawConfidence) {
        if (!StringUtils.hasText(rawConfidence)) {
            return null;
        }
        String trimmed = rawConfidence.trim();
        String numeric = trimmed.replaceAll("[^0-9.,]", "").replace(',', '.');
        if (numeric.isEmpty()) {
            return null;
        }
        try {
            double value = Double.parseDouble(numeric);
            boolean hasPercent = trimmed.contains("%");
            if (hasPercent || value > 1d) {
                value = value / 100d;
            }
            return value;
        }
        catch (NumberFormatException ex) {
            log.warn("Unable to parse extraction confidence '{}': {}", rawConfidence, ex.getMessage());
            return null;
        }
    }

    private boolean isLowQualityLabel(String quality) {
        if (!StringUtils.hasText(quality)) {
            return false;
        }
        String normalized = quality.trim().toUpperCase(Locale.ROOT);
        return LOW_QUALITY_LABELS.contains(normalized);
    }

    private String buildQualityFailureMessage(String confidence, String quality, boolean lowConfidence,
            boolean poorQuality) {
        List<String> reasons = new ArrayList<>();
        if (lowConfidence) {
            reasons.add("extraction confidence " + (StringUtils.hasText(confidence) ? confidence : "unknown"));
        }
        if (poorQuality) {
            reasons.add("document quality " + (StringUtils.hasText(quality) ? quality : "unknown"));
        }

        if (reasons.isEmpty()) {
            return "OCR quality insufficient";
        }

        return "OCR quality insufficient (" + String.join(", ", reasons) + ")";
    }

    /**
     * Functional interface for setting metadata on context.
     */
    @FunctionalInterface
    public interface MetadataSetter {

        void setMetadata(String key, Object value);

    }

}

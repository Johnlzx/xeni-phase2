package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Default grouping rule for document types without specific rules. Groups all pages of
 * the same DocumentType together.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE) // Apply last, as fallback
public class DefaultGroupingRule implements GroupingRule {

    @Override
    public Set<DocumentType> getApplicableTypes() {
        // Returns empty set - this rule is used as fallback, not matched by type
        return Set.of();
    }

    @Override
    public boolean appliesTo(DocumentType documentType) {
        // Always applicable as fallback
        return true;
    }

    @Override
    public String computeGroupingKey(DocumentPage page) {
        // Group by DocumentType - each document type gets its own group
        DocumentType docType = page.getDetectedDocumentType();
        if (docType != null) {
            return "DOCTYPE:" + docType.name();
        }
        return "DOCTYPE:UNCLASSIFIED";
    }

}

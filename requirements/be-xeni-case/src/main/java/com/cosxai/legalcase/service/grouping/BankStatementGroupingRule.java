package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Set;

/**
 * Grouping rule for bank statement documents. Key rule: Group only if same account holder
 * + account number + bank name. Order chronologically by detected date.
 */
@Component
public class BankStatementGroupingRule implements GroupingRule {

    private static final Set<DocumentType> APPLICABLE_TYPES = Set.of(DocumentType.BANK_STATEMENT);

    @Override
    public Set<DocumentType> getApplicableTypes() {
        return APPLICABLE_TYPES;
    }

    @Override
    public String computeGroupingKey(DocumentPage page) {
        // Use the financial identity key (account holder + number + bank)
        // Uses effective getters that prioritize JSON metadata over legacy columns
        String financialKey = page.getFinancialIdentityKey();
        if (financialKey != null) {
            return financialKey;
        }

        // Fallback: if no financial metadata, cannot group with fine granularity
        // Return null to use category-based grouping
        return null;
    }

    @Override
    public Comparator<DocumentPage> getOrderingComparator() {
        // Chronological order (oldest to newest), preserve source file page order
        return Comparator
            .comparing((DocumentPage p) -> p.getDetectedDate() != null ? p.getDetectedDate() : "9999-99-99")
            .thenComparing(p -> p.getSourceDocumentId() != null ? p.getSourceDocumentId() : "")
            .thenComparing(p -> p.getPageIndex() != null ? p.getPageIndex() : Integer.MAX_VALUE);
    }

}

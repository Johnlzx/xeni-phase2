package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Set;

/**
 * Grouping rule for payslip documents. Key rule: Group only if same employee + same
 * employer. Order chronologically by detected date.
 */
@Component
public class PayslipGroupingRule implements GroupingRule {

    private static final Set<DocumentType> APPLICABLE_TYPES = Set.of(DocumentType.PAYSLIP);

    @Override
    public Set<DocumentType> getApplicableTypes() {
        return APPLICABLE_TYPES;
    }

    @Override
    public String computeGroupingKey(DocumentPage page) {
        // Use the employment identity key (employee + employer)
        // Uses effective getters that prioritize JSON metadata over legacy columns
        String employmentKey = page.getEmploymentIdentityKey();
        if (employmentKey != null) {
            return employmentKey;
        }

        // Fallback: if no employment metadata, cannot group with fine granularity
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

package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Set;

/**
 * Grouping rule for passport documents. Key rule: Group by person identity first, then by
 * source file. This ensures different persons' passports (e.g., two dependants in one
 * PDF) are separated into different groups, while multi-page passport scans (bio page +
 * visa pages) for the same person stay together.
 */
@Component
public class PassportGroupingRule implements GroupingRule {

    private static final Set<DocumentType> APPLICABLE_TYPES = Set.of(DocumentType.PASSPORT,
            DocumentType.PREVIOUS_PASSPORT);

    @Override
    public Set<DocumentType> getApplicableTypes() {
        return APPLICABLE_TYPES;
    }

    @Override
    public String computeGroupingKey(DocumentPage page) {
        // Priority 1: Group by person identity (separates different persons' passports)
        PersonIdentity identity = page.getPersonIdentity();
        if (identity != null && identity.isValid()) {
            if (identity.hasDocumentNumber()) {
                return "PASSPORT_DOC:"
                        + GroupingRule.normalizeForGrouping(identity.getDocumentNumber()).replace(" ", "");
            }
            // Fallback to name + DOB
            String name = GroupingRule.normalizeForGrouping(identity.getPersonName());
            String dob = identity.getDateOfBirth() != null ? identity.getDateOfBirth() : "";
            return "PASSPORT_NAME:" + name + "|DOB:" + dob;
        }

        // Priority 2: No person identity - group by source file (same file = same
        // passport)
        String sourceDocId = page.getSourceDocumentId();
        if (sourceDocId != null && !sourceDocId.isBlank()) {
            return "PASSPORT_FILE:" + sourceDocId;
        }

        // Cannot determine grouping
        return null;
    }

    @Override
    public Comparator<DocumentPage> getOrderingComparator() {
        // Keep original page order within the source file
        return Comparator.comparingInt(p -> p.getPageIndex() != null ? p.getPageIndex() : Integer.MAX_VALUE);
    }

}

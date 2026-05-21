package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Set;

/**
 * Grouping rule for identity documents (except passport which has its own rule). Key
 * rule: Group by person identity (document number or name+DOB). Different persons'
 * identity documents are never grouped together.
 */
@Component
public class IdentityGroupingRule implements GroupingRule {

    private static final Set<DocumentType> APPLICABLE_TYPES = Set.of(DocumentType.NATIONAL_IDENTIFICATION_CARD,
            DocumentType.BIOMETRIC_RESIDENCE_PERMIT, DocumentType.EVISA_SHARE_CODE);

    @Override
    public Set<DocumentType> getApplicableTypes() {
        return APPLICABLE_TYPES;
    }

    @Override
    public String computeGroupingKey(DocumentPage page) {
        PersonIdentity identity = page.getPersonIdentity();
        if (identity == null || !identity.isValid()) {
            // Unknown identity - each page gets unique key to prevent grouping
            return "UNKNOWN_IDENTITY_" + page.getId();
        }

        if (identity.hasDocumentNumber()) {
            return "IDENTITY_DOC:" + GroupingRule.normalizeForGrouping(identity.getDocumentNumber()).replace(" ", "");
        }

        // Fallback to name + DOB
        String name = GroupingRule.normalizeForGrouping(identity.getPersonName());
        String dob = identity.getDateOfBirth() != null ? identity.getDateOfBirth() : "";
        return "IDENTITY_NAME:" + name + "|DOB:" + dob;
    }

    @Override
    public Comparator<DocumentPage> getOrderingComparator() {
        // Keep source file order, then by page index
        return Comparator.comparing((DocumentPage p) -> p.getSourceDocumentId() != null ? p.getSourceDocumentId() : "")
            .thenComparing(p -> p.getPageIndex() != null ? p.getPageIndex() : Integer.MAX_VALUE);
    }

}

package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.ChecklistStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Case checklist aggregate — one per legal case. Tracks overall completion and owns all
 * checklist sections.
 */
@Entity
@Table(name = "case_checklist")
@Data
@EqualsAndHashCode(callSuper = true, exclude = { "sections" })
@ToString(exclude = { "sections" })
@NoArgsConstructor
public class CaseChecklist extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "case_id", nullable = false, unique = true)
    private String caseId;

    @Column(name = "overall_completion", precision = 5, scale = 2)
    private BigDecimal overallCompletion = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ChecklistStatus status = ChecklistStatus.DRAFT;

    @OneToMany(mappedBy = "checklist", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sectionOrder ASC")
    private Set<ChecklistSection> sections = new LinkedHashSet<>();

    public CaseChecklist(String caseId) {
        this.caseId = caseId;
    }

    public void addSection(ChecklistSection section) {
        this.sections.add(section);
        section.setChecklist(this);
    }

}

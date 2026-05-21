package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.SectionStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.Type;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A section within a case checklist, corresponding to a group of molecules from the visa
 * schema. Tracks field completion and document references for this section.
 */
@Entity
@Table(name = "checklist_section",
        uniqueConstraints = @UniqueConstraint(name = "uq_checklist_section_key",
                columnNames = { "checklist_id", "section_key" }))
@Data
@EqualsAndHashCode(callSuper = true, exclude = { "checklist", "evidence" })
@ToString(exclude = { "checklist", "evidence" })
@NoArgsConstructor
public class ChecklistSection extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "checklist_id", nullable = false)
    @JsonIgnore
    private CaseChecklist checklist;

    @Column(name = "section_key", nullable = false, length = 64)
    private String sectionKey;

    @Column(name = "section_title", nullable = false)
    private String sectionTitle;

    @Column(name = "section_order", nullable = false)
    private int sectionOrder;

    @Type(JsonType.class)
    @Column(name = "molecules", columnDefinition = "jsonb")
    private List<String> molecules = new ArrayList<>();

    @Column(name = "total_fields")
    private int totalFields;

    @Column(name = "completed_fields")
    private int completedFields;

    @Column(name = "completion_percentage", precision = 5, scale = 2)
    private BigDecimal completionPercentage = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32)
    private SectionStatus status;

    @OneToMany(mappedBy = "section", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<SectionEvidence> evidence = new LinkedHashSet<>();

    public void addEvidence(SectionEvidence ev) {
        evidence.add(ev);
        ev.setSection(this);
    }

    public void removeEvidence(SectionEvidence ev) {
        evidence.remove(ev);
        ev.setSection(null);
    }

    public void removeEvidenceByDocumentId(String documentId) {
        evidence.removeIf(ev -> Objects.equals(ev.getDocumentId(), documentId));
    }

}

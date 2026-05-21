package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.DocumentAnalysisStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.Instant;

/**
 * Evidence document linked to a checklist section. Represents a document that supports
 * the requirements of a particular section in a case checklist. Replaces the former JSONB
 * DocumentRef record with a proper JPA entity for independent lifecycle management.
 */
@Entity
@Table(name = "section_evidence")
@Data
@EqualsAndHashCode(callSuper = true, exclude = { "section" })
@ToString(exclude = { "section" })
@NoArgsConstructor
public class SectionEvidence extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    @JsonIgnore
    private ChecklistSection section;

    @Column(name = "case_id")
    private String caseId;

    @Column(name = "document_id", nullable = false)
    private String documentId;

    @Column(name = "document_name")
    private String documentName;

    @Column(name = "document_type", length = 64)
    private String documentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "analysis_status", nullable = false, length = 32)
    private DocumentAnalysisStatus analysisStatus = DocumentAnalysisStatus.PENDING;

    @Column(name = "uploaded_at")
    private Instant uploadedAt;

    @Column(name = "analyzed_at")
    private Instant analyzedAt;

    public void markAnalyzed() {
        this.analysisStatus = DocumentAnalysisStatus.ANALYZED;
        this.analyzedAt = Instant.now();
    }

}

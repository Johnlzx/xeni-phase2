package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.AnswerType;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Type;

import java.util.ArrayList;
import java.util.List;

/**
 * Pre-assessment question definition. Workspace-independent reference data loaded from
 * questionnaire JSON files via Flyway migration.
 */
@Entity
@Table(name = "assessment_questions")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class AssessmentQuestion extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "question_id", nullable = false, unique = true, length = 16)
    private String questionId;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "category", nullable = false, length = 128)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "answer_type", nullable = false, length = 32)
    private AnswerType answerType;

    @Type(JsonType.class)
    @Column(name = "answer_options", columnDefinition = "jsonb")
    private List<String> answerOptions = new ArrayList<>();

    @Column(name = "visa_type", length = 64)
    private String visaType;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "is_required", nullable = false)
    private boolean isRequired = true;

    @Column(name = "rationale", columnDefinition = "TEXT")
    private String rationale;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

}

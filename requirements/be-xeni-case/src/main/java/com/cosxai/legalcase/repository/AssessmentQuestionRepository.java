package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.AssessmentQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Repository for AssessmentQuestion reference data.
 */
public interface AssessmentQuestionRepository extends JpaRepository<AssessmentQuestion, String> {

    List<AssessmentQuestion> findByVisaTypeAndIsActiveTrueOrderByDisplayOrder(String visaType);

    List<AssessmentQuestion> findByVisaTypeIsNullAndIsActiveTrueOrderByDisplayOrder();

    long countByVisaTypeAndIsActiveTrue(String visaType);

}

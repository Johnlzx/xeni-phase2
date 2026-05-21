package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.QuestionnaireSubmissionRequest;
import com.cosxai.legalcase.dto.QuestionnaireSubmissionResponse;

public interface QuestionnaireService {

    /**
     * Process questionnaire submission
     * @param request Questionnaire submission request
     * @return Questionnaire submission response
     */
    QuestionnaireSubmissionResponse processQuestionnaireSubmission(QuestionnaireSubmissionRequest request);

}
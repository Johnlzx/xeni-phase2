package com.cosxai.legalcase.service.workflow;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.ProcessingResult;

public interface DocumentWorkflow {

    ProcessingResult process(DocumentContext context);

}
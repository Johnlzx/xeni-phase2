package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.domain.DocumentContext;

public interface ProcessingNode {

    void process(DocumentContext context);

    boolean canHandle(DocumentContext context);

    int getOrder();

}
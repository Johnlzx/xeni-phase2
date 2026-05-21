package com.cosxai.legalcase.service.processing.node;

import com.cosxai.legalcase.domain.DocumentContext;

/**
 * Interface for document processing nodes
 */
public interface ProcessingNode {

    /**
     * Process the document context
     */
    void process(DocumentContext context);

    /**
     * Check if this node can handle the current context
     */
    boolean canHandle(DocumentContext context);

    /**
     * Get the processing order (lower numbers execute first)
     */
    int getOrder();

}
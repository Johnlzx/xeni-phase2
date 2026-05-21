package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.PromptCategory;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.PromptStatus;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.PromptStructure;

/**
 * Lightweight projection for PromptTemplate metadata without large TEXT fields. Use this
 * to avoid out-of-memory errors when querying templates with large prompts.
 *
 * Excludes: content, systemPrompt, userPrompt, metadata, modelConfig,
 * parameterDefinitions, outputSchema
 */
public interface PromptTemplateMetadataProjection {

    String getId();

    String getName();

    String getTitle();

    String getDescription();

    PromptCategory getCategory();

    PromptStatus getStatus();

    Integer getVersion();

    String getParentTemplateId();

    AIModel getDefaultModel();

    PromptStructure getPromptStructure();

    Boolean getIsActive();

}

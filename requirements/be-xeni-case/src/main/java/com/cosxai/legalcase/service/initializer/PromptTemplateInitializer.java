package com.cosxai.legalcase.service.initializer;

import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.ParameterDefinition;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.ParameterType;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.PromptCategory;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.PromptStructure;
import com.cosxai.legalcase.repository.PromptTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Initializes and keeps PromptTemplate content in sync with classpath resources.
 *
 * <p>
 * from {@code src/main/resources/prompts} on application startup and updating the
 * corresponding database entries when content changes.
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PromptTemplateInitializer implements ApplicationRunner {

    private final PromptTemplateRepository promptTemplateRepository;

    private static final Pattern PARAMETER_PATTERN = Pattern.compile("\\{\\{([a-zA-Z_][a-zA-Z0-9_]*)\\}\\}");

    private static final Pattern VERSION_LABEL_PATTERN = Pattern
        .compile("(?im)^(?:\\s*<!--\\s*)?version\\s*[:=]\\s*([0-9]+(?:\\.[0-9]+){0,2})(?:\\s*-->)?");

    // Pattern to extract YAML frontmatter (between --- markers)
    private static final Pattern YAML_FRONTMATTER_PATTERN = Pattern.compile("^---\\s*\\n(.*?)\\n---\\s*\\n",
            Pattern.DOTALL);

    // Pattern to extract individual YAML fields
    private static final Pattern YAML_FIELD_PATTERN = Pattern.compile("^([a-zA-Z_][a-zA-Z0-9_]*)\\s*:\\s*(.+?)\\s*$",
            Pattern.MULTILINE);

    // Pattern to separate SYSTEM PROMPT and USER PROMPT sections
    private static final Pattern SYSTEM_PROMPT_PATTERN = Pattern.compile(
            "(?:^|\\n)#\\s*SYSTEM\\s+PROMPT\\s*\\n(.*?)(?=\\n#\\s*USER\\s+PROMPT|$)",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final Pattern USER_PROMPT_PATTERN = Pattern.compile("(?:^|\\n)#\\s*USER\\s+PROMPT\\s*\\n(.*?)$",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final String METADATA_VERSION_KEY = "prompt_version";

    private static final String METADATA_RESOURCE_KEY = "prompt_resource";

    private static final List<PromptResource> PROMPT_RESOURCES = List.of(
            new PromptResource("Document Type Classifier", "prompts/document-type-classifier.md"),
            new PromptResource("Page-Level Document Classifier", "prompts/page-level-classifier.md"),
            new PromptResource("Page Ordering", "prompts/page-ordering.md"),
            new PromptResource("Schema Router", "prompts/schema-match-router.md"),
            new PromptResource("Email Draft Generator", "prompts/email-draft-generator.md"),
            new PromptResource("Field Correction Analysis", "prompts/field-correction-analysis.md"),
            new PromptResource("Legal Validation", "prompts/legal-validation.md"),
            new PromptResource("Profile Data Consolidation", "prompts/profile-data-consolidation.md"),
            new PromptResource("Typed OCR Extractor", "prompts/typed-ocr-extractor.md"),
            new PromptResource("Case Note Assessment Analyzer", "prompts/case-note-assessment-analyzer.md"));

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        log.info("=== PromptTemplate Initialization Starting ===");
        long startTime = System.currentTimeMillis();

        int updatedCount = 0;
        int skippedCount = 0;
        int createdCount = 0;
        int failedCount = 0;

        for (PromptResource promptResource : PROMPT_RESOURCES) {
            try {
                SyncStatus status = synchronizePrompt(promptResource);

                switch (status) {
                    case UPDATED -> updatedCount++;
                    case ALREADY_UP_TO_DATE -> skippedCount++;
                    case CREATED -> createdCount++;
                }
            }
            catch (Exception e) {
                failedCount++;
                log.error("Failed to synchronize prompt '{}' from resource '{}': {}", promptResource.templateName(),
                        promptResource.resourcePath(), e.getMessage(), e);
            }
        }

        long duration = System.currentTimeMillis() - startTime;
        log.info("=== PromptTemplate Initialization Completed in {}ms ===", duration);
        log.info(
                "Summary: {} prompt(s) created, {} prompt(s) updated, {} prompt(s) skipped (already up to date), {} failure(s)",
                createdCount, updatedCount, skippedCount, failedCount);
    }

    private SyncStatus synchronizePrompt(PromptResource promptResource) throws IOException {
        String fileContent = loadPromptContent(promptResource.resourcePath());
        String normalizedFileContent = normalizeContent(fileContent);
        PromptFileMetadata fileMetadata = parsePromptFile(normalizedFileContent);

        Optional<PromptTemplate> existingOpt = promptTemplateRepository.findByName(promptResource.templateName());
        if (existingOpt.isEmpty()) {
            return createNewTemplate(promptResource, fileMetadata, normalizedFileContent);
        }

        PromptTemplate template = existingOpt.get();

        // Check if content has changed
        boolean contentChanged = false;
        if (fileMetadata.promptStructure == PromptStructure.SPLIT) {
            // For SPLIT structure, compare both system and user prompts
            String existingSystem = normalizeContent(template.getSystemPrompt());
            String existingUser = normalizeContent(template.getUserPrompt());
            String fileSystem = normalizeContent(fileMetadata.systemPrompt);
            String fileUser = normalizeContent(fileMetadata.userPrompt);

            contentChanged = !fileSystem.equals(existingSystem) || !fileUser.equals(existingUser);
        }
        else {
            // For UNIFIED structure, compare full content
            String normalizedExistingContent = normalizeContent(template.getContent());
            contentChanged = !fileMetadata.fullContent.equals(normalizedExistingContent);
        }

        // Check if metadata has changed
        boolean metadataChanged = false;
        if (fileMetadata.model != null && !fileMetadata.model.equals(template.getDefaultModel())) {
            metadataChanged = true;
            log.debug("Model changed from {} to {}", template.getDefaultModel(), fileMetadata.model);
        }
        if (fileMetadata.category != null && !fileMetadata.category.equals(template.getCategory())) {
            metadataChanged = true;
            log.debug("Category changed from {} to {}", template.getCategory(), fileMetadata.category);
        }

        // Skip update if nothing changed
        if (!contentChanged && !metadataChanged) {
            log.debug("Prompt template '{}' is already up to date.", promptResource.templateName());
            return SyncStatus.ALREADY_UP_TO_DATE;
        }

        log.info("Updating prompt template '{}' with latest content from '{}'.", promptResource.templateName(),
                promptResource.resourcePath());

        // Update template based on structure type
        if (fileMetadata.promptStructure == PromptStructure.SPLIT) {
            template.setSystemPrompt(fileMetadata.systemPrompt);
            template.setUserPrompt(fileMetadata.userPrompt);
            template.setPromptStructure(PromptStructure.SPLIT);
            // Clear deprecated content field for SPLIT structure
            template.setContent(null);
            // Extract parameters from user prompt (system prompt typically doesn't have
            // parameters)
            synchronizeParameters(template, fileMetadata.userPrompt);
        }
        else {
            template.setContent(fileMetadata.fullContent);
            template.setPromptStructure(PromptStructure.UNIFIED);
            synchronizeParameters(template, fileMetadata.fullContent);
        }

        // Update model and category from frontmatter if available
        if (fileMetadata.model != null) {
            template.setDefaultModel(fileMetadata.model);
        }
        if (fileMetadata.category != null) {
            template.setCategory(fileMetadata.category);
        }

        template.setVersion(template.getVersion() != null ? template.getVersion() + 1 : 1);
        updateMetadataAfterSync(template, promptResource.resourcePath(), normalizedFileContent);

        promptTemplateRepository.save(template);
        return SyncStatus.UPDATED;
    }

    private SyncStatus createNewTemplate(PromptResource promptResource, PromptFileMetadata fileMetadata,
            String normalizedFileContent) {
        log.info("Creating new prompt template '{}' from resource '{}'.", promptResource.templateName(),
                promptResource.resourcePath());

        PromptTemplate template = PromptTemplate.builder()
            .name(promptResource.templateName())
            .title(promptResource.templateName())
            .description("Auto-created from " + promptResource.resourcePath())
            .version(1)
            .active(true)
            .build();

        if (fileMetadata.promptStructure == PromptStructure.SPLIT) {
            template.setSystemPrompt(fileMetadata.systemPrompt);
            template.setUserPrompt(fileMetadata.userPrompt);
            template.setPromptStructure(PromptStructure.SPLIT);
            synchronizeParameters(template, fileMetadata.userPrompt);
        }
        else {
            template.setContent(fileMetadata.fullContent);
            template.setPromptStructure(PromptStructure.UNIFIED);
            synchronizeParameters(template, fileMetadata.fullContent);
        }

        if (fileMetadata.model != null) {
            template.setDefaultModel(fileMetadata.model);
        }
        if (fileMetadata.category != null) {
            template.setCategory(fileMetadata.category);
        }

        updateMetadataAfterSync(template, promptResource.resourcePath(), normalizedFileContent);

        promptTemplateRepository.save(template);
        return SyncStatus.CREATED;
    }

    private void synchronizeParameters(PromptTemplate template, String content) {
        Map<String, ParameterDefinition> extractedParameters = extractParametersFromContent(content);

        Map<String, ParameterDefinition> existingDefinitions = template.getParameterDefinitions();
        Map<String, ParameterDefinition> mergedDefinitions = existingDefinitions != null
                ? new HashMap<>(existingDefinitions) : new HashMap<>();

        boolean definitionsChanged = false;
        for (Map.Entry<String, ParameterDefinition> entry : extractedParameters.entrySet()) {
            String key = entry.getKey();
            if (!mergedDefinitions.containsKey(key)) {
                mergedDefinitions.put(key, entry.getValue());
                definitionsChanged = true;
            }
        }

        if (definitionsChanged) {
            template.setParameterDefinitions(mergedDefinitions);
        }
    }

    private Map<String, ParameterDefinition> extractParametersFromContent(String content) {
        Map<String, ParameterDefinition> parameters = new HashMap<>();
        Matcher matcher = PARAMETER_PATTERN.matcher(content);

        while (matcher.find()) {
            String paramName = matcher.group(1);
            if (!parameters.containsKey(paramName)) {
                ParameterDefinition parameterDefinition = ParameterDefinition.builder()
                    .name(paramName)
                    .displayName(paramName)
                    .description("Auto-extracted parameter")
                    .type(ParameterType.STRING)
                    .required(true)
                    .build();
                parameters.put(paramName, parameterDefinition);
            }
        }

        return parameters;
    }

    private String loadPromptContent(String resourcePath) throws IOException {
        ClassPathResource resource = new ClassPathResource(resourcePath);
        if (!resource.exists()) {
            throw new IOException("Prompt resource not found: " + resourcePath);
        }

        try (InputStream inputStream = resource.getInputStream()) {
            byte[] bytes = inputStream.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private String normalizeContent(String content) {
        if (content == null) {
            return "";
        }
        return content.replace("\r\n", "\n");
    }

    private void updateMetadataAfterSync(PromptTemplate template, String resourcePath, String newContent) {
        Map<String, Object> metadata = ensureMetadata(template);

        String versionLabel = extractVersionLabel(newContent).orElseGet(() -> {
            Object existingLabel = metadata.get(METADATA_VERSION_KEY);
            return existingLabel != null ? existingLabel.toString() : "1.0.0";
        });

        metadata.put(METADATA_VERSION_KEY, versionLabel);
        metadata.put(METADATA_RESOURCE_KEY, resourcePath);
    }

    private Optional<String> extractVersionLabel(String content) {
        Matcher matcher = VERSION_LABEL_PATTERN.matcher(content);
        if (matcher.find()) {
            return Optional.ofNullable(matcher.group(1)).map(String::trim);
        }
        return Optional.empty();
    }

    private Map<String, Object> ensureMetadata(PromptTemplate template) {
        Map<String, Object> metadata = template.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
            template.setMetadata(metadata);
        }
        return metadata;
    }

    /**
     * Parse prompt file to extract frontmatter metadata and prompt sections
     */
    private PromptFileMetadata parsePromptFile(String fileContent) {
        Map<String, String> frontmatter = extractFrontmatter(fileContent);

        // Remove frontmatter from content
        String contentWithoutFrontmatter = YAML_FRONTMATTER_PATTERN.matcher(fileContent).replaceFirst("");

        // Determine structure type from frontmatter
        PromptStructure structure = PromptStructure.UNIFIED;
        String structureValue = frontmatter.get("structure");
        if ("SPLIT".equalsIgnoreCase(structureValue)) {
            structure = PromptStructure.SPLIT;
        }

        // Extract model from frontmatter
        AIModel model = null;
        String modelValue = frontmatter.get("model");
        if (modelValue != null) {
            try {
                model = AIModel.valueOf(modelValue.toUpperCase());
            }
            catch (IllegalArgumentException e) {
                log.warn("Invalid model value in frontmatter: {}. Using null.", modelValue);
            }
        }

        // Extract category from frontmatter
        PromptCategory category = null;
        String categoryValue = frontmatter.get("category");
        if (categoryValue != null) {
            try {
                category = PromptCategory.valueOf(categoryValue.toUpperCase());
            }
            catch (IllegalArgumentException e) {
                log.warn("Invalid category value in frontmatter: {}. Using null.", categoryValue);
            }
        }

        String systemPrompt = null;
        String userPrompt = null;

        if (structure == PromptStructure.SPLIT) {
            // Extract SYSTEM PROMPT section
            Matcher systemMatcher = SYSTEM_PROMPT_PATTERN.matcher(contentWithoutFrontmatter);
            if (systemMatcher.find()) {
                systemPrompt = systemMatcher.group(1).trim();
            }

            // Extract USER PROMPT section
            Matcher userMatcher = USER_PROMPT_PATTERN.matcher(contentWithoutFrontmatter);
            if (userMatcher.find()) {
                userPrompt = userMatcher.group(1).trim();
            }

            if (systemPrompt == null || userPrompt == null) {
                log.warn("SPLIT structure specified but missing sections. systemPrompt={}, userPrompt={}",
                        systemPrompt != null, userPrompt != null);
            }
        }

        return new PromptFileMetadata(structure, model, category, contentWithoutFrontmatter.trim(), systemPrompt,
                userPrompt);
    }

    /**
     * Extract YAML frontmatter from prompt file Returns a map of frontmatter key-value
     * pairs
     */
    private Map<String, String> extractFrontmatter(String content) {
        Map<String, String> frontmatter = new HashMap<>();

        Matcher frontmatterMatcher = YAML_FRONTMATTER_PATTERN.matcher(content);
        if (frontmatterMatcher.find()) {
            String yamlContent = frontmatterMatcher.group(1);
            Matcher fieldMatcher = YAML_FIELD_PATTERN.matcher(yamlContent);

            while (fieldMatcher.find()) {
                String key = fieldMatcher.group(1).trim();
                String value = fieldMatcher.group(2).trim();
                frontmatter.put(key, value);
            }
        }

        return frontmatter;
    }

    /**
     * Metadata extracted from prompt file
     */
    private record PromptFileMetadata(PromptStructure promptStructure, AIModel model, PromptCategory category,
            String fullContent, String systemPrompt, String userPrompt) {
    }

    private enum SyncStatus {

        CREATED, UPDATED, ALREADY_UP_TO_DATE

    }

    private record PromptResource(String templateName, String resourcePath) {
    }

}

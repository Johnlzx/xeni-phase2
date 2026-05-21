package com.cosxai.legalcase.schema;

import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.enums.VisaType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Loads section-to-document-type pre-mapping JSON files at startup. Provides lookup of
 * expected document types for a given visa type and section key.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SectionDocumentMappingRegistry {

    private final ObjectMapper objectMapper;

    private final ResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    private final Map<VisaType, Map<String, List<DocumentType>>> mappings = new EnumMap<>(VisaType.class);

    private static final Map<VisaType, String> VISA_TO_FILE = Map.of(VisaType.NATURALISATION,
            "naturalisation.pre-mapping.json", VisaType.PARTNER_OUTSIDE_UK_VISA, "partner-outside-uk.pre-mapping.json",
            VisaType.PARTNER_IN_UK_VISA, "partner-outside-uk.pre-mapping.json", VisaType.SKILLED_WORKER,
            "skilled-worker.pre-mapping.json", VisaType.VISITOR_VISA, "visitor.pre-mapping.json");

    @PostConstruct
    public void init() {
        log.info("Loading section-document pre-mappings...");
        int loaded = 0;

        for (var entry : VISA_TO_FILE.entrySet()) {
            try {
                var visaMapping = loadMappingFile(entry.getValue());
                mappings.put(entry.getKey(), visaMapping);
                loaded++;
                log.debug("Loaded pre-mapping for {} with {} sections", entry.getKey(), visaMapping.size());
            }
            catch (Exception e) {
                log.warn("Failed to load pre-mapping for {}: {}", entry.getKey(), e.getMessage());
            }
        }

        log.info("Section-document pre-mappings loaded: {} visa types", loaded);
    }

    /**
     * Get expected document types for a section within a visa type.
     * @param visaType the visa type
     * @param sectionKey the section key (kebab-case, e.g. "applicant-identity")
     * @return list of expected document types, or empty list if not found
     */
    public List<DocumentType> getDocumentTypes(VisaType visaType, String sectionKey) {
        var visaMapping = mappings.get(visaType);
        if (visaMapping == null) {
            return List.of();
        }
        return visaMapping.getOrDefault(sectionKey, List.of());
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<DocumentType>> loadMappingFile(String filename) throws IOException {
        var pattern = "classpath:schemas/documents-pre-mapping/" + filename;
        Resource[] resources = resourceResolver.getResources(pattern);
        if (resources.length == 0) {
            throw new IOException("Pre-mapping file not found: " + filename);
        }

        try (InputStream is = resources[0].getInputStream()) {
            Map<String, Object> raw = objectMapper.readValue(is, new TypeReference<>() {
            });

            var sections = (Map<String, Object>) raw.get("sections");
            if (sections == null) {
                return Map.of();
            }

            var result = new LinkedHashMap<String, List<DocumentType>>();

            for (var sectionEntry : sections.entrySet()) {
                var sectionData = (Map<String, Object>) sectionEntry.getValue();
                var sectionName = (String) sectionData.get("sectionName");
                var documents = (List<String>) sectionData.get("documents");

                // Prefer explicit sectionKey; fall back to kebab-case of sectionName
                var sectionKey = sectionData.containsKey("sectionKey") ? (String) sectionData.get("sectionKey")
                        : toKebabCase(sectionName);

                var docTypes = new ArrayList<DocumentType>();
                if (documents != null) {
                    for (var docStr : documents) {
                        try {
                            docTypes.add(DocumentType.valueOf(docStr));
                        }
                        catch (IllegalArgumentException e) {
                            log.warn("Unknown DocumentType in pre-mapping {}: {}", filename, docStr);
                        }
                    }
                }

                result.put(sectionKey, List.copyOf(docTypes));
            }

            return result;
        }
    }

    static String toKebabCase(String sectionName) {
        if (sectionName == null || sectionName.isBlank()) {
            return "";
        }
        return sectionName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

}

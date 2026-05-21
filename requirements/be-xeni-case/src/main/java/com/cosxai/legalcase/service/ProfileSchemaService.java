package com.cosxai.legalcase.service;

import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service for accessing profile schemas. Delegates to VisaProfileSchemaRegistry for
 * pre-loaded schemas.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileSchemaService {

    private final VisaProfileSchemaRegistry schemaRegistry;

    /**
     * Get schema for a visa type.
     * @param visaType The visa type
     * @return ComposedSchema
     * @throws IllegalArgumentException if schema not found
     */
    public ComposedSchema getSchema(VisaType visaType) {
        return schemaRegistry.getSchemaOrThrow(visaType);
    }

    /**
     * Get schema for a visa type, returning null if not found.
     * @param visaType The visa type
     * @return ComposedSchema or null
     */
    public ComposedSchema getSchemaOrNull(VisaType visaType) {
        return schemaRegistry.getSchema(visaType);
    }

    /**
     * Get complete JSON Schema for a visa type.
     * @param visaType The visa type
     * @return JSON Schema map
     */
    public Map<String, Object> getJsonSchema(VisaType visaType) {
        ComposedSchema schema = schemaRegistry.getSchemaOrThrow(visaType);
        return schema.getJsonSchema();
    }

    /**
     * Get all available visa types with schemas.
     * @return Set of visa types
     */
    public Set<VisaType> getAvailableVisaTypes() {
        return schemaRegistry.getAvailableVisaTypes();
    }

    /**
     * Check if a schema exists for a visa type.
     * @param visaType The visa type
     * @return true if schema exists
     */
    public boolean hasSchema(VisaType visaType) {
        return schemaRegistry.hasSchema(visaType);
    }

    /**
     * Get all schemas.
     * @return Collection of all schemas
     */
    public Collection<ComposedSchema> getAllSchemas() {
        return schemaRegistry.getAllSchemas();
    }

}

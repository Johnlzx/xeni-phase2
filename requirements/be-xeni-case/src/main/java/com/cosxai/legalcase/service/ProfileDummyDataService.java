package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.util.DataCleaningUtils;
import com.cosxai.legalcase.util.SchemaExpressionEvaluator;
import com.cosxai.legalcase.util.expression.EvaluationPhase;
import com.cosxai.legalcase.util.expression.ExistsExpressionHandler;
import com.cosxai.legalcase.util.expression.LenExpressionHandler;
import com.cosxai.legalcase.util.expression.MapVisitCountExpressionHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service for applying conditional dummy data logic to profiles. Centralizes the logic
 * for applying schema-based dummy data with field conditions.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileDummyDataService {

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final LegalCaseRepository legalCaseRepository;

    private final ObjectMapper objectMapper;

    /**
     * Create dummy data for profile by merging schema dummy data with real data
     *
     * SIMPLE LOGIC: 1. Start with schema dummy data (complete structure with dummy
     * values) 2. Merge real data on top (real values override dummy values) 3. Result:
     * Complete data structure with real values where available, dummy values for missing
     * fields
     *
     * Uses DataCleaningUtils.mergeWithNewDataPriority for the merge operation
     * @param caseId The case ID to get schema
     * @param realData The real consolidated data
     * @return Merged dummy data
     */
    public Map<String, Object> createDummyDataForProfile(String caseId, Map<String, Object> realData) {
        try {
            // Get schema for the case
            LegalCase legalCase = legalCaseRepository.findById(caseId)
                .orElseThrow(() -> new RuntimeException("Case not found: " + caseId));

            ComposedSchema schema = schemaRegistry.getSchema(legalCase.getVisaType());
            if (schema == null) {
                log.warn("No schema found for visa type: {}, using real data only", legalCase.getVisaType());
                return new LinkedHashMap<>(realData);
            }

            Map<String, Object> schemaDummyData = schema.getDummyData();
            if (schemaDummyData == null || schemaDummyData.isEmpty()) {
                log.warn("No dummy data in schema for case {}, using real data only", caseId);
                return new LinkedHashMap<>(realData);
            }

            // Merge: schema dummy (existing) + real data (new, takes priority)
            Map<String, Object> merged = DataCleaningUtils.mergeWithNewDataPriority(schemaDummyData, realData);

            // Apply DATA_MERGE phase expressions but EXCLUDE ExistsExpressionHandler
            // exists() would recalculate boolean fields and overwrite default:false with
            // true
            // based on actual data presence. We want to preserve schema default values
            // for booleans.
            // Other handlers (len, calculateDuration, substituteTemplate) still run
            // normally.
            JsonNode schemaNode = objectMapper.valueToTree(schema.getJsonSchema());
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(merged, schemaNode,
                    EvaluationPhase.DATA_MERGE, ExistsExpressionHandler.class, LenExpressionHandler.class,
                    MapVisitCountExpressionHandler.class);

            log.debug(
                    "Created dummy data for profile: {} fields from schema, merged with real data, x-computed applied",
                    DataCleaningUtils.countNonEmptyFields(result));

            return result;

        }
        catch (Exception e) {
            log.error("Failed to create dummy data for case {}: {}", caseId, e.getMessage(), e);
            // Fallback: return real data only
            return new LinkedHashMap<>(realData);
        }
    }

}

package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.annotation.RequireCaseRls;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.CaseCreationCommandService;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.impl.NestedProfileServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller for optimized case creation process
 */
@RestController
@RequestMapping("/cases")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Legal Case", description = "Legal case management API")
public class CaseController {

    private final CaseService caseService;

    private final NestedProfileServiceImpl nestedProfileService;

    private final ProfileService profileService;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final CaseCreationCommandService caseCreationCommandService;

    /**
     * Create a minimal pre-created case (A-state: PRE_CREATED)
     */
    @PostMapping("")
    @Operation(summary = "Create a minimal pre-created case",
            description = "Creates an empty case in PRE_CREATED state. RefNo and member assignments will be provided on activation.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Case created successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalCaseResponse.class)) }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<LegalCaseResponse> createEmptyCase(@io.swagger.v3.oas.annotations.parameters.RequestBody(
            description = "Optional minimal details", required = false,
            content = @Content(schema = @Schema(implementation = CreateEmptyCaseRequest.class))) @RequestBody(
                    required = false) CreateEmptyCaseRequest request) {

        String title = request != null ? request.getTitle() : null;
        String description = request != null ? request.getDescription() : null;
        VisaType visaType = request != null ? request.getVisaType() : null;

        // Minimal create: generate client/profile IDs internally; refNo and assignments
        // later
        var legalCase = caseService.createEmptyCase(title, description, null, null,
                java.util.UUID.randomUUID().toString(), null, null, null, null, visaType, null, null);

        return ResponseEntity.status(201).body(caseService.convertToResponse(legalCase));
    }

    @GetMapping("/ref-no/{refNo}/exists")
    @Operation(summary = "Check if a reference number exists in the current workspace",
            description = "Returns whether the given refNo is already taken in the current workspace. "
                    + "Optionally pass excludeCaseId to ignore a specific case (useful when updating).")
    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Existence check result",
            content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Map<String, Object>> checkRefNoExists(
            @Parameter(description = "Reference number to check", required = true,
                    example = "CLIENT-2025-001") @PathVariable("refNo") String refNo,
            @Parameter(description = "Case ID to exclude from the check (for update scenarios)",
                    required = false) @RequestParam(value = "excludeCaseId", required = false) String excludeCaseId) {
        boolean exists = caseService.isRefNoDuplicate(refNo, excludeCaseId);
        return ResponseEntity.ok(Map.of("refNo", refNo, "exists", exists));
    }

    @GetMapping("/{id}")
    @RequireCaseRls(caseIdParam = "id")
    @Operation(summary = "Get a legal case by ID",
            description = "Retrieves a legal case with complete details including profile data, profile checklist, and document status")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Case found successfully with complete profile data",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalCaseResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<LegalCaseResponse> getLegalCase(
            @Parameter(description = "Unique identifier of the legal case", required = true,
                    example = "case-123-uuid") @PathVariable("id") String id) {
        LegalCaseResponse response = caseService.getLegalCase(id);

        response.setCaseEmailAddress(caseService.getCaseEmailAddress(response));
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    @RequireCaseRls(caseIdParam = "id")
    @Operation(summary = "Update a legal case",
            description = "Updates an existing legal case with new information including title, description, client details, and visa type. Advisor assignment requires Admin role, assistant assignment requires Admin or assigned Advisor role.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Case updated successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalCaseResponse.class)) }),
            @ApiResponse(responseCode = "400", description = "Invalid input - validation errors",
                    content = {
                            @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class)) }),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<LegalCaseResponse> updateLegalCase(
            @Parameter(description = "Unique identifier of the legal case to update", required = true,
                    example = "case-123-uuid") @PathVariable("id") String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Updated case details including title, description, client information",
                    required = true, content = @Content(schema = @Schema(
                            implementation = UpdateLegalCaseRequest.class))) @Valid @RequestBody UpdateLegalCaseRequest request) {

        LegalCaseResponse response = caseService.updateLegalCase(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @RequireCaseRls(caseIdParam = "id")
    @Operation(summary = "Delete a legal case",
            description = "Permanently deletes a legal case and all associated documents and profile data (Admin only)")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Case deleted successfully - no content returned"),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Void> deleteLegalCase(
            @Parameter(description = "Unique identifier of the legal case to delete", required = true,
                    example = "case-123-uuid") @PathVariable("id") String id) {
        caseService.deleteLegalCase(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    @RequireCaseRls(caseIdParam = "id")
    @Operation(summary = "Activate a pre-created case",
            description = "Transitions case from PENDING_ACTIVATION to READY_TO_FILL after passport recognition. Only ADMIN/ADVISOR can activate. Allows setting refNo and member assignments during activation.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Case activated successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalCaseResponse.class)) }),
            @ApiResponse(responseCode = "409", description = "Invalid state transition or client details incomplete",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "404", description = "Case not found",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<LegalCaseResponse> activateCase(
            @Parameter(description = "Unique identifier of the legal case", required = true,
                    example = "case-123-uuid") @PathVariable("id") String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Activation details such as refNo and member assignments", required = true,
                    content = @Content(
                            schema = @Schema(implementation = ActivateCaseRequest.class))) @Valid @RequestBody(
                                    required = true) ActivateCaseRequest request) {
        LegalCaseResponse response = caseService.activateCase(id, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Switch visa type in real-time on activation page (PRE_CREATED/PENDING_ACTIVATION)
     */
    @PutMapping("/{id}/visa-type")
    @RequireCaseRls(caseIdParam = "id")
    @Operation(summary = "Switch visa type on activation page",
            description = "Real-time switch of visa type for a pre-created case prior to activation. Only ADMIN/ADVISOR allowed.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Visa type switched successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalCaseResponse.class)) }),
            @ApiResponse(responseCode = "409", description = "Case already activated; visa type cannot be changed"),
            @ApiResponse(responseCode = "403", description = "Forbidden - insufficient permissions"),
            @ApiResponse(responseCode = "404", description = "Case not found") })
    public ResponseEntity<LegalCaseResponse> switchVisaType(
            @Parameter(description = "Unique identifier of the legal case", required = true,
                    example = "case-123-uuid") @PathVariable("id") String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "New visa type", required = true,
                    content = @Content(schema = @Schema(
                            implementation = UpdateVisaTypeRequest.class))) @Valid @RequestBody UpdateVisaTypeRequest request) {
        LegalCaseResponse response = caseService.switchVisaType(id, request.getVisaType());
        return ResponseEntity.ok(response);
    }

    @GetMapping()
    @Operation(summary = "Search legal cases",
            description = "Searches for legal cases based on a search term with pagination and sorting support")
    @ApiResponses(
            value = {
                    @ApiResponse(responseCode = "200", description = "Search results retrieved successfully",
                            content = { @Content(mediaType = "application/json",
                                    schema = @Schema(implementation = Page.class)) }),
                    @ApiResponse(responseCode = "400", description = "Invalid pagination parameters",
                            content = { @Content(mediaType = "application/json") }),
                    @ApiResponse(responseCode = "500", description = "Internal server error",
                            content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Page<SimpleLegalCaseResponse>> searchLegalCases(
            @Parameter(description = "Search term to filter cases by title, description, or client name",
                    required = false,
                    example = "Ahmed Hassan") @RequestParam(value = "keyWord", required = false) String searchTerm,
            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size", example = "10") @RequestParam(defaultValue = "100") int size,
            @Parameter(description = "Sort direction (ASC/DESC)",
                    example = "DESC") @RequestParam(defaultValue = "DESC") String sortDirection,
            @Parameter(description = "Sort field (e.g., createdAt)",
                    example = "updatedAt") @RequestParam(defaultValue = "createdAt") String sortField) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDirection), sortField);
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<SimpleLegalCaseResponse> response = caseService.searchLegalCases(searchTerm, pageable);
        return ResponseEntity.ok(response);
    }

    /**
     * Apply dummy data to a specific profile field
     * @param caseId Case ID
     * @param request Request containing the field path
     * @return Success response with field update results
     */
    @PostMapping("/{caseId}/profile/field/apply-dummy-data")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Apply dummy data to a specific profile field (safe operation)",
            description = "**Safely apply dummy data to a specific field path - only fills empty fields.**\n\n"
                    + "**✅ SAFE OPERATION: Never overwrites existing data.**\n\n" + "**Key Features:**\n"
                    + "- **Safe Application**: Only applies dummy data to empty fields, skips fields with existing data\n"
                    + "- **Data Protection**: Never overwrites existing user data - completely safe to use\n"
                    + "- **Smart Detection**: Automatically detects empty vs populated fields\n"
                    + "- **Always Succeeds**: Returns 200 OK regardless of whether dummy data was applied or skipped\n"
                    + "- **Clear Feedback**: Response indicates whether dummy data was applied via `isDummyData` field\n"
                    + "- **UI Tagging**: Marks filled fields as containing dummy data for frontend display\n"
                    + "- **Nested Path Support**: Works with complex field paths including arrays\n\n"
                    + "**Supported Field Path Examples:**\n" + "- ✅ **Simple fields**: `personalDetails.firstName`\n"
                    + "- ✅ **Nested objects**: `personalDetails.passport.number`\n"
                    + "- ✅ **Array elements**: `personalDetails.addresses[0].city`\n"
                    + "- ✅ **Travel history arrays**: `travelHistory.ukVisits[0].country`\n"
                    + "- ✅ **Deep nesting**: `employmentHistory[0].company.name`\n\n" + "**Dummy Data Source:**\n"
                    + "- Uses schema-defined dummy data based on case's visa type\n"
                    + "- Ensures realistic and consistent test data\n" + "- Maintains data structure integrity\n\n"
                    + "**UI Integration:**\n" + "- Response includes `isDummyData: true` for frontend tagging\n"
                    + "- Frontend can display visual indicators (badges, colors, icons)\n"
                    + "- Helps users distinguish between real and dummy data\n\n" + "**Use Cases:**\n"
                    + "- Safely testing form functionality with realistic data\n"
                    + "- Demonstrating application behavior to clients without data loss\n"
                    + "- Filling missing fields during development\n" + "- Training and documentation purposes\n\n"
                    + "**Operation Behavior:**\n" + "- ✅ **Empty fields**: Dummy data applied and marked as dummy\n"
                    + "- ✅ **Populated fields**: Skipped silently, existing data preserved\n"
                    + "- ✅ **Always succeeds**: Never fails due to existing data\n\n" + "**Response Interpretation:**\n"
                    + "- **`isDummyData: true`**: Dummy data was successfully applied to the field\n"
                    + "- **`isDummyData: false`**: Field already had data, dummy data was skipped\n"
                    + "- **Check the message**: Provides clear feedback about the operation result\n\n"
                    + "**When Fields Are Considered Empty:**\n" + "- Field is null or doesn't exist\n"
                    + "- Field is empty string or contains only whitespace\n"
                    + "- Field is empty array `[]` or empty object `{}`")
    @ApiResponses(value = { @ApiResponse(responseCode = "200",
            description = "Operation completed successfully. Check 'isDummyData' field to determine if dummy data was applied or skipped",
            content = { @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ProfileFieldUpdateResponse.class)) }),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request - field path not supported or no dummy data available",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileFieldUpdateResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<ProfileFieldUpdateResponse> applyDummyDataToField(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Request containing the field path to apply dummy data to", required = true,
                    content = @Content(schema = @Schema(
                            implementation = ApplyDummyDataFieldRequest.class))) @Valid @RequestBody ApplyDummyDataFieldRequest request) {

        String fieldPath = request.getField();
        log.info("Applying dummy data to field {} for case: {}", fieldPath, caseId);

        try {
            Profile updatedProfile = nestedProfileService.applyDummyDataToField(caseId, fieldPath);

            // Check if the field now contains dummy data to determine the appropriate
            // message
            boolean isDummyField = updatedProfile.isDummyDataField(fieldPath);
            String message = isDummyField ? "Dummy data applied successfully to field"
                    : "Field already contains data - dummy data not applied";

            ProfileFieldUpdateResponse response = ProfileFieldUpdateResponse.builder()
                .success(true)
                .message(message)
                .caseId(caseId)
                .fieldPath(fieldPath)
                .operation("APPLY_DUMMY_DATA")
                .newValue(getFieldValue(updatedProfile.getProfileDummyData(), fieldPath))
                .completionPercentage(updatedProfile.getCompletionPercentage())
                .fieldsPopulated(updatedProfile.getFieldsPopulated())
                .isDummyData(isDummyField)
                .build();

            log.info("Apply dummy data operation completed for field {} in case: {}, completion: {}%", fieldPath,
                    caseId, updatedProfile.getCompletionPercentage());

            return ResponseEntity.ok(response);
        }
        catch (Exception e) {
            log.error("Failed to apply dummy data to field {} for case {}: {}", fieldPath, caseId, e.getMessage());

            ProfileFieldUpdateResponse response = ProfileFieldUpdateResponse.builder()
                .success(false)
                .message("Failed to apply dummy data: " + e.getMessage())
                .caseId(caseId)
                .fieldPath(fieldPath)
                .operation("APPLY_DUMMY_DATA")
                .isDummyData(false)
                .build();

            return ResponseEntity.badRequest().body(response);
        }
    }

    /**
     * Helper method to get field value from profile data
     */
    private Object getFieldValue(Map<String, Object> profileData, String fieldPath) {
        try {
            return com.cosxai.legalcase.util.FieldPathParser.getValue(profileData, fieldPath);
        }
        catch (Exception e) {
            return null;
        }
    }

    /**
     * Update a single profile field or perform array operations
     * @param caseId Case ID
     * @param fieldPath Field path using dot notation, supports both regular fields and
     * @return Success response with field update results
     */
    @PutMapping("/{caseId}/profile/fields/{fieldPath}")
    @Operation(summary = "Update profile field",
            description = "**Ultra-simplified field update endpoint with nested array indexing support.**\n\n"
                    + "**Design Philosophy: All operations are SET operations (full replacement)**\n\n"
                    + "**How it works:**\n" + "- **Simple/Object Fields**: Direct value replacement\n"
                    + "- **Array Fields**: Complete array replacement\n"
                    + "- **Nested Array Elements**: Update specific array elements using indexing\n"
                    + "- **No operation types needed**: Everything is a SET operation\n\n" + "**Field Path Support:**\n"
                    + "- ✅ **Simple paths**: `personalDetails.firstName`\n"
                    + "- ✅ **Nested objects**: `personalDetails.passport.number`\n"
                    + "- ✅ **Array replacement**: `personalDetails.addresses` (replaces entire array)\n"
                    + "- ✅ **Array element access**: `personalDetails.addresses[0].city`\n"
                    + "- ✅ **Deep nested arrays**: `countries[0].addresses[1].street`\n"
                    + "- ✅ **Mixed nesting**: `employmentHistory[2].company.addresses[0].country`\n\n"
                    + "**Why this approach:**\n" + "- ✅ **Ultra Simple**: Just send the new value\n"
                    + "- ✅ **No Complex Logic**: No operation types or parameters\n"
                    + "- ✅ **Predictable**: Always replaces the field completely\n"
                    + "- ✅ **Frontend Friendly**: Single value property, no complexity\n"
                    + "- ✅ **Flexible Indexing**: Support for any level of nesting\n\n" + "**Examples:**\n"
                    + "```json\n" + "// Set simple field\n" + "\"John Doe\"\n\n" + "// Replace entire addresses array\n"
                    + "[\n" + "    {\"street\": \"123 Main St\", \"city\": \"London\", \"type\": \"home\"},\n"
                    + "    {\"street\": \"456 Oak Ave\", \"city\": \"Manchester\", \"type\": \"work\"}\n" + "]\n\n"
                    + "// Update specific array element city (path: personalDetails.addresses[0].city)\n"
                    + "\"London\"\n\n" + "// Update nested array element (path: countries[0].addresses[1].street)\n"
                    + "\"123 New Street\"\n\n" + "// Set object field\n"
                    + "{\"firstName\": \"John\", \"lastName\": \"Doe\"}\n\n"
                    + "// Update nested object in array (path: employmentHistory[0].company)\n"
                    + "{\"name\": \"Tech Corp\", \"industry\": \"Technology\"}\n" + "```")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Field or array operation completed successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileFieldUpdateResponse.class)) }),
            @ApiResponse(responseCode = "400",
                    description = "Invalid operation parameters:\n" + "- Missing required `value` field\n"
                            + "- Invalid operation type for field\n" + "- Value validation failed\n"
                            + "- Field path not found",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileFieldUpdateResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<ProfileFieldUpdateResponse> updateProfileField(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId,
            @Parameter(
                    description = "Field path using dot notation with array indexing support. Examples:\n"
                            + "- **Simple field**: `personalDetails.firstName`\n"
                            + "- **Nested object**: `personalDetails.passport.number`\n"
                            + "- **Array replacement**: `personalDetails.addresses` (replaces entire array)\n"
                            + "- **Array element**: `personalDetails.addresses[0].city`\n"
                            + "- **Deep nested**: `countries[0].addresses[1].street`\n"
                            + "- **Complex nesting**: `employmentHistory[2].company.addresses[0].country`\n"
                            + "- **Mixed types**: `applicationDetails.documents[1].metadata.tags[0]`",
                    required = true, example = "personalDetails.addresses[0].city") @PathVariable String fieldPath,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "**Ultra-simplified field update request with nested array support**\n\n"
                            + "**How it works:**\n" + "- **Simple fields**: Provide the new value directly\n"
                            + "- **Object fields**: Provide the complete object\n"
                            + "- **Array fields**: Provide the complete array (full replacement)\n"
                            + "- **Array elements**: Provide the value for specific array element\n"
                            + "- **Nested structures**: Any combination of the above\n\n"
                            + "**No operation types needed** - everything is automatically handled as a SET operation.\n\n"
                            + "**Examples by field path:**\n" + "```json\n"
                            + "// Simple field (personalDetails.firstName)\n" + "\"John Doe\"\n\n"
                            + "// Nested object field (personalDetails.passport.number)\n" + "\"AB123456\"\n\n"
                            + "// Array replacement (personalDetails.addresses)\n"
                            + "[{\"street\": \"123 Main St\", \"city\": \"London\"}]\n\n"
                            + "// Array element update (personalDetails.addresses[0].city)\n" + "\"Manchester\"\n\n"
                            + "// Object field (personalDetails.passport)\n"
                            + "{\"number\": \"AB123456\", \"expiryDate\": \"2025-12-31\"}\n\n"
                            + "// Nested array element (countries[0].addresses[1].street)\n"
                            + "\"New Oxford Street\"\n\n"
                            + "// Complex nested object in array (employmentHistory[0].company)\n"
                            + "{\"name\": \"Tech Solutions Ltd\", \"industry\": \"IT\"}\n" + "```",
                    required = true) @RequestBody Object value) {

        log.info("Updating field {} for case: {}", fieldPath, caseId);

        try {
            // Validate the value
            if (value == null) {
                throw new IllegalArgumentException("Value is required for field update");
            }

            // Create a ProfileFieldUpdateRequest for compatibility with the service layer
            ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder().value(value).build();

            Profile updatedProfile = profileService.updateProfileFieldWithOperation(caseId, fieldPath, request);

            ProfileFieldUpdateResponse response = ProfileFieldUpdateResponse.builder()
                .success(true)
                .message("Field updated successfully")
                .caseId(caseId)
                .fieldPath(fieldPath)
                .operation("SET") // All operations are now SET
                .newValue(value)
                .completionPercentage(updatedProfile.getCompletionPercentage())
                .fieldsPopulated(updatedProfile.getFieldsPopulated())
                .isDummyData(updatedProfile.isDummyDataField(fieldPath)) // Check if field
                                                                         // contains
                                                                         // dummy data
                .build();

            log.info("Successfully updated field {} for case: {}, new completion: {}%", fieldPath, caseId,
                    updatedProfile.getCompletionPercentage());

            return ResponseEntity.ok(response);
        }
        catch (Exception e) {
            log.error("Failed to update field {} for case {}", fieldPath, caseId, e);

            ProfileFieldUpdateResponse response = ProfileFieldUpdateResponse.builder()
                .success(false)
                .message("Failed to update field: " + e.getMessage())
                .caseId(caseId)
                .fieldPath(fieldPath)
                .operation("SET") // All operations are now SET
                .build();

            return ResponseEntity.badRequest().body(response);
        }
    }

    /**
     * Manually update multiple fields in the profile at once
     * @param caseId Case ID
     * @param fieldUpdates Bulk update request with multiple field updates
     * @return Success response with update results
     */
    @PutMapping("/{caseId}/profile/fields")
    @Operation(summary = "Update multiple profile fields",
            description = "**Ultra-simplified batch update for multiple profile fields with nested array indexing support.**\n\n"
                    + "**Design Philosophy: Direct value mapping without wrapper objects**\n\n" + "**How it works:**\n"
                    + "- **Simple fields**: Provide the new value directly\n"
                    + "- **Object fields**: Provide the complete object\n"
                    + "- **Array fields**: Provide the complete array (full replacement)\n"
                    + "- **Array elements**: Update specific array elements using indexing\n"
                    + "- **Mixed operations**: Combine any field types in single request\n\n"
                    + "**Supported Field Path Formats:**\n" + "- ✅ **Simple paths**: `personalDetails.firstName`\n"
                    + "- ✅ **Nested objects**: `personalDetails.passport.number`\n"
                    + "- ✅ **Array replacement**: `personalDetails.addresses`\n"
                    + "- ✅ **Array element access**: `personalDetails.addresses[0].city`\n"
                    + "- ✅ **Deep nested arrays**: `countries[0].addresses[1].street`\n"
                    + "- ✅ **Complex nesting**: `employmentHistory[2].company.addresses[0].country`\n\n"
                    + "**Why this approach:**\n" + "- ✅ **Ultra Simple**: Direct field-to-value mapping\n"
                    + "- ✅ **No Wrapper Objects**: Eliminates unnecessary nesting\n"
                    + "- ✅ **Frontend Friendly**: Mirrors client-side state structure\n"
                    + "- ✅ **Predictable**: Always replaces field completely\n"
                    + "- ✅ **Flexible Indexing**: Support for granular array updates\n\n"
                    + "**Example Request (supports nested array indexing):**\n" + "```json\n" + "{\n"
                    + "  \"personalDetails.firstName\": \"John\",\n" + "  \"personalDetails.lastName\": \"Smith\",\n"
                    + "  \"personalDetails.addresses[0].city\": \"London\",\n"
                    + "  \"personalDetails.addresses[1].street\": \"456 New Oak Ave\",\n"
                    + "  \"countries[0].name\": \"United Kingdom\",\n"
                    + "  \"countries[0].addresses[0].city\": \"Manchester\",\n"
                    + "  \"employmentHistory[0].company.name\": \"Tech Solutions Ltd\",\n"
                    + "  \"personalDetails.phoneNumbers\": [\"+44-20-1234-5678\", \"+44-20-9876-5432\"],\n"
                    + "  \"applicationDetails.documents[1].metadata.tags[0]\": \"important\"\n" + "}\n" + "```")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "All fields updated successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileBulkUpdateResponse.class)) }),
            @ApiResponse(responseCode = "207",
                    description = "Partial success - some fields updated successfully, others failed",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileBulkUpdateResponse.class)) }),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request data, operation validation failed, or all field updates failed",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileBulkUpdateResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<ProfileBulkUpdateResponse> updateMultipleProfileFields(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "**Ultra-simplified bulk update request with nested array indexing support.**\n\n"
                            + "Direct field-to-value mapping with zero wrapper objects. Supports all field path formats:\n"
                            + "- Simple fields: `personalDetails.firstName`\n"
                            + "- Nested objects: `personalDetails.passport.number`\n"
                            + "- Array replacement: `personalDetails.addresses`\n"
                            + "- Array elements: `personalDetails.addresses[0].city`\n"
                            + "- Deep nesting: `countries[0].addresses[1].street`\n"
                            + "- Complex paths: `employmentHistory[2].company.addresses[0].country`\n\n"
                            + "Each key represents a field path, each value is the new field value.",
                    required = true) @Valid @RequestBody Map<String, Object> fieldUpdates) {

        log.info("Updating {} profile fields for case: {}", fieldUpdates.size(), caseId);

        ProfileBulkUpdateResponse.Builder responseBuilder = ProfileBulkUpdateResponse.builder()
            .caseId(caseId)
            .totalFields(fieldUpdates.size());

        Profile finalProfile = null;

        for (Map.Entry<String, Object> entry : fieldUpdates.entrySet()) {
            String fieldPath = entry.getKey();
            Object value = entry.getValue();

            try {
                // Validate the value
                if (value == null) {
                    throw new IllegalArgumentException("Value is required for field: " + fieldPath);
                }

                // Create a ProfileFieldUpdateRequest for compatibility with the service
                // layer
                ProfileFieldUpdateRequest fieldRequest = ProfileFieldUpdateRequest.builder().value(value).build();

                Profile updatedProfile = profileService.updateProfileFieldWithOperation(caseId, fieldPath,
                        fieldRequest);
                finalProfile = updatedProfile; // Keep track of the final state

                responseBuilder.addSuccessfulUpdate(fieldPath, value);
                log.debug("Successfully updated field {} for case {}", fieldPath, caseId);
            }
            catch (Exception e) {
                log.error("Failed to update field {} for case {}: {}", fieldPath, caseId, e.getMessage());
                responseBuilder.addFailedUpdate(fieldPath, e.getMessage());
            }
        }

        ProfileBulkUpdateResponse response = responseBuilder.build();

        // Add final profile status if we have it
        if (finalProfile != null) {
            response = response.toBuilder()
                .completionPercentage(finalProfile.getCompletionPercentage())
                .fieldsPopulated(finalProfile.getFieldsPopulated())
                .build();
        }

        log.info("Bulk update completed for case {}: {}/{} fields updated successfully", caseId,
                response.getSuccessfulUpdates(), response.getTotalFields());

        // Return appropriate status code based on results
        if (response.getSuccessfulUpdates() == response.getTotalFields()) {
            return ResponseEntity.ok(response);
        }
        else if (response.getSuccessfulUpdates() > 0) {
            return ResponseEntity.status(207).body(response); // Multi-status: partial
                                                              // success
        }
        else {
            return ResponseEntity.badRequest().body(response);
        }
    }

    /**
     * Get schema information for a profile field
     * @param caseId Case ID
     * @param fieldPath Field path using dot notation
     * @return Field schema information including array element templates
     */
    @GetMapping("/{caseId}/profile/fields/{fieldPath}/schema")
    @Operation(summary = "Get schema information for a profile field",
            description = "Get detailed schema information for a specific field including type, validation rules, and array element templates. Use this to understand field structure before performing operations.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Field schema retrieved successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProfileFieldSchemaResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Case or field not found",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<ProfileFieldSchemaResponse> getProfileFieldSchema(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId,
            @Parameter(description = "Field path using dot notation to specify the field", required = true,
                    example = "personalDetails.addresses") @PathVariable String fieldPath) {

        log.info("Getting schema information for field {} in case: {}", fieldPath, caseId);

        try {
            ProfileFieldSchemaResponse response = profileService.getFieldSchema(caseId, fieldPath);
            return ResponseEntity.ok(response);
        }
        catch (Exception e) {
            log.error("Failed to get schema for field {} in case {}", fieldPath, caseId, e);
            throw e;
        }
    }

    /**
     * Get dummy data status for all fields in the profile
     * @param caseId Case ID
     * @return Map of field paths to dummy data status
     */
    @GetMapping("/{caseId}/profile/dummy-data-status")
    @Operation(summary = "Get dummy data status for profile fields",
            description = "Returns information about which fields in the profile contain dummy data. "
                    + "This is useful for the frontend to properly tag and display dummy data indicators.")
    @ApiResponses(
            value = {
                    @ApiResponse(responseCode = "200", description = "Dummy data status retrieved successfully",
                            content = { @Content(mediaType = "application/json",
                                    schema = @Schema(implementation = Map.class)) }),
                    @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                            content = { @Content(mediaType = "application/json") }),
                    @ApiResponse(responseCode = "500", description = "Internal server error",
                            content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Map<String, Object>> getDummyDataStatus(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId) {

        log.info("Getting dummy data status for case: {}", caseId);

        try {
            Profile profile = profileService.getProfileByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Profile not found for case: " + caseId));

            Map<String, Object> response = new HashMap<>();
            response.put("caseId", caseId);
            response.put("profileId", profile.getId());
            response.put("dummyDataFields", profile.getDummyDataFields());
            response.put("totalDummyFields", profile.getDummyDataFields().size());
            response.put("completionPercentage", profile.getCompletionPercentage());

            return ResponseEntity.ok(response);
        }
        catch (Exception e) {
            log.error("Failed to get dummy data status for case {}", caseId, e);
            throw e;
        }
    }

    /**
     * Get the complete profile data for a case (including dummy data)
     * @param caseId Case ID
     * @return Complete profile data for UI display (merged with dummy data)
     */
    @GetMapping("/{caseId}/profile/data")
    @Operation(summary = "Get complete profile data for a case",
            description = "Retrieves the complete profile data for UI display, including merged dummy data. "
                    + "This returns profileDummyData which contains actual user data merged with selected dummy data for specific fields. "
                    + "Use this endpoint to display the full profile information in the UI.")
    @ApiResponses(
            value = {
                    @ApiResponse(responseCode = "200", description = "Profile data retrieved successfully",
                            content = { @Content(mediaType = "application/json",
                                    schema = @Schema(implementation = Map.class)) }),
                    @ApiResponse(responseCode = "404", description = "Case or profile not found",
                            content = { @Content(mediaType = "application/json") }),
                    @ApiResponse(responseCode = "500", description = "Internal server error",
                            content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Map<String, Object>> getProfileData(
            @Parameter(description = "Unique identifier of the case to get profile data for", required = true,
                    example = "case-123-uuid") @PathVariable String caseId) {

        log.info("Getting complete profile data (including dummy data) for case: {}", caseId);

        try {
            Profile profile = profileService.getProfileByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Profile not found for case: " + caseId));

            // Ensure profileDummyData is initialized
            profile.initializeProfileDummyData();

            Map<String, Object> response = new HashMap<>();
            response.put("caseId", caseId);
            response.put("profileId", profile.getId());
            response.put("profileData", profile.getProfileDummyData()); // Return merged
                                                                        // data for UI
            response.put("dummyDataFields", profile.getDummyDataFields());
            response.put("completionPercentage", profile.getCompletionPercentage());
            response.put("fieldsPopulated", profile.getFieldsPopulated());
            response.put("status", profile.getStatus());

            return ResponseEntity.ok(response);
        }
        catch (Exception e) {
            log.error("Failed to get profile data for case {}", caseId, e);
            throw e;
        }
    }

    /**
     * Get the complete profile schema for a case
     * @param caseId Case ID
     * @return Complete profile schema based on the case's visa type
     */
    @GetMapping("/{caseId}/profile/schema")
    @Operation(summary = "Get complete profile schema for a case",
            description = "Retrieves the complete profile schema for a case based on its visa type. This includes the full JSON Schema definition, field definitions, required fields, dummy data, and all metadata needed to understand the profile structure.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Profile schema retrieved successfully",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "404",
                    description = "Case not found or no active schema found for the case's visa type",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "400", description = "Case has no visa type specified",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Map<String, Object>> getProfileSchema(
            @Parameter(description = "Unique identifier of the case to get profile schema for", required = true,
                    example = "case-123-uuid") @PathVariable String caseId) {

        log.info("Getting profile schema for case: {}", caseId);

        try {
            // Get the case to determine visa type
            LegalCaseResponse caseResponse = caseService.getLegalCase(caseId);

            if (caseResponse.getVisaType() == null) {
                throw new IllegalStateException("Case has no visa type specified");
            }

            // Get the schema from registry
            ComposedSchema schema = schemaRegistry.getSchemaOrThrow(caseResponse.getVisaType());

            // Build response map
            Map<String, Object> response = new HashMap<>();
            response.put("visaType", schema.getVisaType());
            response.put("name", schema.getName());
            response.put("description", schema.getDescription());
            response.put("version", schema.getVersion());
            response.put("jsonSchema", schema.getJsonSchema());
            response.put("dummyData", schema.getDummyData());
            response.put("allFieldPaths", schema.getAllFieldPaths());
            response.put("requiredFieldPaths", schema.getRequiredFieldPaths());

            return ResponseEntity.ok(response);
        }
        catch (Exception e) {
            log.error("Failed to get profile schema for case {}", caseId, e);
            throw e;
        }
    }

    /**
     * Get available advisors for case assignment dropdown
     * @return List of eligible advisors (Admin and Advisor members)
     */
    @GetMapping("/available-advisors")
    @Operation(summary = "Get available advisors for case assignment",
            description = "Returns a list of workspace members who can be assigned as advisors to cases. "
                    + "This includes all Admin and Advisor members in the current workspace. "
                    + "Used to populate advisor dropdown lists in case creation and editing forms.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Available advisors retrieved successfully",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<List<CaseMemberSummary>> getAvailableAdvisors() {

        log.info("Getting available advisors for case assignment");

        try {
            List<CaseMemberSummary> availableAdvisors = caseService.getAvailableAdvisors();

            return ResponseEntity.ok(availableAdvisors);
        }
        catch (Exception e) {
            log.error("Failed to get available advisors", e);
            throw e;
        }
    }

    /**
     * Get document sync status for desktop app
     * @param id case ID
     * @return sync status with document version
     */
    @GetMapping("/{id}/sync-status")
    @RequireCaseRls(caseIdParam = "id")
    @Operation(summary = "Get document synchronization status",
            description = "Returns document version and last modified timestamp for desktop sync app to determine if sync is needed")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Sync status retrieved successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CaseSyncStatusResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Case not found",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<CaseSyncStatusResponse> getCaseSyncStatus(
            @Parameter(description = "Unique identifier of the legal case", required = true,
                    example = "case-123-uuid") @PathVariable("id") String id) {

        log.debug("Getting sync status for case: {}", id);

        try {
            CaseSyncStatusResponse syncStatus = caseService.getCaseSyncStatus(id);
            return ResponseEntity.ok(syncStatus);
        }
        catch (Exception e) {
            log.error("Failed to get sync status for case {}", id, e);
            throw e;
        }
    }

}

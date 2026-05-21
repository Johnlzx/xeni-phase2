package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.dto.CaseDocumentResponse;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.dto.MarkDocumentValidRequest;
import com.cosxai.legalcase.dto.UpdateDocumentTypeRequest;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.CaseDocumentService;
import com.cosxai.legalcase.service.CaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Controller for document upload operations
 */
@RestController
@RequestMapping("/cases/{caseId}/documents")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Case Documents", description = "API for managing documents related to legal cases")
public class CaseDocumentController {

    private final CaseService caseService;

    private final CaseDocumentService caseDocumentService;

    private final LegalCaseRepository legalCaseRepository;

    /**
     * Batch upload multiple files synchronously
     * @param caseId case ID
     * @param files files to be uploaded
     * @return list of document processing responses
     */
    @PostMapping(value = "", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Batch upload multiple files",
            description = "Upload multiple files synchronously for a case. Returns individual status for each file.")
    @ApiResponses(
            value = { @ApiResponse(responseCode = "200", description = "Files processed (check individual statuses)"),
                    @ApiResponse(responseCode = "400", description = "Invalid request or case not found"),
                    @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<List<DocumentProcessingResponse>> uploadMultipleFilesSync(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Files to be uploaded",
                    required = true) @RequestParam("files") MultipartFile[] files) {

        // Verify case exists
        if (!legalCaseRepository.existsById(caseId)) {
            DocumentProcessingResponse errorResponse = DocumentProcessingResponse.error("CASE_NOT_FOUND",
                    "Legal case not found", caseId, null);
            return ResponseEntity.badRequest().body(List.of(errorResponse));
        }

        List<DocumentProcessingResponse> responses = new ArrayList<>();

        for (MultipartFile file : files) {
            try {
                // Validate file
                if (file.isEmpty()) {
                    responses.add(DocumentProcessingResponse.error("EMPTY_FILE", "No file provided", null,
                            file.getOriginalFilename()));
                    continue;
                }

                // Check file size (50MB limit)
                if (file.getSize() > 50 * 1024 * 1024) {
                    responses.add(DocumentProcessingResponse.error("FILE_TOO_LARGE", "File size exceeds limit of 50MB",
                            String.valueOf(file.getSize()), file.getOriginalFilename()));
                    continue;
                }

                // Check file type
                if (!isAllowedFileType(file)) {
                    responses.add(DocumentProcessingResponse.error("UNSUPPORTED_FILE_TYPE",
                            "File type not supported for processing", file.getContentType(),
                            file.getOriginalFilename()));
                    continue;
                }

                // Synchronously upload file to storage and update status to UPLOADED
                CaseDocument document = caseDocumentService.uploadFileSync(caseId, file);

                log.info("File upload completed: documentId={}, filename={}, status={}", document.getId(),
                        file.getOriginalFilename(), document.getStatus());

                // Return successful upload response
                responses.add(DocumentProcessingResponse.builder()
                    .documentId(document.getId())
                    .caseId(caseId)
                    .filename(file.getOriginalFilename())
                    .fileSize(file.getSize())
                    .fileType(file.getContentType())
                    .message("File uploaded successfully")
                    .success(true)
                    .build());

            }
            catch (Exception e) {
                log.error("File upload failed: {}", file.getOriginalFilename(), e);
                responses.add(DocumentProcessingResponse.error("UPLOAD_FAILED", "File upload failed", e.getMessage(),
                        file.getOriginalFilename()));
            }
        }

        log.debug("Batch upload completed for case: {}, total: {}, successful: {}", caseId, files.length,
                responses.stream().filter(DocumentProcessingResponse::isSuccess).count());

        return ResponseEntity.ok(responses);
    }

    /**
     * Get all documents for a case
     * @param caseId case ID
     * @return list of document status responses
     */
    @GetMapping
    @Operation(summary = "Get committed case documents",
            description = "Retrieve all documents for a case (upload handled by storage service)")
    @ApiResponses(
            value = {
                    @ApiResponse(responseCode = "200", description = "Documents retrieved successfully",
                            content = @Content(array = @ArraySchema(
                                    schema = @Schema(implementation = CaseDocumentResponse.class)))),
                    @ApiResponse(responseCode = "404", description = "Case not found"),
                    @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<List<CaseDocumentResponse>> getActiveDocuments(@Parameter(
            description = "ID of the case to get documents for", required = true) @PathVariable String caseId) {

        List<CaseDocument> documents = caseDocumentService.getDocumentsByCaseId(caseId);

        // All documents are already submitted or beyond (upload handled by storage
        // service)
        List<CaseDocumentResponse> responses = documents.stream()
            .map(CaseDocumentResponse::from)
            .collect(Collectors.toList());

        return ResponseEntity.ok(responses);
    }

    /**
     * Delete a document
     * @param caseId Case ID
     * @param documentId Document ID to delete
     * @param deleteFromStorage Whether to also delete from storage
     * @return Success response
     */
    @DeleteMapping("/{documentId}")
    @Operation(summary = "Delete a document",
            description = "Delete a document from the case. Optionally delete from storage as well.")
    @ApiResponses(
            value = {
                    @ApiResponse(responseCode = "200", description = "Document deleted successfully",
                            content = { @Content(mediaType = "application/json",
                                    schema = @Schema(implementation = Map.class)) }),
                    @ApiResponse(responseCode = "404", description = "Document not found with the specified ID",
                            content = { @Content(mediaType = "application/json") }),
                    @ApiResponse(responseCode = "500", description = "Internal server error",
                            content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<Map<String, String>> deleteDocument(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId,
            @Parameter(description = "Unique identifier of the document to delete", required = true,
                    example = "doc-123-uuid") @PathVariable String documentId,
            @Parameter(description = "Whether to delete from storage as well", required = false,
                    example = "true") @RequestParam(value = "deleteFromStorage",
                            defaultValue = "false") boolean deleteFromStorage) {

        log.debug("Deleting document: {} from case: {}, deleteFromStorage: {}", documentId, caseId, deleteFromStorage);

        try {
            caseDocumentService.deleteDocument(documentId, deleteFromStorage);

            Map<String, String> response = new HashMap<>();
            response.put("message", "Document deleted successfully");
            response.put("documentId", documentId);
            response.put("caseId", caseId);
            response.put("deletedFromStorage", String.valueOf(deleteFromStorage));

            log.info("Document {} deleted successfully from case {}", documentId, caseId);
            return ResponseEntity.ok(response);

        }
        catch (Exception e) {
            log.error("Error deleting document {} from case {}", documentId, caseId, e);
            Map<String, String> errorResponse = new HashMap<>();
            errorResponse.put("error", "Failed to delete document: " + e.getMessage());
            errorResponse.put("documentId", documentId);
            errorResponse.put("caseId", caseId);
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }

    /**
     * Update document type
     * @param caseId Case ID
     * @param documentId Document ID to update
     * @param request Update document type request
     * @return Updated document response
     */
    @PutMapping("/{documentId}/type")
    @Operation(summary = "Update document type",
            description = "Update the document type classification for a document. This is useful for manual corrections after automatic classification.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Document type updated successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CaseDocumentResponse.class)) }),
            @ApiResponse(responseCode = "400", description = "Invalid request data",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "404", description = "Document not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<CaseDocumentResponse> updateDocumentType(
            @Parameter(description = "Unique identifier of the case", required = true,
                    example = "case-123-uuid") @PathVariable String caseId,
            @Parameter(description = "Unique identifier of the document to update", required = true,
                    example = "doc-123-uuid") @PathVariable String documentId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Document type update request with new type and reason", required = true,
                    content = @Content(schema = @Schema(
                            implementation = UpdateDocumentTypeRequest.class))) @Valid @RequestBody UpdateDocumentTypeRequest request) {

        log.debug("Updating document type for document: {} in case: {} to type: {}", documentId, caseId,
                request.getDocumentType());

        try {
            // Update document type
            CaseDocument updatedDocument = caseDocumentService.updateDocumentType(documentId, request.getDocumentType(),
                    request.getUpdatedBy() != null ? request.getUpdatedBy() : "system");

            // Build response
            CaseDocumentResponse response = CaseDocumentResponse.from(updatedDocument);

            log.info("Document type updated successfully for document: {} to type: {}", documentId,
                    request.getDocumentType());
            return ResponseEntity.ok(response);

        }
        catch (Exception e) {
            log.error("Error updating document type for document {} in case {}", documentId, caseId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Check if file type is allowed for processing
     */
    private boolean isAllowedFileType(MultipartFile file) {
        String contentType = file.getContentType();
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";

        if (filename.endsWith(".eml") || (contentType != null && contentType.equalsIgnoreCase("message/rfc822"))) {
            return true;
        }

        if (contentType == null) {
            return false;
        }

        return contentType.equals("application/pdf") || contentType.equals("image/jpeg")
                || contentType.equals("image/jpg") || contentType.equals("image/png") || contentType.equals("image/gif")
                || contentType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                || contentType.equals("application/msword")
                || contentType.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                || contentType.equals("application/vnd.ms-excel") || contentType.equals("text/csv");
    }

}

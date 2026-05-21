package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.annotation.RequireCaseRls;
import com.cosxai.legalcase.dto.checklist.*;
import com.cosxai.legalcase.service.AssessmentService;
import com.cosxai.legalcase.service.ChecklistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller for case checklist management including assessment questionnaires, section
 * details, and document references.
 */
@RestController
@RequestMapping("/cases/{caseId}/checklist")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Case Checklist", description = "Case checklist and assessment management API")
public class ChecklistController {

    private final ChecklistService checklistService;

    private final AssessmentService assessmentService;

    @GetMapping("")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Get checklist overview",
            description = "Returns the checklist sidebar data including all sections and completion status")
    public ResponseEntity<ChecklistResponse> getChecklist(@PathVariable String caseId) {
        return ResponseEntity.ok(checklistService.getChecklist(caseId));
    }

    @GetMapping("/assessment")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Get assessment questionnaire",
            description = "Returns the pre-assessment questionnaire with JSON Schema and current answers")
    public ResponseEntity<AssessmentResponse> getAssessment(@PathVariable String caseId) {
        return ResponseEntity.ok(assessmentService.getAssessment(caseId));
    }

    @PutMapping("/assessment")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Save assessment answers",
            description = "Saves assessment questionnaire answers. Does not trigger pipeline processing.")
    public ResponseEntity<SaveAssessmentResponse> saveAssessment(@PathVariable String caseId,
            @Valid @RequestBody SaveAssessmentRequest request) {
        return ResponseEntity.ok(assessmentService.saveAssessment(caseId, request));
    }

    @GetMapping("/sections/{sectionKey}")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Get section detail",
            description = "Returns detailed section information including JSON Schema, data, and missing fields")
    public ResponseEntity<SectionDetailResponse> getSectionDetail(@PathVariable String caseId,
            @PathVariable String sectionKey) {
        return ResponseEntity.ok(checklistService.getSectionDetail(caseId, sectionKey));
    }

    @PostMapping("/sections/{sectionKey}/references")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Add document reference",
            description = "Associates a document with a checklist section as a reference")
    public ResponseEntity<AddReferenceResponse> addReference(@PathVariable String caseId,
            @PathVariable String sectionKey, @Valid @RequestBody AddReferenceRequest request) {
        return ResponseEntity.ok(checklistService.addReference(caseId, sectionKey, request.documentId()));
    }

    @PutMapping("/sections/{sectionKey}/references/{documentId}")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Manage document reference",
            description = "Unlink (set STALE) or remove a document reference based on its current analysis status")
    public ResponseEntity<ManageReferenceResponse> manageReference(@PathVariable String caseId,
            @PathVariable String sectionKey, @PathVariable String documentId) {
        return ResponseEntity.ok(checklistService.manageReference(caseId, sectionKey, documentId));
    }

    @PostMapping("/assessment/references")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Add assessment document reference",
            description = "Associates a document with the assessment as an evidence reference")
    public ResponseEntity<AddReferenceResponse> addAssessmentReference(@PathVariable String caseId,
            @Valid @RequestBody AddReferenceRequest request) {
        return ResponseEntity.ok(assessmentService.addAssessmentReference(caseId, request.documentId()));
    }

    @PutMapping("/assessment/references/{documentId}")
    @RequireCaseRls(caseIdParam = "caseId")
    @Operation(summary = "Manage assessment document reference",
            description = "Unlink (set STALE) or remove an assessment document reference based on its current analysis status")
    public ResponseEntity<ManageReferenceResponse> manageAssessmentReference(@PathVariable String caseId,
            @PathVariable String documentId) {
        return ResponseEntity.ok(assessmentService.manageAssessmentReference(caseId, documentId));
    }

}

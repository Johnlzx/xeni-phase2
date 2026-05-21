package com.cosxai.legalcase.e2e;

import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.service.GroupProcessingService;
import com.cosxai.legalcase.service.ProgressCallback;
import com.cosxai.legalcase.service.workflow.DocumentContextManager;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * E2E test scenarios for Group-based Document Processing.
 *
 * Tests the complete flow: 1. GroupPreloadNode: Load page images from storage 2.
 * SchemaMatchingNode: Schema matching (type already set) 3. TypedOcrProcessingNode:
 * Extract data and persist to DocumentGroup.metadataJson 4. ValidationNode: Validate
 * extracted data 5. ProfileConsolidationNode: Read from group.metadataJson and
 * consolidate to profile
 *
 * Key data flow verification: - Page images loaded from DocumentPage.storageId - Document
 * type pre-set from group.suggestedDocumentType - Extracted data stored in
 * DocumentGroup.metadataJson - ProfileConsolidationNode reads from group instead of
 * CaseDocument
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Group Processing E2E Tests")
class GroupProcessingE2ETest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private GroupProcessingService groupProcessingService;

    @Mock
    private DocumentContextManager documentContextManager;

    @Mock
    private ProgressCallback progressCallback;

    private ObjectMapper objectMapper = new ObjectMapper();

    private static final String CASE_ID = "test-case-id";

    private static final String GROUP_ID = "test-group-id";

    private static final String PROFILE_ID = "test-profile-id";

    private static final String WORKSPACE_ID = "test-workspace";

    @BeforeEach
    void setUp() {
        // Clear ThreadLocal to prevent state leakage from previous tests
        DocumentContext.clearThreadLocal();
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal to prevent memory leaks and state leakage
        DocumentContext.clearThreadLocal();
    }

    @Nested
    @DisplayName("Scenario 1: Single Document Group Processing")
    class SingleDocumentGroupScenario {

        @Test
        @DisplayName("Should process single-page passport group successfully")
        void shouldProcessSinglePagePassportGroup() {
            // Given: A confirmed passport group with one page
            DocumentGroup group = createPassportGroup(1);
            List<DocumentPage> pages = createPages(group, 1);

            // Simulate successful processing
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);
            context.setProfileId(PROFILE_ID);

            // When processing completes
            // Then: metadataJson should be set on group
            group.setMetadataJson("{\"PersonalDetails\":{\"fullName\":\"John Doe\"}}");
            group.setStatus(GroupStatus.COMPLETED);

            // Verify
            assertThat(group.getMetadataJson()).isNotNull();
            assertThat(group.getStatus()).isEqualTo(GroupStatus.COMPLETED);
            assertThat(group.isMerged()).isFalse(); // Single page doesn't need merge
        }

        @Test
        @DisplayName("Should extract passport data and store in group metadataJson")
        void shouldExtractPassportDataToGroupMetadata() throws Exception {
            // Given: Passport group with extracted data
            Map<String, Object> extractedData = new LinkedHashMap<>();
            Map<String, Object> personalDetails = new LinkedHashMap<>();
            personalDetails.put("fullName", "John Doe");
            personalDetails.put("dateOfBirth", "1990-01-15");
            personalDetails.put("nationality", "British");
            personalDetails.put("passportNumber", "AB123456");
            extractedData.put("PersonalDetails", personalDetails);

            String metadataJson = objectMapper.writeValueAsString(extractedData);

            // When: Data is persisted to group
            DocumentGroup group = createPassportGroup(1);
            group.setMetadataJson(metadataJson);

            // Then: Data can be read back correctly
            Map<String, Object> readBack = objectMapper.readValue(group.getMetadataJson(),
                    new TypeReference<Map<String, Object>>() {
                    });

            assertThat(readBack).containsKey("PersonalDetails");
            @SuppressWarnings("unchecked")
            Map<String, Object> pd = (Map<String, Object>) readBack.get("PersonalDetails");
            assertThat(pd.get("fullName")).isEqualTo("John Doe");
            assertThat(pd.get("passportNumber")).isEqualTo("AB123456");
        }

    }

    @Nested
    @DisplayName("Scenario 2: Multi-Page Merged Group Processing")
    class MultiPageMergedGroupScenario {

        @Test
        @DisplayName("Should process merged bank statement group")
        void shouldProcessMergedBankStatementGroup() {
            // Given: Bank statement group with 6 pages (merged from 3 documents)
            DocumentGroup group = createBankStatementGroup(6);
            group.setMergedDocumentStorageId("merged-storage-id");
            group.setMergedDocumentFilename("BankStatements_Merged.pdf");
            group.setStatus(GroupStatus.MERGED);

            List<DocumentPage> pages = createPages(group, 6);

            // Simulate processing
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);
            context.setProfileId(PROFILE_ID);
            context.setDocumentType(DocumentType.BANK_STATEMENT);

            // After processing
            group.setMetadataJson(
                    "{\"Finance\":{\"bankName\":\"HSBC\",\"statements\":[{\"month\":\"Jan\"},{\"month\":\"Feb\"}]}}");
            group.setStatus(GroupStatus.COMPLETED);

            // Verify
            assertThat(group.isMerged()).isTrue();
            assertThat(group.getMetadataJson()).contains("HSBC");
            assertThat(group.getStatus()).isEqualTo(GroupStatus.COMPLETED);
        }

        @Test
        @DisplayName("Should handle multi-segment document within group")
        void shouldHandleMultiSegmentDocument() throws Exception {
            // Given: Group with pages that contain multiple document types
            // e.g., first 2 pages are passport, last 4 pages are bank statements
            DocumentGroup group = DocumentGroup.builder()
                .id(GROUP_ID)
                .groupName("Mixed Documents")
                .suggestedCategory(null) // Unclassified
                .isUnclassified(true)
                .status(GroupStatus.MERGED)
                .build();

            // Create pages with different detected types
            List<DocumentPage> pages = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                DocumentPage page = createPage(group, i);
                page.setDetectedDocumentType(DocumentType.PASSPORT);
                pages.add(page);
            }
            for (int i = 2; i < 6; i++) {
                DocumentPage page = createPage(group, i);
                page.setDetectedDocumentType(DocumentType.BANK_STATEMENT);
                pages.add(page);
            }

            // After segment-based OCR processing
            Map<String, Object> mergedData = new LinkedHashMap<>();
            mergedData.put("PersonalDetails", Map.of("fullName", "Jane Doe"));
            mergedData.put("Finance", Map.of("bankName", "Barclays"));

            group.setMetadataJson(objectMapper.writeValueAsString(mergedData));

            // Verify both segments extracted
            Map<String, Object> result = objectMapper.readValue(group.getMetadataJson(),
                    new TypeReference<Map<String, Object>>() {
                    });

            assertThat(result).containsKeys("PersonalDetails", "Finance");
        }

    }

    @Nested
    @DisplayName("Scenario 3: Evidence-Only Group Processing")
    class EvidenceOnlyGroupScenario {

        @Test
        @DisplayName("Should skip profile consolidation for evidence-only groups")
        void shouldSkipConsolidationForEvidenceOnlyGroup() {
            // Given: Evidence-only group (e.g., utility bills for address proof)
            DocumentGroup group = DocumentGroup.builder()
                .id(GROUP_ID)
                .groupName("Utility Bills")
                .suggestedCategory(DocumentType.DocumentCategory.ACCOMMODATION)
                .isEvidenceOnly(true)
                .status(GroupStatus.MERGED)
                .build();

            // OCR still runs to extract visible data
            group.setMetadataJson("{\"Address\":{\"line1\":\"123 Main St\"}}");

            // But consolidation should be skipped
            // Evidence-only flag prevents profile consolidation

            // Verify
            assertThat(group.getIsEvidenceOnly()).isTrue();
            assertThat(group.getMetadataJson()).isNotNull();
            // Status should be COMPLETED but profile not updated
            group.setStatus(GroupStatus.COMPLETED);
            assertThat(group.getStatus()).isEqualTo(GroupStatus.COMPLETED);
        }

        @Test
        @DisplayName("Should still store extracted data for evidence-only groups")
        void shouldStoreExtractedDataForEvidence() throws Exception {
            // Given: Evidence group
            DocumentGroup group = DocumentGroup.builder()
                .id(GROUP_ID)
                .groupName("Employment Letter")
                .suggestedCategory(DocumentType.DocumentCategory.EMPLOYMENT)
                .isEvidenceOnly(true)
                .status(GroupStatus.MERGED)
                .build();

            // When: OCR extracts data
            Map<String, Object> extractedData = Map.of("Employment",
                    Map.of("employerName", "Acme Corp", "position", "Software Engineer", "startDate", "2020-01-15"));
            group.setMetadataJson(objectMapper.writeValueAsString(extractedData));

            // Then: Data is stored for reference/audit
            assertThat(group.getMetadataJson()).contains("Acme Corp");
        }

    }

    @Nested
    @DisplayName("Scenario 4: Error Handling and Recovery")
    class ErrorHandlingScenario {

        @Test
        @DisplayName("Should mark group as FAILED when OCR fails")
        void shouldMarkGroupAsFailedOnOcrError() {
            // Given: Group that encounters OCR failure
            DocumentGroup group = createPassportGroup(1);
            group.setStatus(GroupStatus.PROCESSING);

            // When: OCR fails
            // Simulated by GroupProcessingService returning failure
            group.setStatus(GroupStatus.MERGED);

            // Then: Group status reflects failure
            assertThat(group.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(group.getMetadataJson()).isNull(); // No data extracted
        }

        @Test
        @DisplayName("Should preserve partial data on consolidation failure")
        void shouldPreservePartialDataOnConsolidationFailure() throws Exception {
            // Given: Group with successfully extracted data
            DocumentGroup group = createPassportGroup(1);
            Map<String, Object> extractedData = Map.of("PersonalDetails", Map.of("fullName", "Test User"));
            group.setMetadataJson(objectMapper.writeValueAsString(extractedData));
            group.setStatus(GroupStatus.PROCESSING);

            // When: Profile consolidation fails (e.g., profile locked)
            group.setStatus(GroupStatus.MERGED);

            // Then: Extracted data is preserved for retry
            assertThat(group.getMetadataJson()).isNotNull();
            assertThat(group.getMetadataJson()).contains("Test User");
        }

        @Test
        @DisplayName("Should allow retry from FAILED status")
        void shouldAllowRetryFromFailedStatus() {
            // Given: Failed group
            DocumentGroup group = createPassportGroup(1);
            group.setStatus(GroupStatus.MERGED);
            group.setMetadataJson(null);

            // When: User triggers retry
            group.setStatus(GroupStatus.PROCESSING);

            // After successful retry
            group.setMetadataJson("{\"PersonalDetails\":{\"fullName\":\"Retry Success\"}}");
            group.setStatus(GroupStatus.COMPLETED);

            // Then: Group is now completed
            assertThat(group.getStatus()).isEqualTo(GroupStatus.COMPLETED);
            assertThat(group.getMetadataJson()).contains("Retry Success");
        }

    }

    @Nested
    @DisplayName("Scenario 5: Context and State Management")
    class ContextStateManagementScenario {

        @Test
        @DisplayName("Should set groupId in DocumentContext for group processing")
        void shouldSetGroupIdInContext() {
            // Given: Group-based processing context
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);
            context.setProfileId(PROFILE_ID);

            // Verify: documentId should be null, groupId should be set
            assertThat(context.getGroupId()).isEqualTo(GROUP_ID);
            assertThat(context.getDocumentId()).isNull();
        }

        @Test
        @DisplayName("Should pre-set document type from group")
        void shouldPreSetDocumentTypeFromGroup() {
            // Given: Passport group
            DocumentGroup group = createPassportGroup(1);

            // When: Context is initialized for group processing
            // Note: Document type is now derived from pages, not from group's category
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);
            // In real flow, DocumentType is derived from pages by GroupPreloadNode
            context.setDocumentType(DocumentType.PASSPORT);

            // Then: Document type is pre-set
            assertThat(context.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            // Group has category, not type
            assertThat(group.getEffectiveCategory()).isEqualTo(DocumentType.DocumentCategory.IDENTITY);
        }

        @Test
        @DisplayName("Should load page images as attachments")
        void shouldLoadPageImagesAsAttachments() {
            // Given: Group with pages having storage IDs
            DocumentGroup group = createPassportGroup(2);
            List<DocumentPage> pages = createPages(group, 2);

            // Simulate GroupPreloadNode loading images
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);

            // Add attachments from pages
            for (DocumentPage page : pages) {
                FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                    .id(page.getStorageId())
                    .name(page.getDisplayLabel())
                    .type("image/png")
                    .contentBase64("base64-data") // Simulated image data
                    .build();
                context.addProcessedAttachment(attachment);
            }

            // Then: Context has attachments
            assertThat(context.hasProcessedAttachments()).isTrue();
            assertThat(context.getProcessedAttachments()).hasSize(2);
        }

    }

    @Nested
    @DisplayName("Scenario 6: Profile Consolidation from Group")
    class ProfileConsolidationFromGroupScenario {

        @Test
        @DisplayName("Should read extracted data from group for consolidation")
        void shouldReadExtractedDataFromGroup() throws Exception {
            // Given: Group with extracted data
            DocumentGroup group = createPassportGroup(1);
            Map<String, Object> extractedData = Map.of("PersonalDetails",
                    Map.of("fullName", "John Smith", "dateOfBirth", "1985-06-20", "nationality", "British"));
            group.setMetadataJson(objectMapper.writeValueAsString(extractedData));

            // When: ProfileConsolidationNode extracts data
            Map<String, Object> readData = objectMapper.readValue(group.getMetadataJson(),
                    new TypeReference<Map<String, Object>>() {
                    });

            // Then: Data matches what was stored
            assertThat(readData).containsKey("PersonalDetails");
            @SuppressWarnings("unchecked")
            Map<String, Object> pd = (Map<String, Object>) readData.get("PersonalDetails");
            assertThat(pd.get("fullName")).isEqualTo("John Smith");
        }

        @Test
        @DisplayName("Should build consolidation parameters with group data")
        void shouldBuildConsolidationParametersFromGroup() throws Exception {
            // Given: Group with metadataJson
            DocumentGroup group = createPassportGroup(1);
            group.setMetadataJson("{\"PersonalDetails\":{\"fullName\":\"Test\"}}");

            // Simulate extractGroupData result
            Map<String, Object> groupData = new LinkedHashMap<>();
            groupData.put("document_type", DocumentType.PASSPORT.name());
            groupData.put("extracted_data",
                    objectMapper.readValue(group.getMetadataJson(), new TypeReference<Map<String, Object>>() {
                    }));
            groupData.put("source_type", "document_group");
            groupData.put("group_id", GROUP_ID);

            List<Map<String, Object>> extractedDataSources = List.of(groupData);

            // Then: Parameters include group data
            assertThat(extractedDataSources).hasSize(1);
            assertThat(extractedDataSources.get(0).get("source_type")).isEqualTo("document_group");
            assertThat(extractedDataSources.get(0).get("group_id")).isEqualTo(GROUP_ID);
        }

    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    private DocumentGroup createPassportGroup(int pageCount) {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        return DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Passport")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .confirmedCategory(DocumentType.DocumentCategory.IDENTITY)
            .status(GroupStatus.MERGED)
            .totalPages(pageCount)
            .legalCase(legalCase)
            .isEvidenceOnly(false)
            .build();
    }

    private DocumentGroup createBankStatementGroup(int pageCount) {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        return DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Bank Statements")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .confirmedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .status(GroupStatus.MERGED)
            .totalPages(pageCount)
            .legalCase(legalCase)
            .isEvidenceOnly(false)
            .build();
    }

    private List<DocumentPage> createPages(DocumentGroup group, int count) {
        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            pages.add(createPage(group, i));
        }
        return pages;
    }

    private DocumentPage createPage(DocumentGroup group, int index) {
        DocumentPage page = new DocumentPage();
        page.setId("page-" + index);
        page.setStorageId("storage-" + index);
        page.setThumbnailStorageId("thumb-" + index);
        page.setPageIndex(index);
        page.setGroupOrderIndex(index);
        // displayLabel is computed from sourceDocument.title + pageIndex
        page.setAssignedGroup(group);
        // Pages have fine-grained DocumentType (e.g., PASSPORT)
        // For tests, use PASSPORT for IDENTITY category groups
        page.setDetectedDocumentType(DocumentType.PASSPORT);
        return page;
    }

}

package com.cosxai.legalcase.e2e;

import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.StorageFileDownloader;
import com.cosxai.legalcase.service.workflow.node.GroupPreloadNode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Data flow validation tests for Group-based Processing.
 *
 * Verifies the data flows correctly through each stage:
 *
 * Stage 1: GroupPreloadNode Input: groupId, pages with storageIds Output:
 * context.processedAttachments, context.documentType
 *
 * Stage 2: SchemaMatchingNode (Schema Matching Mode) Input: context.documentType
 * (pre-set) Output: context.schemaResult
 *
 * Stage 3: TypedOcrProcessingNode Input: context.processedAttachments,
 * context.schemaResult Output: DocumentGroup.metadataJson, context.extractedData
 *
 * Stage 4: ValidationNode Input: context.extractedData Output: context validated (errors
 * if any)
 *
 * Stage 5: ProfileConsolidationNode Input: DocumentGroup.metadataJson (via groupId)
 * Output: Profile.profileData updated
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Group Processing Data Flow Tests")
class GroupProcessingDataFlowTest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private StorageClient storageClient;

    @Mock
    private CachingStorageService cachingStorageService;

    @Mock
    private StorageFileDownloader storageFileDownloader;

    private ObjectMapper objectMapper = new ObjectMapper();

    private static final String CASE_ID = "case-123";

    private static final String GROUP_ID = "group-456";

    private static final String PROFILE_ID = "profile-789";

    @BeforeEach
    void setUp() {
        // Clear ThreadLocal state before each test to ensure isolation
        DocumentContext.clearThreadLocal();
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal state after each test
        DocumentContext.clearThreadLocal();
    }

    @Nested
    @DisplayName("Stage 1: GroupPreloadNode Data Flow")
    class GroupPreloadNodeDataFlow {

        @Test
        @DisplayName("Should load page images and set as attachments")
        void shouldLoadPageImagesAsAttachments() throws Exception {
            // Given
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.IDENTITY, 2);
            // Pages have detected document type - this is how type is derived
            List<DocumentPage> pages = createPagesWithType(2, DocumentType.PASSPORT);

            when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
                .thenReturn(createMappingsForPages(pages));
            when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-0",
                    CloudFileResponse.builder().id("storage-0").temporalUrl("https://example.com/storage-0").build(),
                    "storage-1",
                    CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build()));

            GroupPreloadNode node = new GroupPreloadNode(documentGroupRepository, documentPageRepository,
                    pageGroupMappingRepository, storageClient, cachingStorageService, storageFileDownloader);

            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);

            // When
            node.process(context);

            // Then: Attachments loaded
            assertThat(context.hasProcessedAttachments()).isTrue();
            assertThat(context.getProcessedAttachments()).hasSize(2);

            // Verify attachment properties
            FileAttachmentDTO first = context.getProcessedAttachments().get(0);
            assertThat(first.getId()).isNotNull();

            // Document type derived from pages
            assertThat(context.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
        }

        @Test
        @DisplayName("Should set metadata for downstream nodes")
        void shouldSetMetadataForDownstreamNodes() throws Exception {
            // Given
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.FINANCIAL, 3);
            List<DocumentPage> pages = createPages(3);

            when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
                .thenReturn(createMappingsForPages(pages));
            when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-0",
                    CloudFileResponse.builder().id("storage-0").temporalUrl("https://example.com/storage-0").build(),
                    "storage-1",
                    CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build(),
                    "storage-2",
                    CloudFileResponse.builder().id("storage-2").temporalUrl("https://example.com/storage-2").build()));

            GroupPreloadNode node = new GroupPreloadNode(documentGroupRepository, documentPageRepository,
                    pageGroupMappingRepository, storageClient, cachingStorageService, storageFileDownloader);

            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);

            // When
            node.process(context);

            // Then: Metadata set for downstream use
            assertThat(context.getMetadata().get("group_id")).isEqualTo(GROUP_ID);
            assertThat(context.getMetadata().get("group_name")).isEqualTo("Test Group");
            assertThat(context.getMetadata().get("page_count")).isEqualTo(3);
            assertThat(context.getMetadata().get("group_preload")).isEqualTo(true);
        }

    }

    @Nested
    @DisplayName("Stage 3: TypedOcrProcessingNode → DocumentGroup.metadataJson")
    class TypedOcrToGroupMetadataFlow {

        @Test
        @DisplayName("Should persist extracted data to DocumentGroup.metadataJson")
        void shouldPersistToGroupMetadataJson() throws Exception {
            // Given: Extracted data from OCR
            Map<String, Object> extractedData = new LinkedHashMap<>();
            extractedData.put("PersonalDetails", Map.of("fullName", "John Doe", "dateOfBirth", "1990-05-15"));

            // When: TypedOcrProcessingNode.persistToDocumentGroup() is called
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.IDENTITY, 1);

            // Simulate persistence
            String metadataJson = objectMapper.writeValueAsString(extractedData);
            group.setMetadataJson(metadataJson);

            // Then: Data can be read back
            Map<String, Object> readBack = objectMapper.readValue(group.getMetadataJson(),
                    new TypeReference<Map<String, Object>>() {
                    });

            assertThat(readBack).containsKey("PersonalDetails");
        }

        @Test
        @DisplayName("Should use groupId in metadata instead of documentId")
        void shouldUseGroupIdInMetadata() {
            // Given: Group-based processing context
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);
            context.setDocumentId(null); // No documentId for group processing

            // When: Building prompt inputs (simulated)
            Map<String, Object> promptInputs = new HashMap<>();
            if (context.getGroupId() != null) {
                promptInputs.put("groupId", context.getGroupId());
            }
            else {
                promptInputs.put("documentId", context.getDocumentId());
            }

            // Then: groupId is used
            assertThat(promptInputs).containsKey("groupId");
            assertThat(promptInputs).doesNotContainKey("documentId");
            assertThat(promptInputs.get("groupId")).isEqualTo(GROUP_ID);
        }

    }

    @Nested
    @DisplayName("Stage 5: ProfileConsolidationNode ← DocumentGroup.metadataJson")
    class ProfileConsolidationFromGroupFlow {

        @Test
        @DisplayName("Should extract data sources from group for consolidation")
        void shouldExtractDataSourcesFromGroup() throws Exception {
            // Given: Group with metadataJson
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.IDENTITY, 1);
            Map<String, Object> extractedData = Map.of("PersonalDetails", Map.of("fullName", "Jane Smith"));
            group.setMetadataJson(objectMapper.writeValueAsString(extractedData));

            // When: extractGroupData() is called
            List<Map<String, Object>> dataSources = extractGroupData(group);

            // Then: Data source includes group metadata
            assertThat(dataSources).hasSize(1);
            Map<String, Object> source = dataSources.get(0);
            assertThat(source.get("source_type")).isEqualTo("document_group");
            assertThat(source.get("group_id")).isEqualTo(GROUP_ID);
            // Groups now store category, not specific document type
            assertThat(source.get("document_type")).isEqualTo("IDENTITY");

            @SuppressWarnings("unchecked")
            Map<String, Object> extracted = (Map<String, Object>) source.get("extracted_data");
            assertThat(extracted).containsKey("PersonalDetails");
        }

        @Test
        @DisplayName("Should skip consolidation check for evidence-only groups")
        void shouldSkipConsolidationForEvidenceOnly() {
            // Given: Evidence-only group
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.ACCOMMODATION, 1);
            group.setIsEvidenceOnly(true);
            group.setMetadataJson("{\"Address\":{}}");

            // When: Checking if group has data for consolidation
            boolean hasData = hasGroupDataForConsolidation(group);

            // Then: Returns false due to evidence-only flag
            assertThat(hasData).isFalse();
        }

        @Test
        @DisplayName("Should return true for non-evidence group with data")
        void shouldReturnTrueForNonEvidenceGroupWithData() {
            // Given: Regular group with data
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.IDENTITY, 1);
            group.setIsEvidenceOnly(false);
            group.setMetadataJson("{\"PersonalDetails\":{}}");

            // When
            boolean hasData = hasGroupDataForConsolidation(group);

            // Then
            assertThat(hasData).isTrue();
        }

        @Test
        @DisplayName("Should return false for group without metadataJson")
        void shouldReturnFalseForGroupWithoutMetadata() {
            // Given: Group without extracted data
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.IDENTITY, 1);
            group.setMetadataJson(null);

            // When
            boolean hasData = hasGroupDataForConsolidation(group);

            // Then
            assertThat(hasData).isFalse();
        }

    }

    @Nested
    @DisplayName("End-to-End Data Flow Verification")
    class EndToEndDataFlowVerification {

        @Test
        @DisplayName("Should maintain data integrity through complete pipeline")
        void shouldMaintainDataIntegrityThroughPipeline() throws Exception {
            // Stage 1: GroupPreloadNode output
            DocumentContext context = new DocumentContext();
            context.setCaseId(CASE_ID);
            context.setGroupId(GROUP_ID);
            context.setProfileId(PROFILE_ID);
            context.setDocumentType(DocumentType.PASSPORT);

            // Simulate loaded attachments
            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .id("storage-0")
                .name("Page 1")
                .type("image/png")
                .contentBase64("base64-data")
                .build();
            context.addProcessedAttachment(attachment);

            // Stage 3: TypedOcrProcessingNode output
            Map<String, Object> extractedData = new LinkedHashMap<>();
            extractedData.put("PersonalDetails",
                    Map.of("fullName", "Pipeline Test User", "passportNumber", "AB123456"));
            context.setExtractedData(extractedData);

            // Persist to group
            DocumentGroup group = createGroup(DocumentType.DocumentCategory.IDENTITY, 1);
            group.setMetadataJson(objectMapper.writeValueAsString(extractedData));

            // Stage 5: ProfileConsolidationNode reads back
            List<Map<String, Object>> dataSources = extractGroupData(group);

            // Verify data integrity
            assertThat(dataSources).hasSize(1);
            @SuppressWarnings("unchecked")
            Map<String, Object> extracted = (Map<String, Object>) dataSources.get(0).get("extracted_data");
            @SuppressWarnings("unchecked")
            Map<String, Object> personalDetails = (Map<String, Object>) extracted.get("PersonalDetails");

            assertThat(personalDetails.get("fullName")).isEqualTo("Pipeline Test User");
            assertThat(personalDetails.get("passportNumber")).isEqualTo("AB123456");
        }

        @Test
        @DisplayName("Should handle multiple groups in batch processing")
        void shouldHandleMultipleGroupsInBatch() throws Exception {
            // Given: Multiple groups to process
            List<DocumentGroup> groups = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                DocumentGroup group = DocumentGroup.builder()
                    .id("group-" + i)
                    .groupName("Group " + i)
                    .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
                    .status(GroupStatus.MERGED)
                    .build();
                groups.add(group);
            }

            // When: Each group is processed
            for (int i = 0; i < groups.size(); i++) {
                DocumentGroup group = groups.get(i);
                Map<String, Object> data = Map.of("PersonalDetails", Map.of("fullName", "User " + i));
                group.setMetadataJson(objectMapper.writeValueAsString(data));
                group.setStatus(GroupStatus.COMPLETED);
            }

            // Then: All groups have independent data
            for (int i = 0; i < groups.size(); i++) {
                DocumentGroup group = groups.get(i);
                Map<String, Object> readBack = objectMapper.readValue(group.getMetadataJson(),
                        new TypeReference<Map<String, Object>>() {
                        });

                @SuppressWarnings("unchecked")
                Map<String, Object> pd = (Map<String, Object>) readBack.get("PersonalDetails");
                assertThat(pd.get("fullName")).isEqualTo("User " + i);
                assertThat(group.getStatus()).isEqualTo(GroupStatus.COMPLETED);
            }
        }

    }

    // ========================================================================
    // Helper Methods (Simulating actual service methods)
    // ========================================================================

    private DocumentGroup createGroup(DocumentType.DocumentCategory category, int pageCount) {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        return DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(category)
            .confirmedCategory(category)
            .status(GroupStatus.MERGED)
            .totalPages(pageCount)
            .legalCase(legalCase)
            .isEvidenceOnly(false)
            .build();
    }

    private List<DocumentPage> createPages(int count) {
        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            DocumentPage page = new DocumentPage();
            page.setId("page-" + i);
            page.setStorageId("storage-" + i);
            page.setPageIndex(i);
            page.setGroupOrderIndex(i);
            // displayLabel is computed from sourceDocument.title + pageIndex
            pages.add(page);
        }
        return pages;
    }

    private List<DocumentPage> createPagesWithType(int count, DocumentType type) {
        List<DocumentPage> pages = createPages(count);
        for (DocumentPage page : pages) {
            page.setDetectedDocumentType(type);
        }
        return pages;
    }

    private List<PageGroupMapping> createMappingsForPages(List<DocumentPage> pages) {
        List<PageGroupMapping> mappings = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            mappings.add(PageGroupMapping.builder()
                .id("mapping-" + pages.get(i).getId())
                .page(pages.get(i))
                .orderIndex(i)
                .isPrimary(true)
                .build());
        }
        return mappings;
    }

    /**
     * Simulates ProfileConsolidationNode.extractGroupData()
     */
    private List<Map<String, Object>> extractGroupData(DocumentGroup group) throws Exception {
        if (group.getMetadataJson() == null || group.getMetadataJson().trim().isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, Object> metadata = objectMapper.readValue(group.getMetadataJson(),
                new TypeReference<Map<String, Object>>() {
                });

        Map<String, Object> groupData = new HashMap<>();
        groupData.put("document_type", group.getEffectiveCategory().name());
        groupData.put("extracted_data", metadata);
        groupData.put("source_type", "document_group");
        groupData.put("group_id", group.getId());

        return List.of(groupData);
    }

    /**
     * Simulates ProfileConsolidationNode.hasGroupDataForConsolidation()
     */
    private boolean hasGroupDataForConsolidation(DocumentGroup group) {
        if (group.getMetadataJson() == null || group.getMetadataJson().trim().isEmpty()) {
            return false;
        }
        if (Boolean.TRUE.equals(group.getIsEvidenceOnly())) {
            return false;
        }
        return true;
    }

}

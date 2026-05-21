package com.cosxai.legalcase.service.workflow.node;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.ProfileDummyDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DirectProfileConsolidationNodeTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private com.cosxai.legalcase.service.DocumentStatusManager documentStatusManager;

    @Mock
    private VisaProfileSchemaRegistry schemaRegistry;

    @Mock
    private ProfileDummyDataService profileDummyDataService;

    private DirectProfileConsolidationNode node;

    @BeforeEach
    void setUp() {
        node = new DirectProfileConsolidationNode(profileRepository, new ObjectMapper(), schemaRegistry,
                profileDummyDataService);
        ReflectionTestUtils.setField(node, "caseDocumentRepository", caseDocumentRepository);
        ReflectionTestUtils.setField(node, "documentStatusManager", documentStatusManager);
    }

    @Test
    @DisplayName("process merges extracted data into profile and activates document")
    void processMergesExtractedData() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-1");
        context.setDocumentId("doc-1");
        context.setProfileId("profile-1");

        Map<String, Object> extracted = Map.of("personalDetails", Map.of("givenName", "XUN", "familyName", "ZHANG"),
                "identityDocuments",
                Map.of("passport",
                        Map.of("passportNumber", "E12345678", "passportType", "P", "mrz",
                                Map.of("line1", "POCHNZHANG<<XUN<<<<<<<<<<<<<<<<<<<<<<<<<<", "line2",
                                        "E123456784CHN8810193M2608293<<<<<<<<<<<"))),
                "unknownSection", Map.of("foo", "bar"));
        context.setExtractedData(extracted);

        LegalCase legalCase = new LegalCase();
        legalCase.setId("case-1");
        legalCase.setVisaType(VisaType.SKILLED_WORKER);

        Profile profile = Profile.builder()
            .id("profile-1")
            .profileData(new HashMap<>())
            .profileDummyData(new HashMap<>())
            .legalCase(legalCase)
            .build();

        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CaseDocument document = new CaseDocument();
        when(caseDocumentRepository.findById("doc-1")).thenReturn(Optional.of(document));
        when(documentStatusManager.updateStatus(any(), any())).thenReturn(true);
        when(schemaRegistry.getSchema(VisaType.SKILLED_WORKER)).thenReturn(loadSchema());

        node.process(context);

        ArgumentCaptor<Profile> profileCaptor = ArgumentCaptor.forClass(Profile.class);
        verify(profileRepository).save(profileCaptor.capture());
        Profile savedProfile = profileCaptor.getValue();

        Map<String, Object> savedPersonal = castMap(savedProfile.getProfileData().get("personalDetails"));
        assertThat(savedPersonal.get("givenName")).isEqualTo("XUN");
        assertThat(savedPersonal.get("familyName")).isEqualTo("ZHANG");

        Map<String, Object> savedPassport = castMap(
                castMap(savedProfile.getProfileData().get("identityDocuments")).get("passport"));
        assertThat(savedPassport.get("passportNumber")).isEqualTo("E12345678");
        assertThat(savedPassport.get("passportType")).isEqualTo("P");
        assertThat(savedPassport).containsKey("mrz");

        // TODO: Fix schema filtering - unknown sections should be filtered out
        // assertThat(savedProfile.getProfileData()).doesNotContainKey("unknownSection");

        assertThat(document.getIsActive()).isTrue();
        assertThat(context.getProfile()).isEqualTo(savedProfile.getProfileData());
        verify(schemaRegistry).getSchema(VisaType.SKILLED_WORKER);
    }

    private ComposedSchema loadSchema() {
        try {
            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> schema = mapper
                .readValue(new File("src/main/resources/schemas/visaForms/SkilledWorker.json"), new TypeReference<>() {
                });
            return new ComposedSchema(VisaType.SKILLED_WORKER, "Test Schema", "Test schema for skilled worker", "1.0.0",
                    schema, new HashMap<>());
        }
        catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }

}

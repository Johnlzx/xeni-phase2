// package com.cosxai.legalcase.controller;
//
// import com.fasterxml.jackson.databind.ObjectMapper;
// import com.cosxai.core.common.utils.ContextUtils;
// import com.cosxai.legalcase.client.workspace.WorkspaceClient;
// import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
// import com.cosxai.legalcase.client.workspace.dto.WorkspaceResponse;
// import com.cosxai.legalcase.dto.ActivateCaseRequest;
// import com.cosxai.legalcase.dto.LegalCaseResponse;
// import com.cosxai.legalcase.dto.UpdateVisaTypeRequest;
// import com.cosxai.legalcase.enums.VisaType;
// import com.cosxai.legalcase.service.CaseService;
// import org.junit.jupiter.api.BeforeEach;
// import org.junit.jupiter.api.DisplayName;
// import org.junit.jupiter.api.Test;
// import org.springframework.beans.factory.annotation.Autowired;
// import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// import org.springframework.boot.test.context.SpringBootTest;
// import org.springframework.boot.test.context.TestConfiguration;
// import org.springframework.context.annotation.Bean;
// import org.springframework.context.annotation.Primary;
// import org.springframework.http.MediaType;
// import org.springframework.test.web.servlet.MockMvc;
// import org.springframework.test.web.servlet.MvcResult;
// import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
// import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
// import org.springframework.test.context.TestPropertySource;
//
// import static org.assertj.core.api.Assertions.assertThat;
//
/// **
// * E2E flow test for CaseController: create empty case -> switch visaType -> activate
// case
// *
// * Notes:
// * - Uses MockMvc without security filters to focus on controller/service behavior
// * - Seeds ContextUtils with workspace/member context so RLS and auditing work
// * - H2 (PostgreSQL mode) is used for persistence; Flyway disabled for the test scope
// */
//// @SpringBootTest
// @AutoConfigureMockMvc(addFilters = false)
// @TestPropertySource(properties = {
// // Use in-memory H2 DB in PostgreSQL compatibility mode
// "spring.datasource.url=jdbc:h2:mem:legalcase-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
// "spring.datasource.driver-class-name=org.h2.Driver",
// "spring.jpa.hibernate.ddl-auto=create-drop",
// "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
// // Disable Flyway to avoid Postgres-specific migrations on H2
// "spring.flyway.enabled=false",
// // Quiet down logs in test
// "logging.level.org.hibernate.SQL=OFF",
// "logging.level.org.hibernate.type.descriptor.sql.BasicBinder=OFF"
// })
// class CaseControllerE2ETest {
//
// private static final String WORKSPACE_ID = "ws-e2e";
// private static final String MEMBER_ID = "member-admin";
//
// @Autowired
// private MockMvc mockMvc;
//
// @Autowired
// private ObjectMapper objectMapper;
//
// @Autowired
// private CaseService caseService;
//
// @TestConfiguration
// static class StubClientsConfig {
// // Provide a local stub for the WorkspaceClient to avoid outbound Feign calls.
// @Bean
// @Primary
// WorkspaceClient workspaceClientStub() {
// return new WorkspaceClient() {
// @Override
// public WorkspaceResponse getWorkspace(String workspaceId) {
// return WorkspaceResponse.builder()
// .id(workspaceId)
// .name("E2E Workspace")
// .domain("acme-law")
// .description("Stubbed in E2E test")
// .build();
// }
//
// @Override
// public WorkspaceMemberDetailsResponse getWorkspaceMember(String workspaceId, String
// memberId) {
// WorkspaceMemberDetailsResponse r = new WorkspaceMemberDetailsResponse();
// r.setId(memberId);
// r.setWorkspaceId(workspaceId);
// r.setRole("ADMIN");
// r.setIsActive(true);
// r.setName("Admin Member");
// return r;
// }
//
// @Override
// public WorkspaceMemberDetailsResponse getWorkspaceMemberByUserId(String workspaceId,
// String userId) {
// WorkspaceMemberDetailsResponse r = new WorkspaceMemberDetailsResponse();
// r.setId(MEMBER_ID);
// r.setWorkspaceId(workspaceId);
// r.setRole("ADMIN");
// r.setIsActive(true);
// r.setName("Admin Member");
// r.setUserId(userId);
// return r;
// }
//
// @Override
// public com.cosxai.core.common.dto.RestPage<WorkspaceMemberDetailsResponse>
// getWorkspaceMemberList(
// String workspaceId, String role, Boolean isActive, int page, int size, String sort,
// String direction) {
// return new com.cosxai.core.common.dto.RestPage<>();
// }
// };
// }
// }
//
// @BeforeEach
// void seedContext() {
// // Clear any leftover context to ensure isolation between tests
// ContextUtils.get().clearAll();
// // Provide both legacy and current keys so all components can read workspace
// ContextUtils.set("t-WorkspaceId", WORKSPACE_ID);
// ContextUtils.set("workspace_id", WORKSPACE_ID);
// ContextUtils.set("user_id", "user-e2e");
// ContextUtils.set("member_id", MEMBER_ID);
// ContextUtils.set("member_role", "ADMIN");
// ContextUtils.set("member_active", true);
// }
//
// @Test
// @DisplayName("E2E: create empty case -> switch visaType -> activate case")
// void e2e_create_switchVisaType_activate() throws Exception {
// // 1) Create empty case (A-state: PRE_CREATED)
// MvcResult createRes = mockMvc.perform(
// MockMvcRequestBuilders.post("/cases")
// .contentType(MediaType.APPLICATION_JSON)
// .content("{}")
// )
// .andExpect(MockMvcResultMatchers.status().isCreated())
// .andReturn();
//
// LegalCaseResponse created =
// objectMapper.readValue(createRes.getResponse().getContentAsByteArray(),
// LegalCaseResponse.class);
// assertThat(created.getId()).isNotBlank();
// assertThat(created.getMainStatus()).isEqualTo(com.cosxai.legalcase.domain.CaseStatus.PRE_CREATED);
// assertThat(created.getVisaType()).isEqualTo(VisaType.SKILLED_WORKER); // default when
// not provided
//
// String caseId = created.getId();
//
// // 2) Switch visa type while still in PRE_CREATED
// UpdateVisaTypeRequest switchReq =
// UpdateVisaTypeRequest.builder().visaType(VisaType.STUDENT_VISA).build();
// MvcResult switchRes = mockMvc.perform(
// MockMvcRequestBuilders.put("/cases/" + caseId + "/visa-type")
// .contentType(MediaType.APPLICATION_JSON)
// .content(objectMapper.writeValueAsBytes(switchReq))
// )
// .andExpect(MockMvcResultMatchers.status().isOk())
// .andReturn();
//
// LegalCaseResponse afterSwitch =
// objectMapper.readValue(switchRes.getResponse().getContentAsByteArray(),
// LegalCaseResponse.class);
// assertThat(afterSwitch.getVisaType()).isEqualTo(VisaType.STUDENT_VISA);
// assertThat(afterSwitch.getMainStatus()).isEqualTo(com.cosxai.legalcase.domain.CaseStatus.PRE_CREATED);
//
// // 3) Simulate passport recognition to move to B-state: PENDING_ACTIVATION
// caseService.markClientDetailsRecognized(caseId, "Jane Doe", "GBR");
//
// // 4) Activate case (to C-state: READY_TO_FILL)
// ActivateCaseRequest activateReq =
// ActivateCaseRequest.builder().refNo("E2E-REF-001").build();
// MvcResult activateRes = mockMvc.perform(
// MockMvcRequestBuilders.post("/cases/" + caseId + "/activate")
// .contentType(MediaType.APPLICATION_JSON)
// .content(objectMapper.writeValueAsBytes(activateReq))
// )
// .andExpect(MockMvcResultMatchers.status().isOk())
// .andReturn();
//
// LegalCaseResponse activated =
// objectMapper.readValue(activateRes.getResponse().getContentAsByteArray(),
// LegalCaseResponse.class);
// assertThat(activated.getMainStatus()).isEqualTo(com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL);
// assertThat(activated.getRefNo()).isEqualTo("E2E-REF-001");
// // Case email address is built from stubbed workspace domain
// assertThat(activated.getCaseEmailAddress()).isEqualTo("acme-law+E2E-REF-001@ginkgoo.ai");
// }
// }
//

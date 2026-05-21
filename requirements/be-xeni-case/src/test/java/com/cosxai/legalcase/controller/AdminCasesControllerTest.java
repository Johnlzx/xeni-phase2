package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.dto.AdminCaseListResponse;
import com.cosxai.legalcase.dto.AdminCaseStatisticsResponse;
import com.cosxai.legalcase.service.CaseService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCasesControllerTest {

    @Mock
    private CaseService caseService;

    @InjectMocks
    private AdminCasesController adminCasesController;

    @Test
    void testListCasesForAdmin() {
        // Arrange
        AdminCaseListResponse mockResponse = AdminCaseListResponse.builder()
            .id("test-case-id")
            .title("Test Case")
            .createdAt(LocalDateTime.now())
            .createdBy("admin@example.com")
            .clientName("John Doe")
            .documentsCount(5L)
            .build();

        Page<AdminCaseListResponse> mockPage = new PageImpl<>(List.of(mockResponse), PageRequest.of(0, 20), 1);

        when(caseService.listCasesForAdmin(anyString(), anyString(), any(Pageable.class))).thenReturn(mockPage);

        // Act
        ResponseEntity<Page<AdminCaseListResponse>> response = adminCasesController.listCasesForAdmin("workspace-123",
                "test", 0, 20, "DESC", "createdAt");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().getTotalElements());
        assertEquals("Test Case", response.getBody().getContent().get(0).getTitle());
        assertEquals("John Doe", response.getBody().getContent().get(0).getClientName());
    }

    @Test
    void testListCasesForAdmin_WithoutSearchTerm() {
        // Arrange
        Page<AdminCaseListResponse> mockPage = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);

        when(caseService.listCasesForAdmin(isNull(), isNull(), any(Pageable.class))).thenReturn(mockPage);

        // Act
        ResponseEntity<Page<AdminCaseListResponse>> response = adminCasesController.listCasesForAdmin(null, null, 0, 20,
                "DESC", "createdAt");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals(0, response.getBody().getTotalElements());
    }

    @Test
    void testListCasesForAdmin_WithWorkspaceOnly() {
        // Arrange
        AdminCaseListResponse mockResponse = AdminCaseListResponse.builder()
            .id("case-456")
            .title("Workspace Specific Case")
            .createdAt(LocalDateTime.now())
            .createdBy("user@example.com")
            .clientName("Jane Smith")
            .documentsCount(3L)
            .build();

        Page<AdminCaseListResponse> mockPage = new PageImpl<>(List.of(mockResponse), PageRequest.of(0, 20), 1);

        when(caseService.listCasesForAdmin(eq("workspace-456"), isNull(), any(Pageable.class))).thenReturn(mockPage);

        // Act
        ResponseEntity<Page<AdminCaseListResponse>> response = adminCasesController.listCasesForAdmin("workspace-456",
                null, 0, 20, "DESC", "createdAt");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().getTotalElements());
        assertEquals("Workspace Specific Case", response.getBody().getContent().get(0).getTitle());
    }

    @Test
    void testGetStatistics() {
        // Arrange
        AdminCaseStatisticsResponse mockStats = AdminCaseStatisticsResponse.builder()
            .totalCases(100L)
            .casesInCurrentMonth(15L)
            .workspaceId("workspace-123")
            .build();

        when(caseService.getAdminStatistics(anyString())).thenReturn(mockStats);

        // Act
        ResponseEntity<AdminCaseStatisticsResponse> response = adminCasesController.getStatistics("workspace-123");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals(100L, response.getBody().getTotalCases());
        assertEquals(15L, response.getBody().getCasesInCurrentMonth());
        assertEquals("workspace-123", response.getBody().getWorkspaceId());
    }

    @Test
    void testGetStatistics_AllWorkspaces() {
        // Arrange
        AdminCaseStatisticsResponse mockStats = AdminCaseStatisticsResponse.builder()
            .totalCases(500L)
            .casesInCurrentMonth(50L)
            .workspaceId(null)
            .build();

        when(caseService.getAdminStatistics(isNull())).thenReturn(mockStats);

        // Act
        ResponseEntity<AdminCaseStatisticsResponse> response = adminCasesController.getStatistics(null);

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals(500L, response.getBody().getTotalCases());
        assertEquals(50L, response.getBody().getCasesInCurrentMonth());
        assertNull(response.getBody().getWorkspaceId());
    }

}
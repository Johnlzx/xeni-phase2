package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to create a new legal case")
public class CreateLegalCaseRequest {

    @Schema(description = "Case title", example = "UK Skilled Worker Visa Application", maxLength = 255)
    @Size(max = 255, message = "Case title is too long (maximum 255 characters)")
    private String title;

    @Schema(description = "Case description", example = "Initial visa application for software engineer position",
            maxLength = 2000)
    @Size(max = 2000, message = "Case description is too long (maximum 2000 characters)")
    private String description;

    @Schema(description = "User-supplied case reference number used for email routing", example = "CLIENT-2025-001",
            required = true, maxLength = 128)
    @NotBlank(message = "Case reference number is required")
    @Size(max = 128, message = "Case reference number is too long (maximum 128 characters)")
    private String refNo;

    @Schema(description = "Unique client identifier", example = "550e8400-e29b-41d4-a716-446655440000")
    private String clientId = UUID.randomUUID().toString();

    @Schema(description = "Client full name", example = "John Smith", required = true, maxLength = 255)
    @Size(max = 255, message = "Client name is too long (maximum 255 characters)")
    @NotBlank(message = "Please provide the client's full name")
    private String clientName;

    @Schema(description = "Client email address", example = "john.smith@example.com", required = true, format = "email")
    @Email(message = "Please enter a valid email address")
    @NotBlank(message = "Client email address is required")
    private String clientEmail;

    @Schema(description = "Client nationality as ISO 3166-1 Alpha-3 code", example = "USA", required = true,
            minLength = 3, maxLength = 3)
    @NotBlank(message = "Please specify the client's nationality")
    // @Size(min = 3, max = 3, message = "Client nationality must be ISO 3166-1 Alpha-3
    // code")
    private String clientNationality;

    @Schema(description = "Case start date", example = "2024-01-15T10:00:00")
    private LocalDateTime startDate;

    @Schema(description = "Planned travel date", example = "2024-06-01T00:00:00")
    private LocalDateTime travelDate;

    @Schema(description = "Type of visa being applied for", example = "SKILLED_WORKER")
    private VisaType visaType;

    @Schema(description = "Additional case-specific data",
            example = "{\"priority\": \"high\", \"referenceNumber\": \"REF123\"}")
    private Map<String, Object> additionalData;

    @Schema(description = "ID of the advisor workspace member assigned to this case", example = "advisor-001")
    private String advisorMemberId;

    @Schema(description = "ID of the assistant workspace member assigned to this case", example = "assistant-001")
    private String assistantMemberId;

}

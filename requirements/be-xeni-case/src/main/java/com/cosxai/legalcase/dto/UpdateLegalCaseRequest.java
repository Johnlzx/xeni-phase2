package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.enums.VisaType;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateLegalCaseRequest {

    @Size(max = 255, message = "Title cannot exceed 255 characters")
    private String title;

    @Size(max = 2000, message = "Description cannot exceed 2000 characters")
    private String description;

    @Size(max = 255, message = "Client name cannot exceed 255 characters")
    private String clientName;

    private CaseDocumentationStatus status;

    private LocalDateTime startDate;

    private LocalDateTime endDate;

    private LocalDateTime travelDate;

    private VisaType visaType;

    private String advisorMemberId;

    private String assistantMemberId;

    @Size(max = 255, message = "Client email cannot exceed 255 characters")
    private String clientEmail;

    @Size(max = 100, message = "Reference number cannot exceed 100 characters")
    private String refNo;

}

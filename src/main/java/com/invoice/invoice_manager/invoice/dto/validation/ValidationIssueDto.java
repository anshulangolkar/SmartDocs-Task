package com.invoice.invoice_manager.invoice.dto.validation;


import com.invoice.invoice_manager.constants.ValidationCode;
import com.invoice.invoice_manager.constants.ValidationSeverity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ValidationIssueDto {

    private ValidationCode code;

    private ValidationSeverity severity;

    private String field;

    private String message;
}


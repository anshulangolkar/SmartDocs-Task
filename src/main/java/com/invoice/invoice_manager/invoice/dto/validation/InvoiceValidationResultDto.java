package com.invoice.invoice_manager.invoice.dto.validation;


import com.invoice.invoice_manager.constants.ReviewStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class InvoiceValidationResultDto {

    private boolean valid;

    private ReviewStatus reviewStatus;

    private int errorCount;

    private int warningCount;

    @Builder.Default
    private List<ValidationIssueDto> issues = new ArrayList<>();
}

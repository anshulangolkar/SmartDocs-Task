package com.invoice.invoice_manager.invoice.service;


import com.invoice.invoice_manager.constants.ReviewStatus;
import com.invoice.invoice_manager.constants.ValidationCode;
import com.invoice.invoice_manager.constants.ValidationSeverity;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedLineItemDto;
import com.invoice.invoice_manager.invoice.dto.validation.InvoiceValidationResultDto;
import com.invoice.invoice_manager.invoice.dto.validation.ValidationIssueDto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class InvoiceValidationService {

    private static final BigDecimal MONEY_TOLERANCE =
            new BigDecimal("0.01");

    private static final Pattern GSTIN_PATTERN =
            Pattern.compile(
                    "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$"
            );

    public InvoiceValidationResultDto validate(
            ExtractedInvoiceDto invoice,
            boolean potentialDuplicate) {

        List<ValidationIssueDto> issues = new ArrayList<>();

        if (invoice == null) {
            addIssue(
                    issues,
                    ValidationCode.MISSING_VENDOR_NAME,
                    ValidationSeverity.ERROR,
                    "invoice",
                    "Invoice extraction data is missing."
            );

            return buildResult(issues);
        }

        // 1. Required field validation
        validateRequiredFields(invoice, issues);

        // 2. Currency validation
        validateCurrency(invoice.getCurrency(), issues);

        // 3. GSTIN validation
        validateGstin(invoice.getGstin(), issues);

        // 4. Date validation
        validateDates(invoice, issues);

        // 5. Monetary amount validation
        validateInvoiceAmounts(invoice, issues);

        // 6. Line item validation
        validateLineItems(invoice, issues);

        // 7. Subtotal and invoice total validation
        validateFinancialConsistency(invoice, issues);

        // 8. Duplicate detection result
        if (potentialDuplicate) {

            addIssue(
                    issues,
                    ValidationCode.POTENTIAL_DUPLICATE,
                    ValidationSeverity.WARNING,
                    "invoiceNumber",
                    "A potentially matching invoice already exists. "
                            + "Accountant verification is required."
            );
        }

        return buildResult(issues);
    }

    private void validateRequiredFields(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        if (isBlank(invoice.getVendorName())) {

            addIssue(
                    issues,
                    ValidationCode.MISSING_VENDOR_NAME,
                    ValidationSeverity.ERROR,
                    "vendorName",
                    "Vendor name is missing."
            );
        }

        if (isBlank(invoice.getInvoiceNumber())) {

            addIssue(
                    issues,
                    ValidationCode.MISSING_INVOICE_NUMBER,
                    ValidationSeverity.ERROR,
                    "invoiceNumber",
                    "Invoice number is missing."
            );
        }

        if (invoice.getInvoiceDate() == null) {

            addIssue(
                    issues,
                    ValidationCode.MISSING_INVOICE_DATE,
                    ValidationSeverity.ERROR,
                    "invoiceDate",
                    "Invoice date is missing."
            );
        }

        if (isBlank(invoice.getCurrency())) {

            addIssue(
                    issues,
                    ValidationCode.MISSING_CURRENCY,
                    ValidationSeverity.ERROR,
                    "currency",
                    "Invoice currency is missing."
            );
        }

        if (invoice.getTotalAmount() == null) {

            addIssue(
                    issues,
                    ValidationCode.MISSING_TOTAL_AMOUNT,
                    ValidationSeverity.ERROR,
                    "totalAmount",
                    "Invoice total amount is missing."
            );
        }
    }

    private void validateCurrency(
            String currency,
            List<ValidationIssueDto> issues) {

        if (isBlank(currency)) {
            return;
        }

        String normalizedCurrency =
                currency.trim().toUpperCase(Locale.ROOT);

        try {

            if (!normalizedCurrency.matches("^[A-Z]{3}$")) {
                throw new IllegalArgumentException(
                        "Invalid currency format"
                );
            }

            Currency.getInstance(normalizedCurrency);

        } catch (IllegalArgumentException exception) {

            addIssue(
                    issues,
                    ValidationCode.INVALID_CURRENCY,
                    ValidationSeverity.ERROR,
                    "currency",
                    "Currency code is invalid or unsupported: "
                            + currency
            );
        }
    }

    private void validateGstin(
            String gstin,
            List<ValidationIssueDto> issues) {

        // GSTIN is optional.
        if (isBlank(gstin)) {
            return;
        }

        String normalizedGstin =
                gstin.trim().toUpperCase(Locale.ROOT);

        if (!GSTIN_PATTERN.matcher(normalizedGstin).matches()) {

            addIssue(
                    issues,
                    ValidationCode.INVALID_GSTIN,
                    ValidationSeverity.WARNING,
                    "gstin",
                    "GSTIN format appears invalid."
            );
        }
    }

    private void validateDates(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        LocalDate invoiceDate = invoice.getInvoiceDate();

        LocalDate dueDate = invoice.getDueDate();

        if (invoiceDate != null &&
                dueDate != null &&
                dueDate.isBefore(invoiceDate)) {

            addIssue(
                    issues,
                    ValidationCode.DUE_DATE_BEFORE_INVOICE_DATE,
                    ValidationSeverity.WARNING,
                    "dueDate",
                    "Due date is earlier than the invoice date."
            );
        }
    }

    private void validateInvoiceAmounts(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        validateNonNegative(
                invoice.getSubtotal(),
                "subtotal",
                issues
        );

        validateNonNegative(
                invoice.getTaxAmount(),
                "taxAmount",
                issues
        );

        validateNonNegative(
                invoice.getTotalAmount(),
                "totalAmount",
                issues
        );
    }

    private void validateNonNegative(
            BigDecimal amount,
            String field,
            List<ValidationIssueDto> issues) {

        if (amount != null &&
                amount.compareTo(BigDecimal.ZERO) < 0) {

            addIssue(
                    issues,
                    ValidationCode.NEGATIVE_INVOICE_AMOUNT,
                    ValidationSeverity.ERROR,
                    field,
                    field + " cannot be negative."
            );
        }
    }

    private void validateLineItems(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        List<ExtractedLineItemDto> lineItems =
                invoice.getLineItems();

        if (lineItems == null || lineItems.isEmpty()) {

            addIssue(
                    issues,
                    ValidationCode.MISSING_LINE_ITEMS,
                    ValidationSeverity.WARNING,
                    "lineItems",
                    "No invoice line items were extracted."
            );

            return;
        }

        for (int index = 0; index < lineItems.size(); index++) {

            ExtractedLineItemDto item = lineItems.get(index);

            if (item == null) {
                continue;
            }

            String fieldPrefix = "lineItems[" + index + "]";

            validateLineItemQuantity(
                    item.getQuantity(),
                    fieldPrefix,
                    issues
            );

            validateLineItemPrice(
                    item.getUnitPrice(),
                    fieldPrefix,
                    issues
            );

            validateLineItemTotal(
                    item,
                    fieldPrefix,
                    issues
            );
        }
    }

    private void validateLineItemQuantity(
            BigDecimal quantity,
            String fieldPrefix,
            List<ValidationIssueDto> issues) {

        if (quantity != null &&
                quantity.compareTo(BigDecimal.ZERO) < 0) {

            addIssue(
                    issues,
                    ValidationCode.NEGATIVE_LINE_ITEM_QUANTITY,
                    ValidationSeverity.WARNING,
                    fieldPrefix + ".quantity",
                    "Line item quantity cannot be negative."
            );
        }
    }

    private void validateLineItemPrice(
            BigDecimal unitPrice,
            String fieldPrefix,
            List<ValidationIssueDto> issues) {

        if (unitPrice != null &&
                unitPrice.compareTo(BigDecimal.ZERO) < 0) {

            addIssue(
                    issues,
                    ValidationCode.NEGATIVE_LINE_ITEM_PRICE,
                    ValidationSeverity.WARNING,
                    fieldPrefix + ".unitPrice",
                    "Line item unit price cannot be negative."
            );
        }
    }

    private void validateLineItemTotal(
            ExtractedLineItemDto item,
            String fieldPrefix,
            List<ValidationIssueDto> issues) {

        BigDecimal quantity = item.getQuantity();

        BigDecimal unitPrice = item.getUnitPrice();

        BigDecimal total = item.getTotal();

        // Cannot validate if any value is unavailable.
        if (quantity == null ||
                unitPrice == null ||
                total == null) {
            return;
        }

        BigDecimal calculatedTotal =
                quantity.multiply(unitPrice)
                        .setScale(2, RoundingMode.HALF_UP);

        if (!isAmountEqual(calculatedTotal, total)) {

            addIssue(
                    issues,
                    ValidationCode.LINE_ITEM_TOTAL_MISMATCH,
                    ValidationSeverity.WARNING,
                    fieldPrefix + ".total",
                    "Line item total does not match "
                            + "quantity multiplied by unit price."
            );
        }
    }

    private void validateFinancialConsistency(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        validateSubtotal(invoice, issues);

        validateInvoiceTotal(invoice, issues);
    }

    private void validateSubtotal(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        BigDecimal subtotal = invoice.getSubtotal();

        List<ExtractedLineItemDto> lineItems =
                invoice.getLineItems();

        if (subtotal == null ||
                lineItems == null ||
                lineItems.isEmpty()) {
            return;
        }

        // Only compare when every line item has a total.
        boolean allTotalsAvailable = lineItems.stream()
                .allMatch(item ->
                        item != null && item.getTotal() != null
                );

        if (!allTotalsAvailable) {
            return;
        }

        BigDecimal calculatedSubtotal =
                lineItems.stream()
                        .map(ExtractedLineItemDto::getTotal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (!isAmountEqual(calculatedSubtotal, subtotal)) {

            addIssue(
                    issues,
                    ValidationCode.SUBTOTAL_MISMATCH,
                    ValidationSeverity.WARNING,
                    "subtotal",
                    "Subtotal does not match the sum of line item totals."
            );
        }
    }

    private void validateInvoiceTotal(
            ExtractedInvoiceDto invoice,
            List<ValidationIssueDto> issues) {

        BigDecimal subtotal = invoice.getSubtotal();

        BigDecimal taxAmount = invoice.getTaxAmount();

        BigDecimal totalAmount = invoice.getTotalAmount();

        // Only validate when all three values are available.
        if (subtotal == null ||
                taxAmount == null ||
                totalAmount == null) {
            return;
        }

        BigDecimal calculatedTotal =
                subtotal.add(taxAmount);

        if (!isAmountEqual(calculatedTotal, totalAmount)) {

            addIssue(
                    issues,
                    ValidationCode.INVOICE_TOTAL_MISMATCH,
                    ValidationSeverity.WARNING,
                    "totalAmount",
                    "Invoice total does not match subtotal plus tax amount."
            );
        }
    }

    private boolean isAmountEqual(
            BigDecimal first,
            BigDecimal second) {

        return first.subtract(second)
                .abs()
                .compareTo(MONEY_TOLERANCE) <= 0;
    }

    private boolean isBlank(String value) {

        return value == null || value.isBlank();
    }

    private void addIssue(
            List<ValidationIssueDto> issues,
            ValidationCode code,
            ValidationSeverity severity,
            String field,
            String message) {

        issues.add(
                ValidationIssueDto.builder()
                        .code(code)
                        .severity(severity)
                        .field(field)
                        .message(message)
                        .build()
        );
    }

    private InvoiceValidationResultDto buildResult(
            List<ValidationIssueDto> issues) {

        int errorCount = (int) issues.stream()
                .filter(issue ->
                        issue.getSeverity() == ValidationSeverity.ERROR
                )
                .count();

        int warningCount = (int) issues.stream()
                .filter(issue ->
                        issue.getSeverity() == ValidationSeverity.WARNING
                )
                .count();

        boolean valid = errorCount == 0;

        ReviewStatus reviewStatus =
                issues.isEmpty()
                        ? ReviewStatus.READY_FOR_REVIEW
                        : ReviewStatus.NEEDS_REVIEW;

        return InvoiceValidationResultDto.builder()
                .valid(valid)
                .reviewStatus(reviewStatus)
                .errorCount(errorCount)
                .warningCount(warningCount)
                .issues(issues)
                .build();
    }
}

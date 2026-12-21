package com.invoice.invoice_manager.invoice.util;

import java.util.Locale;

public final class InvoiceNumberUtil {

    private InvoiceNumberUtil() {
    }

    public static String normalize(String invoiceNumber) {

        if (invoiceNumber == null || invoiceNumber.isBlank()) {
            return null;
        }

        return invoiceNumber
                .trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }
}
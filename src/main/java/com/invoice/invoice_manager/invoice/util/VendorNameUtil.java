package com.invoice.invoice_manager.invoice.util;


import java.util.Locale;

public final class VendorNameUtil {

    private VendorNameUtil() {
    }

    public static String normalize(String vendorName) {

        if (vendorName == null || vendorName.isBlank()) {
            return null;
        }

        return vendorName.trim()
                .replaceAll("\\s+", " ")
                .toUpperCase(Locale.ROOT);
    }
}


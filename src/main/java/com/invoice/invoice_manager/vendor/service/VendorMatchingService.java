package com.invoice.invoice_manager.vendor.service;

import com.invoice.invoice_manager.vendor.dto.VendorMatchDto;

public interface VendorMatchingService {

    VendorMatchDto findVendorMatch(
            String vendorName,
            String gstin
    );

}

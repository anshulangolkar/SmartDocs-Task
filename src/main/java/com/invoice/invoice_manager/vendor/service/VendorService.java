package com.invoice.invoice_manager.vendor.service;

import com.invoice.invoice_manager.vendor.dto.VendorResponseDto;

import java.util.List;

public interface VendorService {

    List<VendorResponseDto> getAllVendors();

}

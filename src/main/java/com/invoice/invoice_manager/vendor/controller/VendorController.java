package com.invoice.invoice_manager.vendor.controller;

import com.invoice.invoice_manager.vendor.dto.VendorResponseDto;
import com.invoice.invoice_manager.vendor.service.VendorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/vendors")
@RequiredArgsConstructor
public class VendorController {

    private final VendorService vendorService;

    @GetMapping
    public ResponseEntity<List<VendorResponseDto>> getAllVendors() {

        return ResponseEntity.ok(
                vendorService.getAllVendors()
        );
    }
}
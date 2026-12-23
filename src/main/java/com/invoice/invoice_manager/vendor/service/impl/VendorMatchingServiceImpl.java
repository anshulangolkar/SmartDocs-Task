package com.invoice.invoice_manager.vendor.service.impl;

import com.invoice.invoice_manager.constants.VendorMatchType;
import com.invoice.invoice_manager.vendor.dto.VendorMatchDto;
import com.invoice.invoice_manager.vendor.dto.VendorResponseDto;
import com.invoice.invoice_manager.vendor.entity.Vendor;
import com.invoice.invoice_manager.vendor.repository.VendorRepository;
import com.invoice.invoice_manager.vendor.service.VendorMatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VendorMatchingServiceImpl implements VendorMatchingService {

    private final VendorRepository vendorRepository;

    private static final Pattern GSTIN_PATTERN = Pattern.compile(
            "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$"
    );

    @Override
    public VendorMatchDto findVendorMatch(
            String vendorName,
            String gstin) {

        // 1. Normalize GSTIN.
        String normalizedGstin = normalizeGstin(gstin);

        // 2. If GSTIN is available, GSTIN matching takes priority.
        if (normalizedGstin != null) {

            // Do not match an invalid GSTIN.
            if (!GSTIN_PATTERN.matcher(normalizedGstin).matches()) {
                return VendorMatchDto.builder()
                        .matchType(VendorMatchType.INVALID_GSTIN.toString())
                        .matchFound(false)
                        .matchedVendor(null)
                        .canCreateNew(false)
                        .build();
            }

            Optional<Vendor> existingVendor =
                    vendorRepository.findVendorByGstinEqualsIgnoreCase(
                            normalizedGstin
                    );

            if (existingVendor.isPresent()) {
                return buildMatch(
                        VendorMatchType.GSTIN_MATCH,
                        existingVendor.get()
                );
            }

            // GSTIN exists but no matching vendor was found.
            // Do not fall back to name matching.
            return buildNoMatch();
        }

        // 3. GSTIN is absent. Try matching by vendor name.
        if (vendorName != null && !vendorName.isBlank()) {

            Optional<Vendor> existingVendor =
                    vendorRepository.findVendorByRegisteredNameEqualsIgnoreCase(
                            vendorName.trim()
                    );

            if (existingVendor.isPresent()) {
                return buildMatch(
                        VendorMatchType.NAME_MATCH,
                        existingVendor.get()
                );
            }
        }

        // 4. No matching vendor found.
        return buildNoMatch();
    }

    private String normalizeGstin(String gstin) {

        if (gstin == null || gstin.isBlank()) {
            return null;
        }

        return gstin.trim().toUpperCase(Locale.ROOT);
    }

    private VendorMatchDto buildMatch(
            VendorMatchType matchType,
            Vendor vendor) {

        return VendorMatchDto.builder()
                .matchType(matchType.toString())
                .matchFound(true)
                .matchedVendor(mapToDto(vendor))
                .canCreateNew(true)
                .build();
    }

    private VendorMatchDto buildNoMatch() {

        return VendorMatchDto.builder()
                .matchType(VendorMatchType.NO_MATCH.toString())
                .matchFound(false)
                .matchedVendor(null)
                .canCreateNew(true)
                .build();
    }

    private VendorResponseDto mapToDto(Vendor vendor) {

        return VendorResponseDto.builder()
                .id(vendor.getId())
                .registeredName(vendor.getRegisteredName())
                .gstin(vendor.getGstin())
                .pan(vendor.getPan())
                .email(vendor.getEmail())
                .phone(vendor.getPhone())
                .address(vendor.getAddress())
                .build();
    }
}
package com.invoice.invoice_manager.vendor.service.impl;

import com.invoice.invoice_manager.vendor.dto.VendorResponseDto;
import com.invoice.invoice_manager.vendor.entity.Vendor;
import com.invoice.invoice_manager.vendor.repository.VendorRepository;
import com.invoice.invoice_manager.vendor.service.VendorService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VendorServiceImpl implements VendorService {

    private final VendorRepository vendorRepository;

    @Override
    public List<VendorResponseDto> getAllVendors() {

        return vendorRepository.findAll(Sort.by(
                        Sort.Direction.ASC,
                        "registeredName"
                ))
                .stream()
                .map(this::mapToDto)
                .toList();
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
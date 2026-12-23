package com.invoice.invoice_manager.vendor.dto;

import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VendorMatchDto {

    private String matchType;
    private boolean matchFound;
    private VendorResponseDto matchedVendor;
    private boolean canCreateNew;
}

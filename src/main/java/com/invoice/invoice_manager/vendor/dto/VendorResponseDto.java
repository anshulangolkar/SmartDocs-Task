package com.invoice.invoice_manager.vendor.dto;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VendorResponseDto {

    private UUID id;
    private String registeredName;
    private String gstin;
    private String pan;
    private String email;
    private String phone;
    private String address;
}

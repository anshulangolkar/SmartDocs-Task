package com.invoice.invoice_manager.vendor.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VendorCreateRequestDto {

    @NotBlank(message = "Registered vendor name is required")
    @Size(max = 255)
    private String registeredName;

    @Size(min = 15, max = 15)
    private String gstin;

    @Size(min = 10, max = 10)
    private String pan;

    @Email
    @Size(max = 255)
    private String email;

    @Size(max = 20)
    private String phone;

    private String address;
}
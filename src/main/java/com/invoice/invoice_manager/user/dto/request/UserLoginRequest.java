package com.invoice.invoice_manager.user.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserLoginRequest {

    @Email(message = "Enter a valid email")
    @NotBlank
    private String email;

    @NotBlank(message = "Enter a valid password")
    private String password;

}

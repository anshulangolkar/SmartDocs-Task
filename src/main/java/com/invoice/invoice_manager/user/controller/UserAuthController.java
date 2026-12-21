package com.invoice.invoice_manager.user.controller;

import com.invoice.invoice_manager.response.ApplicationResponse;
import com.invoice.invoice_manager.user.dto.request.UserLoginRequest;
import com.invoice.invoice_manager.user.service.UserAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class UserAuthController {

    private final UserAuthService userAuthService;

    @PostMapping("/login")
    public ResponseEntity<Boolean> login(@Valid @RequestBody UserLoginRequest request){

        Boolean details = userAuthService. login(request);

        Boolean response = ApplicationResponse
                .response(HttpStatus.OK.value(),
                        "User Logged In Successfully",
                        details).getData();

        return new ResponseEntity<>(response, HttpStatus.OK);
    }

}

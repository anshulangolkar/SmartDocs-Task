package com.invoice.invoice_manager.user.service;

import com.invoice.invoice_manager.exception.AuthenticationException;
import com.invoice.invoice_manager.exception.ExceptionMessages;
import com.invoice.invoice_manager.user.dto.request.UserLoginRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserAuthService {

    private final AuthenticationManager authenticationManager;

    public Boolean login(UserLoginRequest request){

        Authentication authentication = null;

        try {

            authentication =
                    authenticationManager.authenticate(
                            new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

            UserDetails userDetails = (UserDetails) authentication.getPrincipal();

            if (userDetails == null) {
                throw new AuthenticationException(ExceptionMessages.AUTHENTICATION_EXCEPTION);
            }

        } catch (Exception e) {
            throw new AuthenticationException(ExceptionMessages.AUTHENTICATION_EXCEPTION);
        }

        return Boolean.TRUE;
    }

}

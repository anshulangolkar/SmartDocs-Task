package com.invoice.invoice_manager.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@Builder
public class ApplicationResponse<T> {

    private Integer statusCode;
    private String message;
    private T data;
    private List<ErrorResponse> errorResponses;

    public static <T> ApplicationResponse<T> response(
            Integer statusCode,
            String message,
            T data
    ) {
        return ApplicationResponse.<T>builder()
                .statusCode(statusCode)
                .message(message)
                .data(data)
                .build();
    }

    public static <T> ApplicationResponse<T> errorResponse(
            Integer statusCode,
            String message,
            List<ErrorResponse> errors
    ) {
        return ApplicationResponse.<T>builder()
                .statusCode(statusCode)
                .message(message)
                .errorResponses(errors)
                .build();
    }
}
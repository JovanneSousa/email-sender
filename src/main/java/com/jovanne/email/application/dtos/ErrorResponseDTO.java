package com.jovanne.email.application.dtos;

import java.util.List;

public record ErrorResponseDTO(
        boolean success,
        List<String> errors,
        String traceId
) {
    public static ErrorResponseDTO of(List<String> errors, String traceId) {
        return new ErrorResponseDTO(false, errors, traceId);
    }

    public static ErrorResponseDTO of(String error, String traceId) {
        return new ErrorResponseDTO(false, List.of(error), traceId);
    }
}

package com.jovanne.email.application.dtos;

public record SuccessResponseDTO<T>(
        boolean success,
        T data
) {
    public static <T> SuccessResponseDTO<T> of(T data) {
        return new SuccessResponseDTO<>(true, data);
    }
}

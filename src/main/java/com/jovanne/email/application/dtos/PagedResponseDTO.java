package com.jovanne.email.application.dtos;

import java.util.List;

public record PagedResponseDTO<T>(
        List<T> items,
        int page,
        int pageSize,
        long totalItems,
        int totalPages
) {}

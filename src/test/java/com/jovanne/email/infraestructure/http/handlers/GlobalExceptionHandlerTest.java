package com.jovanne.email.infraestructure.http.handlers;

import com.jovanne.email.application.dtos.ErrorResponseDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void shouldReturnBadRequestWithTraceIdOnIllegalArgument() {
        MDC.put("traceId", "trace-400");

        ResponseEntity<ErrorResponseDTO> response = handler.handleIllegalArgument(new IllegalArgumentException("Campo inválido"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().success()).isFalse();
        assertThat(response.getBody().errors()).containsExactly("Campo inválido");
        assertThat(response.getBody().traceId()).isEqualTo("trace-400");
    }

    @Test
    void shouldReturnInternalServerErrorWithoutLeakingInternalMessage() {
        MDC.put("traceId", "trace-500");

        ResponseEntity<ErrorResponseDTO> response = handler.handleUnexpectedException(new RuntimeException("SQL password leaked"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().success()).isFalse();
        assertThat(response.getBody().errors()).containsExactly("Ocorreu um erro interno inesperado.");
        assertThat(response.getBody().traceId()).isEqualTo("trace-500");
    }
}

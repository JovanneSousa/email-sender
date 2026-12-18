package com.jovanne.email.domain.exceptions;

public class NonRetryableEmailException extends RuntimeException {
    public NonRetryableEmailException(String message) {
        super(message);
    }

    public NonRetryableEmailException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.jovanne.email.domain.enums;

public enum EmailStatus {
    QUEUED,
    RETRYING,
    SENT,
    DELIVERED,
    BOUNCED,
    COMPLAINED,
    FAILED,
    SUPPRESSED;

    public boolean isDeliveredOrSent() {
        return this == SENT || this == DELIVERED || this == COMPLAINED;
    }
}

package com.jovanne.email.application.dtos;

import java.util.Map;

public record EmailMetricsDTO(
        long total,
        long sent,
        long delivered,
        long bounced,
        long complained,
        long failed,
        long retrying,
        long suppressed,
        double deliveryRate,
        double bounceRate,
        Map<String, Long> bySourceService,
        Map<String, Long> byProvider
) {}

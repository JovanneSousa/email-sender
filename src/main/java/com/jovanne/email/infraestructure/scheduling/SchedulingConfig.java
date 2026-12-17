package com.jovanne.email.infraestructure.scheduling;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "email.retention.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}

package com.jovanne.email.infraestructure.scheduling;

import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Slf4j
@Component
public class EmailBodyRetentionJob {

    private final IEmailMessageRepository repository;
    private final int retentionDays;
    private final Clock clock;

    @Autowired
    public EmailBodyRetentionJob(
            IEmailMessageRepository repository,
            @Value("${email.retention.days:30}") int retentionDays) {
        this(repository, retentionDays, Clock.systemUTC());
    }

    EmailBodyRetentionJob(IEmailMessageRepository repository, int retentionDays, Clock clock) {
        this.repository = repository;
        this.retentionDays = Math.max(1, retentionDays);
        this.clock = clock;
    }

    @Scheduled(cron = "${email.retention.cron:0 0 3 * * *}", zone = "UTC")
    @Transactional
    public int purgeExpiredBodies() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(retentionDays, ChronoUnit.DAYS);
        int purged = repository.purgeExpiredBodies(cutoff, now);
        log.info("Rotina de retenção LGPD concluída | retentionDays={} | cutoff={} | purgedBodies={}",
                retentionDays, cutoff, purged);
        return purged;
    }
}

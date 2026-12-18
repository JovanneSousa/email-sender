package com.jovanne.email.infraestructure.scheduling;

import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailBodyRetentionJobTest {

    @Mock
    private IEmailMessageRepository repository;

    @Test
    void shouldPurgeBodiesOlderThanConfiguredRetentionDays() {
        Instant fixedNow = Instant.parse("2026-12-17T03:00:00Z");
        Instant expectedCutoff = fixedNow.minus(30, ChronoUnit.DAYS);
        when(repository.purgeExpiredBodies(expectedCutoff, fixedNow)).thenReturn(12);

        EmailBodyRetentionJob job = new EmailBodyRetentionJob(repository, 30, Clock.fixed(fixedNow, ZoneOffset.UTC));
        int purged = job.purgeExpiredBodies();

        assertThat(purged).isEqualTo(12);
        verify(repository).purgeExpiredBodies(expectedCutoff, fixedNow);
    }
}

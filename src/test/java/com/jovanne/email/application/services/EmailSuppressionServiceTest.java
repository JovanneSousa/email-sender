package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailSuppression;
import com.jovanne.email.domain.enums.SuppressionReason;
import com.jovanne.email.domain.exceptions.ResourceNotFoundException;
import com.jovanne.email.domain.interfaces.IEmailSuppressionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailSuppressionServiceTest {

    @Mock
    private IEmailSuppressionRepository repository;

    @InjectMocks
    private EmailSuppressionService service;

    @Test
    void shouldNormalizeEmailWhenCheckingAndAddingSuppression() {
        when(repository.existsByEmail("user@example.com")).thenReturn(false);

        service.suppressIfAbsent("  USER@Example.com ", SuppressionReason.HARD_BOUNCE, "Mailbox full", "svix_1");

        ArgumentCaptor<EmailSuppression> captor = ArgumentCaptor.forClass(EmailSuppression.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("user@example.com");
        assertThat(captor.getValue().getReason()).isEqualTo(SuppressionReason.HARD_BOUNCE);
    }

    @Test
    void shouldNotDuplicateExistingSuppression() {
        when(repository.existsByEmail("blocked@example.com")).thenReturn(true);

        service.suppressIfAbsent("blocked@example.com", SuppressionReason.COMPLAINT, "Spam", "svix_2");

        verify(repository, never()).save(any());
    }

    @Test
    void shouldDistinguishHardAndSoftBounces() {
        assertThat(service.shouldSuppressBounce("hard")).isTrue();
        assertThat(service.shouldSuppressBounce("Permanent")).isTrue();
        assertThat(service.shouldSuppressBounce(null)).isTrue();
        assertThat(service.shouldSuppressBounce("   ")).isTrue();
        assertThat(service.shouldSuppressBounce("soft")).isFalse();
        assertThat(service.shouldSuppressBounce("transient_failure")).isFalse();
    }

    @Test
    void shouldRemoveExistingSuppressionAndThrowNotFoundWhenMissing() {
        UUID existingId = UUID.randomUUID();
        EmailSuppression entity = new EmailSuppression("a@b.com", SuppressionReason.HARD_BOUNCE, null, null, Instant.now());
        entity.setId(existingId);
        when(repository.findById(existingId)).thenReturn(Optional.of(entity));

        service.removeSuppression(existingId);
        verify(repository).deleteById(existingId);

        UUID missingId = UUID.randomUUID();
        when(repository.findById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.removeSuppression(missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

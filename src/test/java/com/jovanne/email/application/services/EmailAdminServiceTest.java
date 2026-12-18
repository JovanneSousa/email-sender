package com.jovanne.email.application.services;

import com.jovanne.email.application.dtos.EmailMessageDetailDTO;
import com.jovanne.email.application.dtos.EmailMessageSummaryDTO;
import com.jovanne.email.application.dtos.EmailMetricsDTO;
import com.jovanne.email.application.dtos.PagedResponseDTO;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.exceptions.BusinessRuleException;
import com.jovanne.email.domain.exceptions.ResourceNotFoundException;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import com.jovanne.email.domain.interfaces.IEmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailAdminServiceTest {

    @Mock
    private IEmailMessageRepository repository;

    @Mock
    private IEmailService emailService;

    @Mock
    private EmailSuppressionService suppressionService;

    @InjectMocks
    private EmailAdminService adminService;

    @Test
    void shouldListMessagesWithPaginationAndCappedPageSize() {
        EmailMessage msg = sampleMessage(UUID.randomUUID(), "evt-1", "fin-api", "resend", EmailStatus.DELIVERED, false);
        when(repository.findAll(any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(msg)));

        PagedResponseDTO<EmailMessageSummaryDTO> page = adminService.listMessages(
                EmailStatus.DELIVERED, null, "fin-api", null, null, null, 1, 500
        );

        assertThat(page.page()).isEqualTo(1);
        assertThat(page.pageSize()).isEqualTo(200);
        assertThat(page.totalItems()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().getFirst().eventId()).isEqualTo("evt-1");
    }

    @Test
    void shouldMaskHtmlAndTextBodyOnDetailWhenSensitiveIsTrue() {
        UUID id = UUID.randomUUID();
        EmailMessage msg = sampleMessage(id, "evt-sec", "auth-api", "resend", EmailStatus.SENT, true);
        msg.setHtmlBody("<p>Segredo</p>");
        msg.setTextBody("Segredo");
        when(repository.findById(id)).thenReturn(Optional.of(msg));
        when(repository.findEventsByMessageId(id)).thenReturn(List.of());

        EmailMessageDetailDTO detail = adminService.getMessageDetail(id);

        assertThat(detail.sensitive()).isTrue();
        assertThat(detail.htmlBody()).isNull();
        assertThat(detail.textBody()).isNull();
    }

    @Test
    void shouldThrowNotFoundWhenMessageDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminService.getMessageDetail(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldRejectResendForSensitiveEmail() {
        UUID id = UUID.randomUUID();
        EmailMessage msg = sampleMessage(id, "evt-sec", "auth-api", "resend", EmailStatus.FAILED, true);
        when(repository.findById(id)).thenReturn(Optional.of(msg));

        assertThatThrownBy(() -> adminService.resendMessage(id, "admin@empresa.com"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("sensíveis");

        verify(emailService, never()).send(any(), anyInt(), anyBoolean());
    }

    @Test
    void shouldResendNonSensitiveEmailAndRecordAuditEvent() {
        UUID id = UUID.randomUUID();
        EmailMessage msg = sampleMessage(id, "evt-ok", "fin-api", "resend", EmailStatus.FAILED, false);
        msg.setAttemptCount(2);
        when(repository.findById(id)).thenReturn(Optional.of(msg));
        when(repository.findEventsByMessageId(id)).thenReturn(List.of());

        adminService.resendMessage(id, "admin@empresa.com");

        ArgumentCaptor<EmailMessageEvent> eventCaptor = ArgumentCaptor.forClass(EmailMessageEvent.class);
        verify(repository).saveEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getEventType()).isEqualTo("RESENT_BY_ADMIN");
        assertThat(eventCaptor.getValue().getErrorMessage()).contains("admin@empresa.com");
        assertThat(eventCaptor.getValue().getAttempt()).isEqualTo(3);

        verify(emailService).send(any(EmailEvent.class), eq(3), eq(true));
    }

    @Test
    void shouldCalculateMetricsAccuratelyAndHandleEmptyDataset() {
        EmailMessage m1 = sampleMessage(UUID.randomUUID(), "e1", "fin-api", "resend", EmailStatus.DELIVERED, false);
        EmailMessage m2 = sampleMessage(UUID.randomUUID(), "e2", "fin-api", "resend", EmailStatus.BOUNCED, false);
        EmailMessage m3 = sampleMessage(UUID.randomUUID(), "e3", "auth-api", "smtp", EmailStatus.DELIVERED, true);
        EmailMessage m4 = sampleMessage(UUID.randomUUID(), "e4", "auth-api", "smtp", EmailStatus.FAILED, false);
        when(repository.findAllForMetrics(null, null, null)).thenReturn(List.of(m1, m2, m3, m4));

        EmailMetricsDTO metrics = adminService.getMetrics(null, null, null);

        assertThat(metrics.total()).isEqualTo(4);
        assertThat(metrics.delivered()).isEqualTo(2);
        assertThat(metrics.bounced()).isEqualTo(1);
        assertThat(metrics.failed()).isEqualTo(1);
        assertThat(metrics.deliveryRate()).isEqualTo(50.0);
        assertThat(metrics.bounceRate()).isEqualTo(25.0);
        assertThat(metrics.bySourceService()).containsEntry("fin-api", 2L).containsEntry("auth-api", 2L);
        assertThat(metrics.byProvider()).containsEntry("resend", 2L).containsEntry("smtp", 2L);

        when(repository.findAllForMetrics(null, null, "smart-api")).thenReturn(List.of());
        EmailMetricsDTO empty = adminService.getMetrics(null, null, "smart-api");
        assertThat(empty.total()).isZero();
        assertThat(empty.deliveryRate()).isZero();
        assertThat(empty.bounceRate()).isZero();
    }

    private static EmailMessage sampleMessage(
            UUID id, String eventId, String source, String provider, EmailStatus status, boolean sensitive) {
        EmailEvent event = new EmailEvent(
                eventId, "1.0", source, "user@example.com",
                "Assunto", "<p>Corpo</p>", "Corpo", "App", null, sensitive, Map.of()
        );
        EmailMessage msg = EmailMessage.fromEvent(event, provider, status, 1, Instant.now());
        msg.setId(id);
        return msg;
    }
}

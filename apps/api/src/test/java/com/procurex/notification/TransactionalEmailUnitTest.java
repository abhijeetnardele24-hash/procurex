package com.procurex.notification;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.service.AuthRateLimiter;
import com.procurex.notification.domain.NotificationOutbox;
import com.procurex.notification.dto.NotificationDtos.OutboxProcessResult;
import com.procurex.notification.port.NotificationDeliveryPort;
import com.procurex.notification.repository.NotificationOutboxRepository;
import com.procurex.notification.repository.NotificationRepository;
import com.procurex.notification.service.NotificationOutboxDispatcher;
import com.procurex.notification.service.NotificationService;
import com.procurex.notification.service.TransactionalEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.UUID;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class TransactionalEmailUnitTest {

    private NotificationRepository notificationRepository;
    private NotificationOutboxRepository outboxRepository;
    private NotificationDeliveryPort deliveryPort;
    private AuditService auditService;
    private NotificationService notificationService;
    private TransactionalEmailService emailService;

    @BeforeEach
    void setUp() {
        notificationRepository = mock(NotificationRepository.class);
        outboxRepository = mock(NotificationOutboxRepository.class);
        deliveryPort = mock(NotificationDeliveryPort.class);
        auditService = mock(AuditService.class);

        when(outboxRepository.save(any(NotificationOutbox.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        notificationService = new NotificationService(
                notificationRepository,
                outboxRepository,
                deliveryPort,
                auditService
        );

        emailService = new TransactionalEmailService(notificationService, "https://procurex-app.example.com");
    }

    @Test
    void sendPasswordResetEmailEnqueuesOutboxWithSecureLink() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String rawToken = "abc123def456safeToken";

        emailService.sendPasswordResetEmail(orgId, "user@example.com", userId, rawToken);

        ArgumentCaptor<NotificationOutbox> captor = ArgumentCaptor.forClass(NotificationOutbox.class);
        verify(outboxRepository).save(captor.capture());

        NotificationOutbox saved = captor.getValue();
        assertThat(saved.getOrgId()).isEqualTo(orgId);
        assertThat(saved.getRecipientEmail()).isEqualTo("user@example.com");
        assertThat(saved.getRecipientUserId()).isEqualTo(userId);
        assertThat(saved.getEventType()).isEqualTo("PASSWORD_RESET");
        assertThat(saved.getSubject()).contains("Reset Your ProcureX Password");
        assertThat(saved.getBodyText()).contains("https://procurex-app.example.com/reset-password?token=" + rawToken);
        assertThat(saved.getBodyText()).contains("expire in 15 minutes");
        assertThat(saved.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void sendUserInvitationEmailEnqueuesOutboxWithAcceptLink() {
        UUID orgId = UUID.randomUUID();
        String rawToken = "invitationToken789";

        emailService.sendUserInvitationEmail(orgId, "invitee@example.com", "Sarah", rawToken, "Procurement Administrator");

        ArgumentCaptor<NotificationOutbox> captor = ArgumentCaptor.forClass(NotificationOutbox.class);
        verify(outboxRepository).save(captor.capture());

        NotificationOutbox saved = captor.getValue();
        assertThat(saved.getRecipientEmail()).isEqualTo("invitee@example.com");
        assertThat(saved.getEventType()).isEqualTo("USER_INVITATION");
        assertThat(saved.getBodyText()).contains("Hello Sarah");
        assertThat(saved.getBodyText()).contains("https://procurex-app.example.com/accept-invitation?token=" + rawToken);
        assertThat(saved.getBodyText()).contains("valid for 7 days");
    }

    @Test
    void sendVendorInvitationEmailEnqueuesOutboxWithVendorRegisterLink() {
        UUID orgId = UUID.randomUUID();
        String rawToken = "vendorToken999";

        emailService.sendVendorInvitationEmail(orgId, "vendor@supplier.com", "Acme Supplies", rawToken, "Procurement Team");

        ArgumentCaptor<NotificationOutbox> captor = ArgumentCaptor.forClass(NotificationOutbox.class);
        verify(outboxRepository).save(captor.capture());

        NotificationOutbox saved = captor.getValue();
        assertThat(saved.getRecipientEmail()).isEqualTo("vendor@supplier.com");
        assertThat(saved.getEventType()).isEqualTo("VENDOR_INVITATION");
        assertThat(saved.getBodyText()).contains("Acme Supplies");
        assertThat(saved.getBodyText()).contains("https://procurex-app.example.com/vendor-register?token=" + rawToken);
        assertThat(saved.getBodyText()).contains("valid for 7 days");
    }

    @Test
    void sendSecurityAlertsForPasswordAndMfaChanges() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        emailService.sendPasswordChangedNotification(orgId, "security@example.com", userId);
        emailService.sendMfaStatusChangedNotification(orgId, "security@example.com", userId, "ENROLLED");

        ArgumentCaptor<NotificationOutbox> captor = ArgumentCaptor.forClass(NotificationOutbox.class);
        verify(outboxRepository, times(2)).save(captor.capture());

        NotificationOutbox pwdAlert = captor.getAllValues().get(0);
        assertThat(pwdAlert.getEventType()).isEqualTo("PASSWORD_CHANGED");
        assertThat(pwdAlert.getSubject()).contains("Password Was Changed");

        NotificationOutbox mfaAlert = captor.getAllValues().get(1);
        assertThat(mfaAlert.getEventType()).isEqualTo("MFA_STATUS_CHANGED");
        assertThat(mfaAlert.getSubject()).contains("Two-Factor Authentication ENROLLED");
    }

    @Test
    void outboxDispatcherDispatchesPendingItemsWhenEnabled() {
        NotificationService mockService = mock(NotificationService.class);
        when(mockService.processOutbox(25)).thenReturn(new OutboxProcessResult(5, 5, 0));

        NotificationOutboxDispatcher dispatcher = new NotificationOutboxDispatcher(mockService, 25, true);
        dispatcher.dispatchPendingOutbox();

        verify(mockService).processOutbox(25);
    }

    @Test
    void outboxDispatcherSkipsWhenDisabled() {
        NotificationService mockService = mock(NotificationService.class);

        NotificationOutboxDispatcher dispatcher = new NotificationOutboxDispatcher(mockService, 25, false);
        dispatcher.dispatchPendingOutbox();

        verifyNoInteractions(mockService);
    }

    @Test
    void notificationServiceSanitizeBodyTextRedactsStandaloneTokensWhilePreservingUrlQueryTokens() {
        UUID orgId = UUID.randomUUID();
        NotificationService service = new NotificationService(null, outboxRepository, null, null);
        service.queueEmail(orgId, "recipient@example.com", null, "TEST", "Subject",
                "Invited to quote. Please log in. token=SECRET_TOKEN url=https://app.io/link?token=URL_TOKEN&other=1", "{}");

        ArgumentCaptor<NotificationOutbox> captor = ArgumentCaptor.forClass(NotificationOutbox.class);
        verify(outboxRepository).save(captor.capture());

        String savedBody = captor.getValue().getBodyText();
        assertThat(savedBody).doesNotContain("SECRET_TOKEN");
        assertThat(savedBody).contains("token=[REDACTED]");
        assertThat(savedBody).contains("url=https://app.io/link?token=URL_TOKEN&other=1");
    }

    @Test
    void authRateLimiterEnforcesPasswordResetLimit() {
        AuthRateLimiter limiter = new AuthRateLimiter(50, 20);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.42");

        // First 5 attempts succeed
        for (int i = 0; i < 5; i++) {
            limiter.checkAndRecordPasswordResetAttempt(request, "target@example.com");
        }

        // 6th attempt for same account should be rate limited
        assertThatThrownBy(() -> limiter.checkAndRecordPasswordResetAttempt(request, "target@example.com"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Too many authentication attempts");
    }

    @Test
    void staleOutboxWorkerCannotFinalizeLeaseReclaimedByAnotherWorker() {
        NotificationOutbox item = new NotificationOutbox(
                UUID.randomUUID(), "recipient@example.com", null,
                "TEST", "Subject", "Body", "{}");

        when(outboxRepository.findPendingOutboxItems(any(), any())).thenReturn(List.of(item));
        when(outboxRepository.claimLeaseAtomically(eq(item.getId()), any(), any(), any())).thenReturn(1);
        when(outboxRepository.findByIdForWorkerUpdate(eq(item.getId()), any())).thenAnswer(invocation ->
                Objects.equals(item.getLeaseWorkerId(), invocation.getArgument(1))
                        ? java.util.Optional.of(item)
                        : java.util.Optional.empty());
        doAnswer(invocation -> {
            item.claimLease("replacement-worker", java.time.Duration.ofMinutes(2));
            return null;
        }).when(deliveryPort).deliver(any(), any(), any());

        OutboxProcessResult result = notificationService.processOutbox(10);

        assertThat(result.successCount()).isZero();
        assertThat(item.getStatus()).isEqualTo("PROCESSING");
        assertThat(item.getLeaseWorkerId()).isEqualTo("replacement-worker");
        verify(outboxRepository, never()).save(item);
    }
}

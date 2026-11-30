package com.procurex.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.notification.adapter.TestNotificationDeliveryAdapter;
import com.procurex.notification.domain.Notification;
import com.procurex.notification.domain.NotificationOutbox;
import com.procurex.notification.dto.NotificationDtos.*;
import com.procurex.notification.repository.NotificationOutboxRepository;
import com.procurex.notification.repository.NotificationRepository;
import com.procurex.notification.service.NotificationService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class NotificationOutboxIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationOutboxRepository outboxRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestNotificationDeliveryAdapter deliveryAdapter;

    private Organization org;
    private Department dept;
    private User adminUser;
    private User requesterUser;

    private String adminSessionId;
    private String requesterSessionId;

    @BeforeEach
    void setUp() {
        deliveryAdapter.clear();
        outboxRepository.deleteAll();
        notificationRepository.deleteAll();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_NOTIF_" + suffix, "Notif Org " + suffix, "USD"));
        dept = departmentRepository.save(new Department(org.getId(), "IT_" + suffix, "Information Tech"));

        adminUser = createUser("admin." + suffix + "@procurex.io", Set.of(Role.ADMINISTRATOR));
        adminSessionId = createSession(adminUser);

        requesterUser = createUser("req." + suffix + "@procurex.io", Set.of(Role.REQUESTER));
        requesterSessionId = createSession(requesterUser);
    }

    private User createUser(String email, Set<Role> roles) {
        User user = new User(org.getId(), email, passwordService.hashPassword("SecurePass123!"), "Test", "User");
        user.setRoles(new HashSet<>(roles));
        user.setDepartmentId(dept.getId());
        return userRepository.save(user);
    }

    private String createSession(User user) {
        String token = UUID.randomUUID().toString();
        UserSession session = new UserSession(token, user.getId(), org.getId(),
                "127.0.0.1", "JUnit-Test", Instant.now().plus(24, ChronoUnit.HOURS));
        sessionRepository.save(session);
        return token;
    }

    @Test
    @DisplayName("FR-NOT-001, FR-NOT-005: Deliver in-app notification and update read state via PUT and POST")
    void testInAppNotificationDeliveryAndRead() throws Exception {
        NotificationResponse created = notificationService.sendInAppNotification(
                org.getId(),
                requesterUser.getId(),
                "Purchase Order Issued",
                "Your requisition PO-2026-00001 has been issued to supplier.",
                "ORDER_ISSUED",
                "PURCHASE_ORDER",
                UUID.randomUUID().toString()
        );

        assertThat(created.id()).isNotNull();
        assertThat(created.isRead()).isFalse();

        // 1. Check unread count
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        // 2. Retrieve user's notifications list
        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Purchase Order Issued"))
                .andExpect(jsonPath("$.content[0].eventType").value("ORDER_ISSUED"))
                .andExpect(jsonPath("$.content[0].isRead").value(false));

        // 3. Mark notification as read via PUT (FR-NOT-005)
        mockMvc.perform(put("/api/v1/notifications/" + created.id() + "/read")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .with(csrf())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRead").value(true))
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        // 4. Verify unread count is now 0
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    @DisplayName("FR-NOT-005: Bulk mark all notifications as read")
    void testBulkMarkAllAsRead() throws Exception {
        notificationService.sendInAppNotification(org.getId(), requesterUser.getId(), "Note 1", "Msg 1", "TYPE_1", null, null);
        notificationService.sendInAppNotification(org.getId(), requesterUser.getId(), "Note 2", "Msg 2", "TYPE_2", null, null);

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(new Cookie("px_session", requesterSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));

        mockMvc.perform(post("/api/v1/notifications/mark-all-read")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedReadCount").value(2));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(new Cookie("px_session", requesterSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    @DisplayName("FR-NOT-002, FR-NOT-003, FR-NOT-004, FR-NOT-006: Outbox transactional queue, real delivery adapter, and backoff retry processing")
    void testOutboxProcessingAndBackoff() throws Exception {
        // Queue valid notification
        notificationService.queueEmail(
                org.getId(),
                "supplier@apex.com",
                null,
                "RFQ_INVITATION",
                "Procurement Invitation: RFQ-2026-0001",
                "You have been invited to quote. Please log in to ProcureX portal. token=SECRET_TOKEN",
                "{}"
        );

        // Queue invalid notification to trigger backoff
        notificationService.queueEmail(
                org.getId(),
                "invalid-email-address",
                null,
                "ORDER_FAILED",
                "Failed Notice",
                "Delivery will fail due to email format",
                "{}"
        );

        // Process outbox as Administrator via /dispatch
        mockMvc.perform(post("/api/v1/notifications/dispatch?batchSize=10")
                        .cookie(new Cookie("px_session", adminSessionId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedCount").value(2))
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.failureCount").value(1));

        // Verify delivery adapter captured the message
        assertThat(deliveryAdapter.getDeliveredMessages()).hasSize(1);
        assertThat(deliveryAdapter.getDeliveredMessages().get(0).recipientEmail()).isEqualTo("supplier@apex.com");

        // Check that body was sanitized (FR-NOT-003)
        var outboxItems = outboxRepository.findByOrgIdOrderByCreatedAtDesc(org.getId(), null);
        var successItem = outboxItems.stream().filter(o -> "SENT".equals(o.getStatus())).findFirst().orElseThrow();
        assertThat(successItem.getBodyText()).doesNotContain("SECRET_TOKEN");
        assertThat(successItem.getBodyText()).contains("token=[REDACTED]");
        assertThat(successItem.getSentAt()).isNotNull();

        // Check that failure item entered RETRYING with exponential backoff (FR-NOT-006)
        var failureItem = outboxItems.stream().filter(o -> "RETRYING".equals(o.getStatus())).findFirst().orElseThrow();
        assertThat(failureItem.getAttempts()).isEqualTo(1);
        assertThat(failureItem.getLastError()).contains("Invalid email recipient");
        assertThat(failureItem.getNextRetryAt()).isAfter(Instant.now());

        // Verify outbox listing endpoint (FR-NOT-004)
        mockMvc.perform(get("/api/v1/notifications/outbox")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Test permanent failure after max retries
        failureItem.recordFailure("Second failure");
        failureItem.recordFailure("Third failure");
        failureItem.recordFailure("Fourth failure");
        failureItem.recordFailure("Fifth failure - permanent");
        outboxRepository.save(failureItem);

        assertThat(failureItem.getStatus()).isEqualTo("FAILED_PERMANENT");
    }

    @Test
    @DisplayName("Negative Authorization: Requester cannot trigger outbox background flush")
    void testRequesterForbiddenFromFlushingOutbox() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/outbox/process")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-NOT-006: A stale worker cannot finalize a lease reclaimed by another worker")
    void staleWorkerCannotFinalizeReclaimedLease() {
        NotificationOutbox item = outboxRepository.save(new NotificationOutbox(
                org.getId(), "supplier@apex.com", null,
                "LEASE_FENCE_TEST", "Lease fence", "Body", "{}"));
        Instant now = Instant.now();

        assertThat(outboxRepository.claimLeaseAtomically(
                item.getId(), "worker-a", now, now.plusSeconds(120))).isEqualTo(1);
        jdbcTemplate.update(
                "UPDATE notification_outbox SET lease_expires_at = ? WHERE id = ?",
                java.sql.Timestamp.from(now.minusSeconds(1)), item.getId());
        assertThat(outboxRepository.claimLeaseAtomically(
                item.getId(), "worker-b", now, now.plusSeconds(120))).isEqualTo(1);

        assertThat(notificationService.recordItemSuccess(item.getId(), "worker-a")).isFalse();
        NotificationOutbox stillOwnedByB = outboxRepository.findById(item.getId()).orElseThrow();
        assertThat(stillOwnedByB.getStatus()).isEqualTo("PROCESSING");
        assertThat(stillOwnedByB.getLeaseWorkerId()).isEqualTo("worker-b");

        assertThat(notificationService.recordItemSuccess(item.getId(), "worker-b")).isTrue();
        NotificationOutbox sent = outboxRepository.findById(item.getId()).orElseThrow();
        assertThat(sent.getStatus()).isEqualTo("SENT");
        assertThat(sent.getLeaseWorkerId()).isNull();
    }
}

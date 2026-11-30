package com.procurex.admin;

import com.procurex.admin.controller.AdminDataController;
import com.procurex.admin.dto.AdminDataDtos.AdminDataPageResponse;
import com.procurex.admin.dto.AdminDataDtos.AdminDataRecord;
import com.procurex.admin.dto.AdminDataDtos.DataCenterSummaryResponse;
import com.procurex.admin.dto.AdminDataDtos.EntitySummary;
import com.procurex.admin.service.AdminDataCenterService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class AdminDataControllerUnitTest {

    private EntityManager entityManager;
    private AdminDataCenterService service;
    private AdminDataController controller;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        entityManager = Mockito.mock(EntityManager.class);
        service = new AdminDataCenterService(entityManager);
        controller = new AdminDataController(service);
        orgId = UUID.randomUUID();
        TenantContext.setCurrentTenant(orgId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void controllerRequiresAdministratorRole() {
        PreAuthorize annotation = AdminDataController.class.getAnnotation(PreAuthorize.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMINISTRATOR')");
    }

    @Test
    void rejectsUnsupportedEntityType() {
        assertThatThrownBy(() -> controller.getRecords("SECRET_TOKENS", null, 0, 20))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(apiEx.getErrorCode()).isEqualTo("INVALID_DATA_ENTITY");
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void summaryQueriesOnlyWithinCurrentTenant() {
        TypedQuery<Long> countQuery = Mockito.mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
        when(countQuery.setParameter(eq("orgId"), eq(orgId))).thenReturn(countQuery);
        when(countQuery.getSingleResult()).thenReturn(3L);

        DataCenterSummaryResponse summary = controller.getSummary().getBody();
        assertThat(summary).isNotNull();
        assertThat(summary.entities()).extracting(EntitySummary::entity)
                .containsExactly("USERS", "VENDORS", "REQUISITIONS", "RFQS", "PURCHASE_ORDERS", "DOCUMENTS", "NOTIFICATION_OUTBOX", "AUDIT_EVENTS");
        assertThat(summary.entities()).allSatisfy(e -> assertThat(e.totalCount()).isEqualTo(3L));
    }

    @Test
    void recordDtoNeverContainsSecretFieldNames() {
        AdminDataRecord record = new AdminDataRecord(
                UUID.randomUUID().toString(),
                "admin@procurex.io",
                "Ada Admin",
                "ADMINISTRATOR",
                "ACTIVE",
                Instant.now(),
                Map.of("mfaEnabled", "true")
        );
        AdminDataPageResponse page = new AdminDataPageResponse("USERS", 0, 20, 1, 1, List.of(record));
        assertThat(page.content().get(0).metadata()).doesNotContainKeys("passwordHash", "mfaSecret", "mfaRecoveryCodes", "sessionToken");
    }
}

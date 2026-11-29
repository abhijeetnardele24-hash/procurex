package com.procurex.config;

import com.procurex.common.bootstrap.DemoDataSeeder;
import com.procurex.common.security.ProductionSecurityStartupValidator;
import com.procurex.common.web.SpaForwardController;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.Profile;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Verifies free Render hosting, Neon external database configuration, health safety,
 * SPA route forwarding, and non-prod isolation of demo data seeding.
 */
class HostingConfigurationUnitTest {

    @Test
    void applicationYmlSupportsRenderPortAndSafeHealthProbes() throws Exception {
        Path appYml = Path.of("src/main/resources/application.yml");
        String content = Files.readString(appYml);

        assertThat(content).contains("port: ${PORT:${SERVER_PORT:8080}}");
        assertThat(content).contains("show-details: when_authorized");
        assertThat(content).contains("probes:");
        assertThat(content).contains("enabled: true");
    }

    @Test
    void demoDataSeederIsRestrictedAwayFromProdProfile() {
        Profile profile = DemoDataSeeder.class.getAnnotation(Profile.class);
        assertThat(profile).isNotNull();
        List<String> profiles = Arrays.asList(profile.value());
        assertThat(profiles).contains("dev", "demo");
        assertThat(profiles).doesNotContain("prod");
    }

    @Test
    void demoDataSeederFailsClosedIfProdProfileActive() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        DemoDataSeeder seeder = new DemoDataSeeder(
                env,
                mock(com.procurex.organization.repository.OrganizationRepository.class),
                mock(com.procurex.organization.repository.DepartmentRepository.class),
                mock(com.procurex.organization.repository.LocationRepository.class),
                mock(com.procurex.organization.repository.NumberingSequenceRepository.class),
                mock(com.procurex.identity.repository.UserRepository.class),
                mock(com.procurex.identity.repository.PasswordHistoryRepository.class),
                mock(com.procurex.identity.repository.UserSessionRepository.class),
                mock(com.procurex.identity.service.PasswordService.class),
                mock(com.procurex.catalog.repository.CategoryRepository.class),
                mock(com.procurex.catalog.repository.UnitOfMeasureRepository.class),
                mock(com.procurex.approval.repository.ApprovalRuleRepository.class),
                mock(com.procurex.approval.repository.ApprovalInstanceRepository.class),
                mock(com.procurex.approval.repository.ApprovalStepRepository.class),
                mock(com.procurex.vendor.repository.VendorRepository.class),
                mock(com.procurex.vendor.repository.VendorUserRepository.class),
                mock(com.procurex.requisition.repository.RequisitionRepository.class)
        );

        assertThatThrownBy(() -> seeder.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("strictly forbidden from executing in prod");
    }

    @Test
    void productionSecurityStartupValidatorFailsClosedOnInsecureOrMissingConfig() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        // 1. Insecure default bank key
        ProductionSecurityStartupValidator v1 = new ProductionSecurityStartupValidator(
                prodEnv,
                "dGhpcy1pcy1hLTMyLWJ5dGUtZW5jcnlwdGlvbi1rZXkhIQ==",
                "valid-mfa-encryption-key-32bytes!",
                true,
                "resend",
                "re_valid_key"
        );
        assertThatThrownBy(v1::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PROCUREX_BANK_ENCRYPTION_KEY");

        // 2. Missing MFA key
        ProductionSecurityStartupValidator v2 = new ProductionSecurityStartupValidator(
                prodEnv,
                "valid-bank-encryption-key-32bytes",
                "",
                true,
                "resend",
                "re_valid_key"
        );
        assertThatThrownBy(v2::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PROCUREX_MFA_ENCRYPTION_KEY");

        // 3. Non-secure cookies
        ProductionSecurityStartupValidator v3 = new ProductionSecurityStartupValidator(
                prodEnv,
                "valid-bank-encryption-key-32bytes",
                "dmFsaWQtcHJvZHVjdGlvbi1tZmEta2V5LTMyYnl0ZXM=",
                false,
                "resend",
                "re_valid_key"
        );
        assertThatThrownBy(v3::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SESSION_COOKIE_SECURE");

        // 4. Missing Resend API key when resend adapter active
        ProductionSecurityStartupValidator v4 = new ProductionSecurityStartupValidator(
                prodEnv,
                "valid-bank-encryption-key-32bytes",
                "dmFsaWQtcHJvZHVjdGlvbi1tZmEta2V5LTMyYnl0ZXM=",
                true,
                "resend",
                ""
        );
        assertThatThrownBy(v4::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RESEND_API_KEY");
    }

    @Test
    void productionSecurityStartupValidatorPassesInNonProdOrWithValidConfig() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        // Should not throw in non-prod even with empty configs
        ProductionSecurityStartupValidator devValidator = new ProductionSecurityStartupValidator(
                devEnv, "", "", false, "resend", ""
        );
        devValidator.validateProductionSecurity();

        // Valid prod config passes
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        ProductionSecurityStartupValidator prodValidator = new ProductionSecurityStartupValidator(
                prodEnv,
                "valid-production-bank-key-32bytes!!",
                "dmFsaWQtcHJvZHVjdGlvbi1tZmEta2V5LTMyYnl0ZXM=",
                true,
                "resend",
                "re_valid_production_api_key_12345"
        );
        prodValidator.validateProductionSecurity();
    }

    @Test
    void spaForwardControllerCoversCoreFrontendDeepRoutes() throws Exception {
        GetMapping mapping = SpaForwardController.class
                .getMethod("forwardSpaRoutes")
                .getAnnotation(GetMapping.class);
        assertThat(mapping).isNotNull();
        List<String> paths = Arrays.asList(mapping.value());
        assertThat(paths).contains(
                "/login",
                "/mfa-challenge",
                "/forgot-password",
                "/reset-password",
                "/accept-invitation",
                "/vendor-register",
                "/requisitions",
                "/rfqs",
                "/orders",
                "/approvals",
                "/vendors",
                "/catalog",
                "/organization",
                "/audit",
                "/reports"
        );
    }

    @Test
    void renderBlueprintUsesExternalNeonDbAndExternalizedSecrets() throws Exception {
        Path repoRoot = Path.of("../..").normalize();
        String renderYaml = Files.readString(repoRoot.resolve("render.yaml"));
        assertThat(renderYaml).doesNotContain("databases:");
        assertThat(renderYaml).doesNotContain("fromDatabase:");
        assertThat(renderYaml).contains("DATABASE_URL");
        assertThat(renderYaml).contains("sync: false");
        assertThat(renderYaml).contains("healthCheckPath: /actuator/health/readiness");
    }
}

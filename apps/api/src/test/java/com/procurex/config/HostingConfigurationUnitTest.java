package com.procurex.config;

import com.procurex.common.bootstrap.DemoDataSeeder;
import com.procurex.common.web.SpaForwardController;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;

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
        assertThat(profiles).containsExactly("dev");
        assertThat(profiles).doesNotContain("prod");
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

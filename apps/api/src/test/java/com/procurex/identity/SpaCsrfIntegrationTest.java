package com.procurex.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.identity.service.SessionService;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.OrganizationRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class SpaCsrfIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordService passwordService;

    @Test
    void allowsTheSpaTenantHeaderDuringCorsPreflight() throws Exception {
        mockMvc.perform(options("/api/v1/requisitions/example")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "content-type,x-xsrf-token,x-organization-id"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Headers",
                        org.hamcrest.Matchers.containsString("x-organization-id")));
    }

    @Test
    void acceptsTheRawCookieCsrfTokenSentByTheSpaHeader() throws Exception {
        Organization organization = organizationRepository.save(new Organization(
                "CSRF_" + UUID.randomUUID().toString().substring(0, 8),
                "CSRF Test Organization",
                "USD"
        ));
        String password = "SecurePassword2026!";
        User user = new User(
                organization.getId(),
                "csrf." + UUID.randomUUID().toString().substring(0, 8) + "@procurex.test",
                passwordService.hashPassword(password),
                "Casey",
                "Requester"
        );
        user.setRoles(Set.of(Role.REQUESTER));
        user = userRepository.save(user);

        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        MockHttpServletRequest csrfRequest = new MockHttpServletRequest();
        MockHttpServletResponse csrfResponse = new MockHttpServletResponse();
        CsrfToken csrfToken = csrfRepository.generateToken(csrfRequest);
        csrfRepository.saveToken(csrfToken, csrfRequest, csrfResponse);
        Cookie csrfCookie = csrfResponse.getCookie("XSRF-TOKEN");
        assertThat(csrfCookie).isNotNull();

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(csrfCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", user.getEmail(),
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        Cookie sessionCookie = login.getResponse().getCookie(SessionService.SESSION_COOKIE_NAME);
        assertThat(sessionCookie).isNotNull();

        String calculationBody = objectMapper.writeValueAsString(Map.of(
                "lines", new Object[]{Map.of(
                        "lineNumber", 1,
                        "quantity", 1,
                        "estimatedUnitPrice", 10
                )}
        ));

        MvcResult mutation = mockMvc.perform(post("/api/v1/requisitions/calculate-totals")
                        .cookie(sessionCookie, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(calculationBody))
                .andExpect(status().isOk())
                .andReturn();

        Cookie refreshedCsrfCookie = java.util.Arrays.stream(mutation.getResponse().getCookies())
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .filter(cookie -> !cookie.getValue().isBlank())
                .findFirst()
                .orElse(null);
        assertThat(refreshedCsrfCookie)
                .as("an authenticated API call must refresh the SPA's CSRF cookie")
                .isNotNull();
        assertThat(refreshedCsrfCookie.getValue()).isNotBlank();
        assertThat(refreshedCsrfCookie.getMaxAge()).isNotZero();

        mockMvc.perform(post("/api/v1/requisitions/calculate-totals")
                        .cookie(sessionCookie, refreshedCsrfCookie)
                        .header("X-XSRF-TOKEN", refreshedCsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(calculationBody))
                .andExpect(status().isOk());
    }
}

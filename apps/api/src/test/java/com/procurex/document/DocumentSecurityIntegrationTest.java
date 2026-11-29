package com.procurex.document;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.document.adapter.TestMalwareScanningAdapter;
import com.procurex.document.domain.Document;
import com.procurex.document.domain.DocumentVersion;
import com.procurex.document.repository.DocumentRepository;
import com.procurex.document.repository.DocumentVersionRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class DocumentSecurityIntegrationTest {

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
    private RequisitionRepository requisitionRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentVersionRepository versionRepository;

    @Autowired
    private TestMalwareScanningAdapter malwareScanner;

    private Organization testOrg;
    private Department testDept;
    private User testUser;
    private Requisition testRequisition;
    private String sessionToken;

    @AfterEach
    void tearDown() {
        malwareScanner.reset();
    }

    @BeforeEach
    void setUp() {
        malwareScanner.reset();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("DOC-ORG-" + suffix, "Document Corp " + suffix, "USD"));
        testDept = departmentRepository.save(new Department(testOrg.getId(), "IT", "DEP-IT-" + suffix));

        testUser = new User(testOrg.getId(), "doc." + suffix + "@acme.com", passwordService.hashPassword("DocPass123!@#"), "Donald", "DocOfficer");
        testUser.setRoles(Set.of(Role.REQUESTER));
        testUser.setDepartmentId(testDept.getId());
        testUser.setStatus("ACTIVE");
        testUser = userRepository.save(testUser);

        testRequisition = new Requisition(
                testOrg.getId(),
                "REQ-" + suffix,
                "Document Security Test Requisition",
                testUser.getId(),
                testDept.getId(),
                null,
                LocalDate.now().plusDays(10),
                "Standard operational requisition for attachment verification",
                "USD"
        );
        testRequisition = requisitionRepository.save(testRequisition);

        sessionToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(sessionToken, testUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));
    }

    private byte[] createValidPdfBytes(String text) {
        String content = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n% " + text + "\n%%EOF";
        return content.getBytes();
    }

    private byte[] createValidPngBytes() {
        return new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52 };
    }

    @Test
    @DisplayName("FR-DOC-001, FR-DOC-002: Upload valid PDF with magic-byte detection and separate metadata")
    void testUploadValidDocument() throws Exception {
        byte[] pdfContent = createValidPdfBytes("ProcureX Statement of Work");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "StatementOfWork.pdf",
                "application/pdf",
                pdfContent
        );

        String responseStr = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalFileName").value("StatementOfWork.pdf"))
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.currentVersion").value(1))
                .andExpect(jsonPath("$.checksumSha256").isNotEmpty())
                .andExpect(jsonPath("$.fileSizeBytes").value(pdfContent.length))
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(responseStr).get("id").asText());

        Document doc = documentRepository.findById(docId).orElseThrow();
        assertThat(doc.getOrganizationId()).isEqualTo(testOrg.getId());
        assertThat(doc.getEntityType()).isEqualTo("REQUISITION");
        assertThat(doc.getEntityId()).isEqualTo(testRequisition.getId());
        assertThat(doc.getFileSizeBytes()).isEqualTo(pdfContent.length);

        List<DocumentVersion> versions = versionRepository.findByDocumentIdOrderByVersionNumberDesc(docId);
        assertThat(versions).hasSize(1);
        assertThat(versions.get(0).getVersionNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("FR-DOC-001: Reject executable disguised as PDF (magic byte inspection)")
    void testRejectDisguisedExecutable() throws Exception {
        byte[] mzExeBytes = new byte[] { 0x4D, 0x5A, (byte) 0x90, 0x00, 0x03, 0x00, 0x00, 0x00, 0x04, 0x00 };

        MockMultipartFile maliciousFile = new MockMultipartFile(
                "file",
                "Invoice.pdf",
                "application/pdf",
                mzExeBytes
        );

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(maliciousFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Executable files (MZ header) are strictly prohibited"));
    }

    @Test
    @DisplayName("FR-DOC-001: Reject prohibited file extension (.exe, .sh, .bat)")
    void testRejectProhibitedExtensions() throws Exception {
        byte[] content = "echo malicious payload".getBytes();

        MockMultipartFile scriptFile = new MockMultipartFile(
                "file",
                "deploy.sh",
                "text/x-shellscript",
                content
        );

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(scriptFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Prohibited file extension: .sh"));
    }

    @Test
    @DisplayName("FR-DOC-001: Reject file exceeding 10MB limit")
    void testRejectOversizedFile() throws Exception {
        byte[] oversized = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(createValidPdfBytes("Oversized"), 0, oversized, 0, 16);

        MockMultipartFile bigFile = new MockMultipartFile(
                "file",
                "LargeCatalog.pdf",
                "application/pdf",
                oversized
        );

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(bigFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.message").value("File size (10485761 bytes) exceeds 10MB limit"));
    }

    @Test
    @DisplayName("FR-DOC-003, FR-DOC-005: Download file with anti-executable headers and short-lived tokens")
    void testDownloadTokenAndAntiExecutableHeaders() throws Exception {
        byte[] pdfContent = createValidPdfBytes("Security Policy Agreement");
        MockMultipartFile file = new MockMultipartFile("file", "Policy.pdf", "application/pdf", pdfContent);

        String createRes = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(createRes).get("id").asText());

        // 1. Direct authenticated download with anti-executable headers (FR-DOC-005)
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download")
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment; filename=\"Policy.pdf\"")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-transform, max-age=300"));

        // 2. Generate short-lived download token (FR-DOC-003)
        String tokenRes = mockMvc.perform(post("/api/v1/documents/" + docId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.downloadUrl").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(tokenRes).get("token").asText();

        // 3. Download using token without session cookie
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download?token=" + token))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        // 4. Token is consumed / single-use: subsequent attempt is rejected
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download?token=" + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Download token has expired or is invalid"));
    }

    @Test
    @DisplayName("FR-DOC-006: Document replacement retains historical version history")
    void testDocumentReplacementAndVersionHistory() throws Exception {
        byte[] v1Content = createValidPdfBytes("Version 1 Initial Specification");
        MockMultipartFile v1File = new MockMultipartFile("file", "Specification.pdf", "application/pdf", v1Content);

        String createRes = mockMvc.perform(multipart("/api/v1/documents")
                        .file(v1File)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(createRes).get("id").asText());

        // Replace document with Version 2 (FR-DOC-006)
        byte[] v2Content = createValidPdfBytes("Version 2 Updated Requirements");
        MockMultipartFile v2File = new MockMultipartFile("file", "Specification_v2.pdf", "application/pdf", v2Content);

        mockMvc.perform(multipart("/api/v1/documents/" + docId + "/replace")
                        .file(v2File)
                        .param("changeSummary", "Updated hardware specifications per feedback")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2))
                .andExpect(jsonPath("$.originalFileName").value("Specification_v2.pdf"));

        // Query document detail with full version history
        String detailRes = mockMvc.perform(get("/api/v1/documents/" + docId)
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document.currentVersion").value(2))
                .andExpect(jsonPath("$.versions").isArray())
                .andReturn().getResponse().getContentAsString();

        JsonNode detailNode = objectMapper.readTree(detailRes);
        assertThat(detailNode.get("versions").size()).isEqualTo(2);
        assertThat(detailNode.get("versions").get(0).get("versionNumber").asInt()).isEqualTo(2);
        assertThat(detailNode.get("versions").get(1).get("versionNumber").asInt()).isEqualTo(1);

        // Soft delete document (FR-DOC-006, FR-ADM-003)
        mockMvc.perform(delete("/api/v1/documents/" + docId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isNoContent());

        // Inactive document cannot be downloaded
        mockMvc.perform(post("/api/v1/documents/" + docId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cannot download deleted document"));
    }

    @Test
    @DisplayName("FR-DOC-004: Anti-malware scan quarantine boundary blocks infected files and releases clean ones")
    void testMalwareScanningQuarantineBoundary() throws Exception {
        // 1. Upload infected file containing EICAR test string
        byte[] infectedContent = ("%PDF-1.4\n% X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*\n%%EOF").getBytes();
        MockMultipartFile infectedFile = new MockMultipartFile("file", "InfectedProposal.pdf", "application/pdf", infectedContent);

        String createInfectedRes = mockMvc.perform(multipart("/api/v1/documents")
                        .file(infectedFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID infectedDocId = UUID.fromString(objectMapper.readTree(createInfectedRes).get("id").asText());

        // 2. Scan infected document -> status should be INFECTED
        mockMvc.perform(post("/api/v1/documents/" + infectedDocId + "/scan")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INFECTED"))
                .andExpect(jsonPath("$.clean").value(false));

        // 3. Attempting download token for infected document is forbidden (FR-DOC-004)
        mockMvc.perform(post("/api/v1/documents/" + infectedDocId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Document is not yet available for download (pending scan, quarantined, or infected)"));

        // 4. Upload clean file
        byte[] cleanContent = createValidPdfBytes("Clean Supplier Compliance Cert");
        MockMultipartFile cleanFile = new MockMultipartFile("file", "CleanCompliance.pdf", "application/pdf", cleanContent);

        String createCleanRes = mockMvc.perform(multipart("/api/v1/documents")
                        .file(cleanFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID cleanDocId = UUID.fromString(objectMapper.readTree(createCleanRes).get("id").asText());

        // 5. Scan clean document -> status transitions to ACTIVE
        mockMvc.perform(post("/api/v1/documents/" + cleanDocId + "/scan")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.clean").value(true));

        // 6. Download token succeeds for clean document
        mockMvc.perform(post("/api/v1/documents/" + cleanDocId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 7. Fail-closed test: scanner timeout/unreachable quarantines document and blocks download
        malwareScanner.setSimulateTimeout(true);
        mockMvc.perform(post("/api/v1/documents/" + cleanDocId + "/scan")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUARANTINED"))
                .andExpect(jsonPath("$.clean").value(false));

        mockMvc.perform(post("/api/v1/documents/" + cleanDocId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Document is not yet available for download (pending scan, quarantined, or infected)"));
    }

    @Test
    @DisplayName("FR-DOC-004: Document with PENDING_SCAN status must not be downloadable (fail-closed default)")
    void testPendingScanDocumentIsNotDownloadable() throws Exception {
        // Upload a clean file — scanner defaults to CLEAN so doc becomes ACTIVE after inline scan
        byte[] pdfContent = createValidPdfBytes("PendingScan Security Test");
        MockMultipartFile file = new MockMultipartFile("file", "PendingTest.pdf", "application/pdf", pdfContent);

        String res = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(res).get("id").asText());

        // Manually revert document to PENDING_SCAN (simulating an async scanner scenario)
        Document doc = documentRepository.findById(docId).orElseThrow();
        doc.setStatus("PENDING_SCAN");
        documentRepository.save(doc);

        // Download token MUST be blocked for PENDING_SCAN and any arbitrary non-ACTIVE status (SCAN_FAILED / UNKNOWN)
        for (String nonActive : new String[]{"PENDING_SCAN", "SCAN_FAILED", "UNKNOWN"}) {
            doc.setStatus(nonActive);
            documentRepository.save(doc);

            mockMvc.perform(post("/api/v1/documents/" + docId + "/download-token")
                            .with(csrf())
                            .cookie(new Cookie("px_session", sessionToken))
                            .header("X-Organization-Id", testOrg.getId().toString()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Document is not yet available for download (pending scan, quarantined, or infected)"));
        }

        // Token issued while ACTIVE must still be denied if document transitions to SCAN_FAILED before download
        doc.setStatus("ACTIVE");
        documentRepository.save(doc);
        String tokenRes = mockMvc.perform(post("/api/v1/documents/" + docId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String tok = objectMapper.readTree(tokenRes).get("token").asText();

        doc.setStatus("SCAN_FAILED");
        documentRepository.save(doc);
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download")
                        .param("token", tok))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-DOC-004, FR-DOC-006: replaceDocument must reject infected replacement and preserve original")
    void testReplaceDocumentRejectsInfectedReplacement() throws Exception {
        // 1. Upload and confirm clean document exists
        byte[] cleanContent = createValidPdfBytes("Original Contract");
        MockMultipartFile cleanFile = new MockMultipartFile("file", "Contract.pdf", "application/pdf", cleanContent);

        String uploadRes = mockMvc.perform(multipart("/api/v1/documents")
                        .file(cleanFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(uploadRes).get("id").asText());
        assertThat(objectMapper.readTree(uploadRes).get("status").asText()).isEqualTo("ACTIVE");

        // 2. Attempt to replace with infected content (EICAR signature)
        malwareScanner.setSimulateInfected(true);
        byte[] infectedContent = ("%PDF-1.4\n% EICAR-TEST\n%%EOF").getBytes();
        MockMultipartFile infectedFile = new MockMultipartFile("file", "InfectedContract.pdf", "application/pdf", infectedContent);

        mockMvc.perform(multipart("/api/v1/documents/" + docId + "/replace")
                        .file(infectedFile)
                        .param("changeSummary", "Updated contract")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().is(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY.value()));

        // 3. Original document must still be ACTIVE (replacement rejected)
        Document originalDoc = documentRepository.findById(docId).orElseThrow();
        assertThat(originalDoc.getStatus()).isEqualTo("ACTIVE");
        assertThat(originalDoc.getCurrentVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("FR-DOC-004: Initial upload must fail closed into QUARANTINED when scanner returns ERROR")
    void testInitialUploadScannerErrorQuarantinesFailClosed() throws Exception {
        malwareScanner.setSimulateTimeout(true);
        byte[] pdfContent = createValidPdfBytes("Scanner Error Upload");
        MockMultipartFile file = new MockMultipartFile("file", "ErrorUpload.pdf", "application/pdf", pdfContent);

        String res = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("QUARANTINED"))
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(res).get("id").asText());

        // Download token MUST be forbidden while quarantined
        mockMvc.perform(post("/api/v1/documents/" + docId + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Document is not yet available for download (pending scan, quarantined, or infected)"));
    }

    @Test
    @DisplayName("FR-DOC-004, FR-DOC-006: replaceDocument rejects scanner ERROR without overwriting metadata")
    void testReplaceDocumentScannerErrorPreservesOriginal() throws Exception {
        byte[] cleanContent = createValidPdfBytes("Original Clean Contract");
        MockMultipartFile cleanFile = new MockMultipartFile("file", "Contract.pdf", "application/pdf", cleanContent);

        String uploadRes = mockMvc.perform(multipart("/api/v1/documents")
                        .file(cleanFile)
                        .param("entityType", "REQUISITION")
                        .param("entityId", testRequisition.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID docId = UUID.fromString(objectMapper.readTree(uploadRes).get("id").asText());

        // Scanner becomes unavailable during replace
        malwareScanner.setSimulateTimeout(true);
        MockMultipartFile replacementFile = new MockMultipartFile("file", "ContractV2.pdf", "application/pdf",
                createValidPdfBytes("Replacement Contract V2"));

        mockMvc.perform(multipart("/api/v1/documents/" + docId + "/replace")
                        .file(replacementFile)
                        .param("changeSummary", "Attempted replacement during outage")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isServiceUnavailable());

        Document preservedDoc = documentRepository.findById(docId).orElseThrow();
        assertThat(preservedDoc.getStatus()).isEqualTo("ACTIVE");
        assertThat(preservedDoc.getCurrentVersion()).isEqualTo(1);
        assertThat(preservedDoc.getOriginalFileName()).isEqualTo("Contract.pdf");

        // Once scanner recovers, clean replacement succeeds and increments version
        malwareScanner.reset();
        mockMvc.perform(multipart("/api/v1/documents/" + docId + "/replace")
                        .file(replacementFile)
                        .param("changeSummary", "Clean replacement v2")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentVersion").value(2));
    }
}

package com.procurex.document;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalInstanceRepository;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.document.domain.Document;
import com.procurex.document.repository.DocumentRepository;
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
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class DocumentAuthorizationIntegrationTest {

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
    private RequisitionRepository requisitionRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private ApprovalInstanceRepository approvalInstanceRepository;

    @Autowired
    private ApprovalStepRepository approvalStepRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization org1;
    private Organization org2;
    private Department dept1;
    private User requester1;
    private User requester2;
    private User approverUser;
    private User vendorUser1;
    private User vendorUser2;
    private Vendor vendor1;
    private Vendor vendor2;

    private String req1Token;
    private String req2Token;
    private String approverToken;
    private String vendor1Token;
    private String vendor2Token;

    @BeforeEach
    void setUp() {
        String suffix1 = UUID.randomUUID().toString().substring(0, 8);
        String suffix2 = UUID.randomUUID().toString().substring(0, 8);

        org1 = organizationRepository.save(new Organization("DOC-ORG-" + suffix1, "Doc Auth Org 1", "USD"));
        org2 = organizationRepository.save(new Organization("DOC-ORG-" + suffix2, "Doc Auth Org 2", "USD"));

        dept1 = departmentRepository.save(new Department(org1.getId(), "IT", "DEP-IT-" + suffix1));

        String encodedPass = passwordService.hashPassword("Password#12345");

        requester1 = new User(org1.getId(), "req1." + suffix1 + "@doc1.io", encodedPass, "Req", "One");
        requester1.setRoles(Set.of(Role.REQUESTER));
        requester1.setDepartmentId(dept1.getId());
        requester1.setStatus("ACTIVE");
        requester1 = userRepository.save(requester1);

        requester2 = new User(org1.getId(), "req2." + suffix1 + "@doc1.io", encodedPass, "Req", "Two");
        requester2.setRoles(Set.of(Role.REQUESTER));
        requester2.setDepartmentId(dept1.getId());
        requester2.setStatus("ACTIVE");
        requester2 = userRepository.save(requester2);

        approverUser = new User(org1.getId(), "app." + suffix1 + "@doc1.io", encodedPass, "App", "One");
        approverUser.setRoles(Set.of(Role.APPROVER));
        approverUser.setDepartmentId(dept1.getId());
        approverUser.setStatus("ACTIVE");
        approverUser = userRepository.save(approverUser);

        vendor1 = vendorRepository.save(new Vendor(org1.getId(), "VND-APX-" + suffix1, "Apex Supplies " + suffix1, "Apex Supplies Legal " + suffix1, "TAX1-" + suffix1, "Contact One", "contact1@apex.com"));
        vendor2 = vendorRepository.save(new Vendor(org1.getId(), "VND-BET-" + suffix2, "Beta Global " + suffix2, "Beta Global Legal " + suffix2, "TAX2-" + suffix2, "Contact Two", "contact2@beta.com"));

        vendorUser1 = new User(org1.getId(), "vendor1." + suffix1 + "@apex.com", encodedPass, "Ven", "One");
        vendorUser1.setRoles(Set.of(Role.VENDOR_USER));
        vendorUser1.setStatus("ACTIVE");
        vendorUser1 = userRepository.save(vendorUser1);

        vendorUser2 = new User(org1.getId(), "vendor2." + suffix2 + "@beta.com", encodedPass, "Ven", "Two");
        vendorUser2.setRoles(Set.of(Role.VENDOR_USER));
        vendorUser2.setStatus("ACTIVE");
        vendorUser2 = userRepository.save(vendorUser2);

        vendorUserRepository.save(new VendorUser(vendorUser1.getId(), vendor1.getId()));
        vendorUserRepository.save(new VendorUser(vendorUser2.getId(), vendor2.getId()));

        req1Token = createSession(requester1);
        req2Token = createSession(requester2);
        approverToken = createSession(approverUser);
        vendor1Token = createSession(vendorUser1);
        vendor2Token = createSession(vendorUser2);
    }

    private String createSession(User user) {
        String token = UUID.randomUUID().toString();
        UserSession session = new UserSession(token, user.getId(), user.getOrganizationId(), "127.0.0.1", "TestAgent", Instant.now().plus(1, ChronoUnit.DAYS));
        sessionRepository.save(session);
        return token;
    }

    private byte[] createPdf(String text) {
        return ("%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n% " + text + "\n%%EOF").getBytes();
    }

    @Test
    @DisplayName("Requester can upload document to own draft requisition")
    void testRequesterUploadsToOwnDraftRequisition() throws Exception {
        Requisition req = new Requisition();
        req.setOrgId(org1.getId());
        req.setRequisitionNumber("REQ-DOC-001");
        req.setTitle("Hardware purchase");
        req.setRequesterId(requester1.getId());
        req.setDepartmentId(dept1.getId());
        req.setRequiredByDate(LocalDate.now().plusDays(10));
        req.setJustification("Need laptops");
        req.setStatus("DRAFT");
        req = requisitionRepository.save(req);

        MockMultipartFile file = new MockMultipartFile("file", "Specs.pdf", "application/pdf", createPdf("specs"));

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("entityType", "REQUISITION")
                        .param("entityId", req.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", req1Token))
                        .header("X-Organization-Id", org1.getId().toString()))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Requester denied upload to another user's requisition")
    void testRequesterDeniedUploadToOtherRequisition() throws Exception {
        Requisition req = new Requisition();
        req.setOrgId(org1.getId());
        req.setRequisitionNumber("REQ-DOC-002");
        req.setTitle("Requester 2 Hardware");
        req.setRequesterId(requester2.getId());
        req.setDepartmentId(dept1.getId());
        req.setRequiredByDate(LocalDate.now().plusDays(10));
        req.setJustification("Need laptops");
        req.setStatus("DRAFT");
        req = requisitionRepository.save(req);

        MockMultipartFile file = new MockMultipartFile("file", "Specs.pdf", "application/pdf", createPdf("specs"));

        // Requester 1 tries to upload to Requester 2's requisition
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("entityType", "REQUISITION")
                        .param("entityId", req.getId().toString())
                        .with(csrf())
                        .cookie(new Cookie("px_session", req1Token))
                        .header("X-Organization-Id", org1.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Requester denied deleting document on submitted/approved requisition")
    void testRequesterDeniedModifyingFinalizedRequisitionDocument() throws Exception {
        Requisition req = new Requisition();
        req.setOrgId(org1.getId());
        req.setRequisitionNumber("REQ-DOC-003");
        req.setTitle("Approved Order");
        req.setRequesterId(requester1.getId());
        req.setDepartmentId(dept1.getId());
        req.setRequiredByDate(LocalDate.now().plusDays(10));
        req.setJustification("Approved");
        req.setStatus("APPROVED");
        req = requisitionRepository.save(req);

        Document doc = new Document(org1.getId(), "REQUISITION", req.getId(), "contract.pdf", "contract.pdf", "application/pdf", 100, "hash", "path", requester1.getId());
        doc = documentRepository.save(doc);

        mockMvc.perform(delete("/api/v1/documents/" + doc.getId())
                        .with(csrf())
                        .cookie(new Cookie("px_session", req1Token))
                        .header("X-Organization-Id", org1.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Vendor cannot access documents of a competitor vendor")
    void testVendorDeniedCompetitorDocuments() throws Exception {
        Document doc = new Document(org1.getId(), "VENDOR", vendor2.getId(), "tax_cert.pdf", "tax_cert.pdf", "application/pdf", 100, "hash", "path", vendorUser2.getId());
        doc = documentRepository.save(doc);

        // Vendor 1 tries to get detail or download token of Vendor 2's document
        mockMvc.perform(get("/api/v1/documents/" + doc.getId())
                        .cookie(new Cookie("px_session", vendor1Token))
                        .header("X-Organization-Id", org1.getId().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/documents/" + doc.getId() + "/download-token")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1Token))
                        .header("X-Organization-Id", org1.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Cross-tenant document access returns 404 to prevent enumeration")
    void testCrossTenantDocumentAccessRejected() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User org2User = new User(org2.getId(), "user." + suffix + "@org2.com", passwordService.hashPassword("Password#12345"), "User", "Org2");
        org2User = userRepository.save(org2User);
        Document doc = new Document(org2.getId(), "REQUISITION", UUID.randomUUID(), "org2.pdf", "org2.pdf", "application/pdf", 100, "hash", "path", org2User.getId());
        doc = documentRepository.save(doc);

        mockMvc.perform(get("/api/v1/documents/" + doc.getId())
                        .cookie(new Cookie("px_session", req1Token))
                        .header("X-Organization-Id", org1.getId().toString()))
                .andExpect(status().isNotFound());
    }
}

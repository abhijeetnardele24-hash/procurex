package com.procurex.common.bootstrap;

import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalInstanceRepository;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.identity.domain.PasswordHistory;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.PasswordHistoryRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Location;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.LocationRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.domain.RequisitionLine;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Development & Demo data seeder for ProcureX.
 * Seeds exactly the five canonical demo personas and core baseline configuration.
 * Development-only credentials: Password "Demo@ProcureX2026!".
 */
@Component
@Profile("dev")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final OrganizationRepository organizationRepository;
    private final DepartmentRepository departmentRepository;
    private final LocationRepository locationRepository;
    private final NumberingSequenceRepository numberingSequenceRepository;
    private final UserRepository userRepository;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final UserSessionRepository userSessionRepository;
    private final PasswordService passwordService;
    private final CategoryRepository categoryRepository;
    private final UnitOfMeasureRepository uomRepository;
    private final ApprovalRuleRepository approvalRuleRepository;
    private final ApprovalInstanceRepository approvalInstanceRepository;
    private final ApprovalStepRepository approvalStepRepository;
    private final VendorRepository vendorRepository;
    private final VendorUserRepository vendorUserRepository;
    private final RequisitionRepository requisitionRepository;

    public DemoDataSeeder(
            OrganizationRepository organizationRepository,
            DepartmentRepository departmentRepository,
            LocationRepository locationRepository,
            NumberingSequenceRepository numberingSequenceRepository,
            UserRepository userRepository,
            PasswordHistoryRepository passwordHistoryRepository,
            UserSessionRepository userSessionRepository,
            PasswordService passwordService,
            CategoryRepository categoryRepository,
            UnitOfMeasureRepository uomRepository,
            ApprovalRuleRepository approvalRuleRepository,
            ApprovalInstanceRepository approvalInstanceRepository,
            ApprovalStepRepository approvalStepRepository,
            VendorRepository vendorRepository,
            VendorUserRepository vendorUserRepository,
            RequisitionRepository requisitionRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.departmentRepository = departmentRepository;
        this.locationRepository = locationRepository;
        this.numberingSequenceRepository = numberingSequenceRepository;
        this.userRepository = userRepository;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.userSessionRepository = userSessionRepository;
        this.passwordService = passwordService;
        this.categoryRepository = categoryRepository;
        this.uomRepository = uomRepository;
        this.approvalRuleRepository = approvalRuleRepository;
        this.approvalInstanceRepository = approvalInstanceRepository;
        this.approvalStepRepository = approvalStepRepository;
        this.vendorRepository = vendorRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.requisitionRepository = requisitionRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            cleanupAndNormalizeLegacyDemoUsers();
            log.info("Demo data already present. Cleaned up and normalized to 5 canonical demo personas.");
            return;
        }

        log.info("Seeding initial ProcureX development environment data with 5 canonical demo personas...");

        // 1. Organization
        Organization org = new Organization();
        org.setCode("APEX-CORP");
        org.setName("Apex Global Enterprise");
        org.setFiscalYearStartMonth(1);
        org.setBaseCurrency("USD");
        org.setTimeZone("America/Los_Angeles");
        org.setStatus("ACTIVE");
        org = organizationRepository.save(org);
        UUID orgId = org.getId();

        // 2. Numbering Sequences
        createSequence(orgId, "REQUISITION", "REQ", 5, 1);
        createSequence(orgId, "PURCHASE_ORDER", "PO", 5, 1);
        createSequence(orgId, "VENDOR", "VND", 6, 100);

        // 3. Departments
        Department itDept = new Department(orgId, "DEPT-IT", "Information Technology");
        itDept = departmentRepository.save(itDept);

        Department finDept = new Department(orgId, "DEPT-FIN", "Finance & Accounting");
        finDept = departmentRepository.save(finDept);

        Department procDept = new Department(orgId, "DEPT-PROC", "Global Procurement Operations");
        procDept = departmentRepository.save(procDept);

        // 4. Locations
        Location hq = new Location();
        hq.setOrganizationId(orgId);
        hq.setCode("HQ-SFO");
        hq.setName("San Francisco Headquarters");
        hq.setCountry("USA");
        locationRepository.save(hq);

        Location lon = new Location();
        lon.setOrganizationId(orgId);
        lon.setCode("HUB-LON");
        lon.setName("London Technology Hub");
        lon.setCountry("GBR");
        locationRepository.save(lon);

        // 5. Users (Exactly the 5 Permanent Demo Accounts)
        String demoPasswordHash = passwordService.hashPassword("Demo@ProcureX2026!");

        User admin = createUser(orgId, "admin@procurex.io", demoPasswordHash, "Arthur", "Administrator", itDept.getId(),
                Set.of(Role.ADMINISTRATOR));

        User requester = createUser(orgId, "requester@procurex.io", demoPasswordHash, "Rachel", "Requester", itDept.getId(),
                Set.of(Role.REQUESTER));

        User approver = createUser(orgId, "approver@procurex.io", demoPasswordHash, "Alex", "Approver", itDept.getId(),
                Set.of(Role.APPROVER));

        User manager = createUser(orgId, "manager@procurex.io", demoPasswordHash, "Margaret", "Manager", procDept.getId(),
                Set.of(Role.PROCUREMENT_MANAGER));

        User vendorUser = createUser(orgId, "vendor@apexsupplies.com", demoPasswordHash, "Victor", "Vendor", null,
                Set.of(Role.VENDOR_USER));

        // 6. Categories
        Category itCat = new Category();
        itCat.setOrgId(orgId);
        itCat.setCode("CAT-IT");
        itCat.setName("IT Hardware & Infrastructure");
        itCat.setPath("/CAT-IT");
        itCat = categoryRepository.save(itCat);

        Category laptopCat = new Category();
        laptopCat.setOrgId(orgId);
        laptopCat.setParentId(itCat.getId());
        laptopCat.setCode("SUB_LAPTOP");
        laptopCat.setName("Enterprise Laptops & Workstations");
        laptopCat.setPath("/CAT-IT/SUB_LAPTOP");
        laptopCat = categoryRepository.save(laptopCat);

        Category serverCat = new Category();
        serverCat.setOrgId(orgId);
        serverCat.setParentId(itCat.getId());
        serverCat.setCode("SUB_SERVER");
        serverCat.setName("Data Center Servers & Networking");
        serverCat.setPath("/CAT-IT/SUB_SERVER");
        serverCat = categoryRepository.save(serverCat);

        Category offCat = new Category();
        offCat.setOrgId(orgId);
        offCat.setCode("CAT-OFFICE");
        offCat.setName("Office Equipment & Facilities");
        offCat.setPath("/CAT-OFFICE");
        categoryRepository.save(offCat);

        // 7. Units of Measure
        UnitOfMeasure eaUom = new UnitOfMeasure();
        eaUom.setOrgId(orgId);
        eaUom.setCode("EA");
        eaUom.setName("Each / Unit");
        eaUom.setStatus("ACTIVE");
        eaUom = uomRepository.save(eaUom);

        UnitOfMeasure boxUom = new UnitOfMeasure();
        boxUom.setOrgId(orgId);
        boxUom.setCode("BOX");
        boxUom.setName("Standard Box");
        boxUom.setStatus("ACTIVE");
        uomRepository.save(boxUom);

        UnitOfMeasure kgUom = new UnitOfMeasure();
        kgUom.setOrgId(orgId);
        kgUom.setCode("KG");
        kgUom.setName("Kilogram");
        kgUom.setStatus("ACTIVE");
        uomRepository.save(kgUom);

        // 8. Approval Rules Matrix (Using permanent APPROVER role)
        ApprovalRule deptRule = new ApprovalRule();
        deptRule.setOrgId(orgId);
        deptRule.setName("Department Operational Review");
        deptRule.setDescription("Department level operational review for spend under $1,000");
        deptRule.setMinAmount(BigDecimal.ZERO);
        deptRule.setMaxAmount(new BigDecimal("999.99"));
        deptRule.setStepOrder(1);
        deptRule.setApproverRole("APPROVER");
        deptRule.setDueDays(2);
        deptRule.setStatus("ACTIVE");
        approvalRuleRepository.save(deptRule);

        ApprovalRule financeRule = new ApprovalRule();
        financeRule.setOrgId(orgId);
        financeRule.setName("Finance Threshold Review");
        financeRule.setDescription("Finance expenditure review for spend >= $1,000");
        financeRule.setMinAmount(new BigDecimal("1000.00"));
        financeRule.setMaxAmount(new BigDecimal("9999.99"));
        financeRule.setStepOrder(2);
        financeRule.setApproverRole("APPROVER");
        financeRule.setDueDays(3);
        financeRule.setStatus("ACTIVE");
        approvalRuleRepository.save(financeRule);

        ApprovalRule execRule = new ApprovalRule();
        execRule.setOrgId(orgId);
        execRule.setName("Executive Strategic Review");
        execRule.setDescription("Executive sign-off for strategic spend >= $10,000");
        execRule.setMinAmount(new BigDecimal("10000.00"));
        execRule.setStepOrder(3);
        execRule.setApproverRole("APPROVER");
        execRule.setDueDays(5);
        execRule.setStatus("ACTIVE");
        approvalRuleRepository.save(execRule);

        // 9. Vendor
        Vendor vendor = new Vendor(
                orgId,
                "VND-000101",
                "Apex Supplies Global",
                "Apex Supplies Global Inc.",
                "US-EIN-98-7654321",
                "Victor Vendor",
                "vendor@apexsupplies.com"
        );
        vendor.setCity("San Jose");
        vendor.setState("CA");
        vendor.setCountry("USA");
        vendor.setBusinessType("MANUFACTURER");
        vendor.setPaymentTermsDays(30);
        vendor.setStatus("APPROVED");
        vendor = vendorRepository.save(vendor);

        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));

        // 10. Sample Requisitions
        Requisition req1 = new Requisition();
        req1.setOrgId(orgId);
        req1.setRequisitionNumber("REQ-2026-00001");
        req1.setTitle("Dell XPS 16 Developer Workstations");
        req1.setRequesterId(requester.getId());
        req1.setDepartmentId(itDept.getId());
        req1.setLocationId(hq.getId());
        req1.setRequiredByDate(LocalDate.now().plusDays(14));
        req1.setJustification("Q1 Engineering onboarding hardware allocation");
        req1.setCurrency("USD");
        req1.setTotalAmount(new BigDecimal("7500.00"));
        req1.setStatus("DRAFT");
        req1.setVersion(1);

        RequisitionLine line1 = new RequisitionLine();
        line1.setRequisition(req1);
        line1.setLineNumber(1);
        line1.setCategoryId(laptopCat.getId());
        line1.setDescription("Dell XPS 16 OLED Core Ultra 9 / 64GB RAM / 2TB SSD");
        line1.setQuantity(new BigDecimal("3.00"));
        line1.setUomId(eaUom.getId());
        line1.setEstimatedUnitPrice(new BigDecimal("2500.00"));
        line1.setLineTotal(new BigDecimal("7500.00"));
        line1.setSpecifications(Map.of("color", "Platinum Silver", "os", "Ubuntu Linux 24.04 LTS"));
        req1.setLines(List.of(line1));
        requisitionRepository.save(req1);

        Requisition req2 = new Requisition();
        req2.setOrgId(orgId);
        req2.setRequisitionNumber("REQ-2026-00002");
        req2.setTitle("High-Performance GPU Cluster Nodes");
        req2.setRequesterId(requester.getId());
        req2.setDepartmentId(itDept.getId());
        req2.setLocationId(hq.getId());
        req2.setRequiredByDate(LocalDate.now().plusDays(21));
        req2.setJustification("AI Model Training infrastructure compute capacity");
        req2.setCurrency("USD");
        req2.setTotalAmount(new BigDecimal("28000.00"));
        req2.setStatus("UNDER_APPROVAL");
        req2.setVersion(1);

        RequisitionLine line2 = new RequisitionLine();
        line2.setRequisition(req2);
        line2.setLineNumber(1);
        line2.setCategoryId(serverCat.getId());
        line2.setDescription("NVIDIA H100 SXM5 80GB Compute Server Chassis");
        line2.setQuantity(new BigDecimal("1.00"));
        line2.setUomId(eaUom.getId());
        line2.setEstimatedUnitPrice(new BigDecimal("28000.00"));
        line2.setLineTotal(new BigDecimal("28000.00"));
        line2.setSpecifications(Map.of("networking", "InfiniBand 400Gbps", "formFactor", "4U Rackmount"));
        req2.setLines(List.of(line2));
        req2 = requisitionRepository.save(req2);

        // Approval workflow instance and step for req2 (immediately accessible to approver@procurex.io)
        ApprovalInstance instance2 = new ApprovalInstance(orgId, req2.getId(), req2.getVersion(), 2);
        ApprovalStep step1 = new ApprovalStep(1, "Department Operational Review", "APPROVER", approver.getId(), new BigDecimal("50000.00"), Instant.now().plus(3, ChronoUnit.DAYS));
        step1.setStatus("IN_PROGRESS");
        instance2.addStep(step1);
        ApprovalStep step2 = new ApprovalStep(2, "Executive Capital Review", "APPROVER", null, null, Instant.now().plus(5, ChronoUnit.DAYS));
        step2.setStatus("PENDING");
        instance2.addStep(step2);
        approvalInstanceRepository.save(instance2);

        log.info("Demo data seeding completed successfully! Exactly 5 canonical accounts seeded with password 'Demo@ProcureX2026!'.");
    }

    private void cleanupAndNormalizeLegacyDemoUsers() {
        Optional<User> optApprover = userRepository.findByNormalizedEmail("approver@procurex.io");
        Optional<User> optManager = userRepository.findByNormalizedEmail("manager@procurex.io");
        Optional<User> optAdmin = userRepository.findByNormalizedEmail("admin@procurex.io");
        Optional<User> optRequester = userRepository.findByNormalizedEmail("requester@procurex.io");
        Optional<User> optVendor = userRepository.findByNormalizedEmail("vendor@apexsupplies.com");

        // Normalize roles of canonical accounts
        optAdmin.ifPresent(u -> {
            u.setRoles(new HashSet<>(Set.of(Role.ADMINISTRATOR)));
            userRepository.save(u);
        });
        optRequester.ifPresent(u -> {
            u.setRoles(new HashSet<>(Set.of(Role.REQUESTER)));
            userRepository.save(u);
        });
        optApprover.ifPresent(u -> {
            u.setRoles(new HashSet<>(Set.of(Role.APPROVER)));
            userRepository.save(u);
        });
        optManager.ifPresent(u -> {
            u.setRoles(new HashSet<>(Set.of(Role.PROCUREMENT_MANAGER)));
            userRepository.save(u);
        });
        optVendor.ifPresent(u -> {
            u.setRoles(new HashSet<>(Set.of(Role.VENDOR_USER)));
            userRepository.save(u);
        });

        // Reassign and remove legacy accounts: finance@procurex.io, officer@procurex.io, auditor@procurex.io
        List<String> deprecatedEmails = List.of("officer@procurex.io", "finance@procurex.io", "auditor@procurex.io");
        for (String email : deprecatedEmails) {
            Optional<User> optLegacy = userRepository.findByNormalizedEmail(email);
            if (optLegacy.isPresent()) {
                User legacy = optLegacy.get();
                // Reassign tasks
                if ("finance@procurex.io".equals(email) && optApprover.isPresent()) {
                    reassignUserTasks(legacy.getId(), optApprover.get().getId());
                } else if ("officer@procurex.io".equals(email) && optManager.isPresent()) {
                    reassignUserTasks(legacy.getId(), optManager.get().getId());
                }
                userSessionRepository.deleteByUserId(legacy.getId());
                passwordHistoryRepository.deleteByUserId(legacy.getId());
                legacy.setStatus("DEACTIVATED");
                legacy.setEmail("retired." + legacy.getId() + "@retired.local");
                legacy.setNormalizedEmail("retired." + legacy.getId() + "@retired.local");
                legacy.setPasswordHash("$argon2id$v=19$m=65536,t=3,p=1$retired$invalidhash");
                legacy.setRoles(new HashSet<>());
                userRepository.save(legacy);
                log.info("Deactivated legacy demo persona and preserved historical references: {}", email);
            }
        }

        // Normalize all approval rules to APPROVER
        List<ApprovalRule> rules = approvalRuleRepository.findAll();
        for (ApprovalRule r : rules) {
            if (!"APPROVER".equals(r.getApproverRole()) && !"PROCUREMENT_MANAGER".equals(r.getApproverRole())) {
                r.setApproverRole("APPROVER");
                approvalRuleRepository.save(r);
            }
        }
    }

    private void reassignUserTasks(UUID fromUserId, UUID toUserId) {
        List<ApprovalStep> steps = approvalStepRepository.findAll();
        for (ApprovalStep s : steps) {
            if (fromUserId.equals(s.getAssignedUserId())) {
                s.setAssignedUserId(toUserId);
                approvalStepRepository.save(s);
            }
        }
    }

    private User createUser(UUID orgId, String email, String passwordHash, String first, String last, UUID deptId, Set<Role> roles) {
        User u = new User(orgId, email, passwordHash, first, last);
        u.setDepartmentId(deptId);
        u.setRoles(new HashSet<>(roles));
        u.setStatus("ACTIVE");
        User saved = userRepository.save(u);
        passwordHistoryRepository.save(new PasswordHistory(saved.getId(), passwordHash));
        return saved;
    }

    private void createSequence(UUID orgId, String seqType, String prefix, int digits, long initialVal) {
        NumberingSequence seq = new NumberingSequence();
        seq.setOrganizationId(orgId);
        seq.setSequenceType(seqType);
        seq.setPrefix(prefix);
        seq.setFormatPattern("{PREFIX}-{YYYY}-{SEQ:" + digits + "}");
        seq.setNextValue(initialVal);
        seq.setResetFrequency("YEARLY");
        seq.setStatus("ACTIVE");
        numberingSequenceRepository.save(seq);
    }
}

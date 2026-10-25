package com.procurex.common.bootstrap;

import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.identity.domain.PasswordHistory;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.PasswordHistoryRepository;
import com.procurex.identity.repository.UserRepository;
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
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
    private final PasswordService passwordService;
    private final CategoryRepository categoryRepository;
    private final UnitOfMeasureRepository uomRepository;
    private final ApprovalRuleRepository approvalRuleRepository;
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
            PasswordService passwordService,
            CategoryRepository categoryRepository,
            UnitOfMeasureRepository uomRepository,
            ApprovalRuleRepository approvalRuleRepository,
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
        this.passwordService = passwordService;
        this.categoryRepository = categoryRepository;
        this.uomRepository = uomRepository;
        this.approvalRuleRepository = approvalRuleRepository;
        this.vendorRepository = vendorRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.requisitionRepository = requisitionRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            log.info("Demo data already present. Skipping seeder.");
            return;
        }

        log.info("Seeding ProcureX development demo data...");

        // 1. Organization
        Organization org = new Organization();
        org.setCode("ACME-GLOBAL");
        org.setName("Acme Global Enterprises");
        org.setBaseCurrency("USD");
        org = organizationRepository.save(org);
        UUID orgId = org.getId();

        // 2. Numbering Sequences
        numberingSequenceRepository.save(new NumberingSequence(orgId, "REQUISITION", "REQ-"));
        numberingSequenceRepository.save(new NumberingSequence(orgId, "VENDOR", "VND-"));

        // 3. Departments
        Department itDept = new Department();
        itDept.setOrganizationId(orgId);
        itDept.setCode("IT");
        itDept.setName("Information Technology");
        itDept = departmentRepository.save(itDept);

        Department finDept = new Department();
        finDept.setOrganizationId(orgId);
        finDept.setCode("FIN");
        finDept.setName("Finance & Accounting");
        finDept = departmentRepository.save(finDept);

        Department procDept = new Department();
        procDept.setOrganizationId(orgId);
        procDept.setCode("PROC");
        procDept.setName("Global Procurement");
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

        // 5. Users
        String demoPasswordHash = passwordService.hashPassword("Demo@ProcureX2026!");

        User admin = createUser(orgId, "admin@procurex.io", demoPasswordHash, "Arthur", "Admin", itDept.getId(),
                Set.of(Role.ADMINISTRATOR, Role.ORG_ADMIN));

        User manager = createUser(orgId, "manager@procurex.io", demoPasswordHash, "Margaret", "Manager", procDept.getId(),
                Set.of(Role.PROCUREMENT_MANAGER));

        User officer = createUser(orgId, "officer@procurex.io", demoPasswordHash, "Oliver", "Officer", procDept.getId(),
                Set.of(Role.PROCUREMENT_OFFICER));

        User requester = createUser(orgId, "requester@procurex.io", demoPasswordHash, "Rachel", "Requester", itDept.getId(),
                Set.of(Role.REQUESTER));

        User approver = createUser(orgId, "approver@procurex.io", demoPasswordHash, "David", "DepartmentHead", itDept.getId(),
                Set.of(Role.APPROVER, Role.DEPARTMENT_HEAD));

        User finance = createUser(orgId, "finance@procurex.io", demoPasswordHash, "Fiona", "Finance", finDept.getId(),
                Set.of(Role.FINANCE_REVIEWER));

        User auditor = createUser(orgId, "auditor@procurex.io", demoPasswordHash, "Austin", "Auditor", null,
                Set.of(Role.AUDITOR));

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
        laptopCat.setCode("CAT-IT-LAPTOP");
        laptopCat.setName("Laptops & Mobile Workstations");
        laptopCat.setPath("/CAT-IT/CAT-IT-LAPTOP");
        laptopCat = categoryRepository.save(laptopCat);

        Category serverCat = new Category();
        serverCat.setOrgId(orgId);
        serverCat.setParentId(itCat.getId());
        serverCat.setCode("CAT-IT-SERVER");
        serverCat.setName("Rack Servers & Storage");
        serverCat.setPath("/CAT-IT/CAT-IT-SERVER");
        serverCat = categoryRepository.save(serverCat);

        Category officeCat = new Category();
        officeCat.setOrgId(orgId);
        officeCat.setCode("CAT-OFFICE");
        officeCat.setName("Office Supplies & Equipment");
        officeCat.setPath("/CAT-OFFICE");
        categoryRepository.save(officeCat);

        // 7. Units of Measure
        UnitOfMeasure eaUom = new UnitOfMeasure();
        eaUom.setOrgId(orgId);
        eaUom.setCode("EA");
        eaUom.setName("Each");
        eaUom.setAllowFractions(false);
        eaUom = uomRepository.save(eaUom);

        UnitOfMeasure boxUom = new UnitOfMeasure();
        boxUom.setOrgId(orgId);
        boxUom.setCode("BOX");
        boxUom.setName("Box of 10 Units");
        boxUom.setAllowFractions(false);
        uomRepository.save(boxUom);

        UnitOfMeasure kgUom = new UnitOfMeasure();
        kgUom.setOrgId(orgId);
        kgUom.setCode("KG");
        kgUom.setName("Kilogram");
        kgUom.setAllowFractions(true);
        uomRepository.save(kgUom);

        // 8. Approval Rules Matrix
        ApprovalRule deptHeadRule = new ApprovalRule();
        deptHeadRule.setOrgId(orgId);
        deptHeadRule.setName("Department Head Base Review");
        deptHeadRule.setDescription("Department level operational review on all spend");
        deptHeadRule.setMinAmount(BigDecimal.ZERO);
        deptHeadRule.setMaxAmount(new BigDecimal("999.99"));
        deptHeadRule.setStepOrder(1);
        deptHeadRule.setApproverRole("DEPARTMENT_HEAD");
        deptHeadRule.setDueDays(2);
        deptHeadRule.setStatus("ACTIVE");
        approvalRuleRepository.save(deptHeadRule);

        ApprovalRule financeRule = new ApprovalRule();
        financeRule.setOrgId(orgId);
        financeRule.setName("Finance Threshold Review");
        financeRule.setDescription("Finance capital expenditure verification for orders >= $1,000");
        financeRule.setMinAmount(new BigDecimal("1000.00"));
        financeRule.setMaxAmount(new BigDecimal("9999.99"));
        financeRule.setStepOrder(2);
        financeRule.setApproverRole("FINANCE_REVIEWER");
        financeRule.setDueDays(3);
        financeRule.setStatus("ACTIVE");
        approvalRuleRepository.save(financeRule);

        ApprovalRule execRule = new ApprovalRule();
        execRule.setOrgId(orgId);
        execRule.setName("Procurement Manager Strategic Spend");
        execRule.setDescription("Procurement executive sign-off for spend >= $10,000");
        execRule.setMinAmount(new BigDecimal("10000.00"));
        execRule.setStepOrder(3);
        execRule.setApproverRole("PROCUREMENT_MANAGER");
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
        requisitionRepository.save(req2);

        log.info("Demo data seeding completed successfully! Seeded 8 accounts with password 'Demo@ProcureX2026!'.");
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
}

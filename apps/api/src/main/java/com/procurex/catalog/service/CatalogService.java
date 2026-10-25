package com.procurex.catalog.service;

import com.procurex.audit.service.AuditService;
import com.procurex.catalog.domain.CatalogItem;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.domain.VendorCategory;
import com.procurex.catalog.dto.CatalogDtos.*;
import com.procurex.catalog.repository.CatalogItemRepository;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.catalog.repository.VendorCategoryRepository;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.repository.VendorRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final CategoryRepository categoryRepository;
    private final UnitOfMeasureRepository unitOfMeasureRepository;
    private final CatalogItemRepository catalogItemRepository;
    private final VendorCategoryRepository vendorCategoryRepository;
    private final VendorRepository vendorRepository;
    private final AuditService auditService;

    public CatalogService(CategoryRepository categoryRepository,
                          UnitOfMeasureRepository unitOfMeasureRepository,
                          CatalogItemRepository catalogItemRepository,
                          VendorCategoryRepository vendorCategoryRepository,
                          VendorRepository vendorRepository,
                          AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.unitOfMeasureRepository = unitOfMeasureRepository;
        this.catalogItemRepository = catalogItemRepository;
        this.vendorCategoryRepository = vendorCategoryRepository;
        this.vendorRepository = vendorRepository;
        this.auditService = auditService;
    }

    private UUID getTenantId() {
        UUID tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Organization context missing");
        }
        return tenantId;
    }

    // --- Category Management (FR-CAT-001, FR-CAT-002, FR-ADM-003) ---

    @Transactional
    public CategoryResponse createCategory(CategoryCreateRequest request, UUID actorId) {
        UUID orgId = getTenantId();
        String normalizedCode = request.code().trim().toUpperCase();

        if (categoryRepository.existsByOrgIdAndCode(orgId, normalizedCode)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category code already exists: " + normalizedCode);
        }

        String path = "/" + normalizedCode;
        if (request.parentId() != null) {
            Category parent = categoryRepository.findByOrgIdAndId(orgId, request.parentId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Parent category not found: " + request.parentId()));
            if (!"ACTIVE".equals(parent.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot add subcategory to an inactive parent category");
            }
            path = parent.getPath() + "/" + normalizedCode;
        }

        Category category = new Category(orgId, request.parentId(), normalizedCode, request.name().trim(), request.description(), path);
        Category saved = categoryRepository.save(category);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "CATEGORY_CREATED",
                "CATEGORY",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("code", saved.getCode(), "path", saved.getPath())
        );

        return mapCategory(saved);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(boolean activeOnly) {
        UUID orgId = getTenantId();
        List<Category> list = activeOnly
                ? categoryRepository.findByOrgIdAndStatusOrderByPathAsc(orgId, "ACTIVE")
                : categoryRepository.findByOrgIdOrderByPathAsc(orgId);
        return list.stream().map(this::mapCategory).toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse getCategory(UUID id) {
        UUID orgId = getTenantId();
        Category category = categoryRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
        return mapCategory(category);
    }

    @Transactional
    public CategoryResponse updateCategoryStatus(UUID id, String status, UUID actorId) {
        UUID orgId = getTenantId();
        Category category = categoryRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));

        category.setStatus(status);
        Category saved = categoryRepository.save(category);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "CATEGORY_STATUS_CHANGED",
                "CATEGORY",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("code", saved.getCode(), "status", status)
        );

        return mapCategory(saved);
    }

    @Transactional
    public void deleteCategory(UUID id, UUID actorId) {
        UUID orgId = getTenantId();
        Category category = categoryRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));

        // FR-ADM-003: Prevent deletion of reference data used by transaction; deactivation used instead
        if (categoryRepository.existsByOrgIdAndParentId(orgId, id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete category with subcategories; deactivate it instead");
        }
        if (catalogItemRepository.existsByOrgIdAndCategoryId(orgId, id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete category referenced by catalog items; deactivate it instead");
        }
        if (vendorCategoryRepository.existsByOrgIdAndCategoryId(orgId, id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete category assigned to vendors; deactivate it instead");
        }

        categoryRepository.delete(category);
    }

    // --- Unit of Measure Management (FR-CAT-003, FR-ADM-003) ---

    @Transactional
    public UnitOfMeasureResponse createUnitOfMeasure(UnitOfMeasureCreateRequest request, UUID actorId) {
        UUID orgId = getTenantId();
        String normalizedCode = request.code().trim().toUpperCase();

        if (unitOfMeasureRepository.existsByOrgIdAndCode(orgId, normalizedCode)) {
            throw new ApiException(HttpStatus.CONFLICT, "Unit of measure code already exists: " + normalizedCode);
        }

        UnitOfMeasure uom = new UnitOfMeasure(orgId, normalizedCode, request.name().trim(), request.description(), request.allowFractions());
        UnitOfMeasure saved = unitOfMeasureRepository.save(uom);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "UOM_CREATED",
                "UOM",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("code", saved.getCode(), "allowFractions", saved.isAllowFractions())
        );

        return mapUom(saved);
    }

    @Transactional(readOnly = true)
    public List<UnitOfMeasureResponse> listUnitsOfMeasure(boolean activeOnly) {
        UUID orgId = getTenantId();
        List<UnitOfMeasure> list = activeOnly
                ? unitOfMeasureRepository.findByOrgIdAndStatusOrderByCodeAsc(orgId, "ACTIVE")
                : unitOfMeasureRepository.findByOrgIdOrderByCodeAsc(orgId);
        return list.stream().map(this::mapUom).toList();
    }

    @Transactional(readOnly = true)
    public UnitOfMeasureResponse getUnitOfMeasure(UUID id) {
        UUID orgId = getTenantId();
        UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit of measure not found"));
        return mapUom(uom);
    }

    @Transactional
    public UnitOfMeasureResponse updateUnitOfMeasureStatus(UUID id, String status, UUID actorId) {
        UUID orgId = getTenantId();
        UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit of measure not found"));

        uom.setStatus(status);
        UnitOfMeasure saved = unitOfMeasureRepository.save(uom);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "UOM_STATUS_CHANGED",
                "UOM",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("code", saved.getCode(), "status", status)
        );

        return mapUom(saved);
    }

    public void validateQuantity(UUID uomId, BigDecimal quantity) {
        UUID orgId = getTenantId();
        UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, uomId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Unit of measure not found: " + uomId));

        if (!uom.isAllowFractions()) {
            if (quantity.stripTrailingZeros().scale() > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Unit of measure '" + uom.getCode() + "' requires whole-number quantities; fractional quantities are not allowed");
            }
        }
    }

    @Transactional
    public void deleteUnitOfMeasure(UUID id, UUID actorId) {
        UUID orgId = getTenantId();
        UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit of measure not found"));

        // FR-ADM-003: Prevent deletion of reference data used by transaction
        if (catalogItemRepository.existsByOrgIdAndUomId(orgId, id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete unit of measure referenced by catalog items; deactivate it instead");
        }

        unitOfMeasureRepository.delete(uom);
    }

    // --- Catalog Item Management (FR-CAT-004) ---

    @Transactional
    public CatalogItemResponse createCatalogItem(CatalogItemCreateRequest request, UUID actorId) {
        UUID orgId = getTenantId();
        String normalizedSku = request.sku().trim().toUpperCase();

        if (catalogItemRepository.existsByOrgIdAndSku(orgId, normalizedSku)) {
            throw new ApiException(HttpStatus.CONFLICT, "Catalog item SKU already exists: " + normalizedSku);
        }

        Category category = categoryRepository.findByOrgIdAndId(orgId, request.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Category not found: " + request.categoryId()));
        if (!"ACTIVE".equals(category.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot associate item with inactive category");
        }

        UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, request.uomId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Unit of measure not found: " + request.uomId()));
        if (!"ACTIVE".equals(uom.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot associate item with inactive unit of measure");
        }

        CatalogItem item = new CatalogItem(
                orgId,
                request.categoryId(),
                request.uomId(),
                normalizedSku,
                request.name().trim(),
                request.description(),
                request.estimatedPrice(),
                request.currency().toUpperCase(),
                request.specifications()
        );
        CatalogItem saved = catalogItemRepository.save(item);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "CATALOG_ITEM_CREATED",
                "CATALOG_ITEM",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("sku", saved.getSku(), "name", saved.getName(), "estimatedPrice", saved.getEstimatedPrice())
        );

        return mapCatalogItem(saved);
    }

    @Transactional(readOnly = true)
    public List<CatalogItemResponse> listCatalogItems(UUID categoryId, boolean activeOnly) {
        UUID orgId = getTenantId();
        List<CatalogItem> list;
        if (categoryId != null) {
            list = catalogItemRepository.findByOrgIdAndCategoryIdAndStatusOrderByNameAsc(orgId, categoryId, "ACTIVE");
        } else if (activeOnly) {
            list = catalogItemRepository.findByOrgIdAndStatusOrderByNameAsc(orgId, "ACTIVE");
        } else {
            list = catalogItemRepository.findByOrgIdOrderByNameAsc(orgId);
        }
        return list.stream().map(this::mapCatalogItem).toList();
    }

    @Transactional(readOnly = true)
    public CatalogItemResponse getCatalogItem(UUID id) {
        UUID orgId = getTenantId();
        CatalogItem item = catalogItemRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Catalog item not found"));
        return mapCatalogItem(item);
    }

    @Transactional
    public CatalogItemResponse updateCatalogItemStatus(UUID id, String status, UUID actorId) {
        UUID orgId = getTenantId();
        CatalogItem item = catalogItemRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Catalog item not found"));

        item.setStatus(status);
        CatalogItem saved = catalogItemRepository.save(item);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "CATALOG_ITEM_STATUS_CHANGED",
                "CATALOG_ITEM",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("sku", saved.getSku(), "status", status)
        );

        return mapCatalogItem(saved);
    }

    // --- Vendor Category Review & Approval (FR-CAT-005) ---

    @Transactional
    public VendorCategoryResponse assignVendorCategory(UUID vendorId, UUID categoryId, UUID actorId) {
        UUID orgId = getTenantId();

        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        Category category = categoryRepository.findByOrgIdAndId(orgId, categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));

        if (!"ACTIVE".equals(category.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot assign inactive category");
        }

        if (vendorCategoryRepository.findByOrgIdAndVendorIdAndCategoryId(orgId, vendorId, categoryId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Category already assigned to vendor");
        }

        VendorCategory vc = new VendorCategory(orgId, vendorId, categoryId);
        VendorCategory saved = vendorCategoryRepository.save(vc);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "VENDOR_CATEGORY_ASSIGNED",
                "VENDOR_CATEGORY",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("vendorId", vendorId, "categoryId", categoryId)
        );

        return mapVendorCategory(saved, category);
    }

    @Transactional
    public VendorCategoryResponse reviewVendorCategory(UUID vendorId, UUID categoryId, VendorCategoryReviewRequest request, UUID reviewerId) {
        UUID orgId = getTenantId();

        VendorCategory vc = vendorCategoryRepository.findByOrgIdAndVendorIdAndCategoryId(orgId, vendorId, categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor category assignment not found"));

        Category category = categoryRepository.findByOrgIdAndId(orgId, categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));

        vc.setStatus(request.status());
        vc.setReviewedBy(reviewerId);
        vc.setReviewedAt(Instant.now());
        vc.setReviewComment(request.comment());

        VendorCategory saved = vendorCategoryRepository.save(vc);

        auditService.logEvent(
                orgId,
                reviewerId != null ? reviewerId.toString() : "SYSTEM",
                "VENDOR_CATEGORY_REVIEWED",
                "VENDOR_CATEGORY",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("vendorId", vendorId, "categoryId", categoryId, "status", request.status())
        );

        return mapVendorCategory(saved, category);
    }

    @Transactional(readOnly = true)
    public List<VendorCategoryResponse> listVendorCategories(UUID vendorId) {
        UUID orgId = getTenantId();
        List<VendorCategory> list = vendorCategoryRepository.findByOrgIdAndVendorId(orgId, vendorId);
        return list.stream().map(vc -> {
            Category cat = categoryRepository.findByOrgIdAndId(orgId, vc.getCategoryId()).orElse(null);
            return mapVendorCategory(vc, cat);
        }).toList();
    }

    // --- Helper Mappers ---

    private CategoryResponse mapCategory(Category c) {
        return new CategoryResponse(
                c.getId(), c.getOrgId(), c.getParentId(), c.getCode(), c.getName(),
                c.getDescription(), c.getPath(), c.getStatus(), c.getCreatedAt(), c.getUpdatedAt()
        );
    }

    private UnitOfMeasureResponse mapUom(UnitOfMeasure u) {
        return new UnitOfMeasureResponse(
                u.getId(), u.getOrgId(), u.getCode(), u.getName(), u.getDescription(),
                u.isAllowFractions(), u.getStatus(), u.getCreatedAt(), u.getUpdatedAt()
        );
    }

    private CatalogItemResponse mapCatalogItem(CatalogItem item) {
        return new CatalogItemResponse(
                item.getId(), item.getOrgId(), item.getCategoryId(), item.getUomId(),
                item.getSku(), item.getName(), item.getDescription(), item.getEstimatedPrice(),
                item.getCurrency(), item.getSpecifications(), item.getStatus(),
                item.getCreatedAt(), item.getUpdatedAt()
        );
    }

    private VendorCategoryResponse mapVendorCategory(VendorCategory vc, Category cat) {
        return new VendorCategoryResponse(
                vc.getId(), vc.getOrgId(), vc.getVendorId(), vc.getCategoryId(),
                cat != null ? cat.getCode() : "",
                cat != null ? cat.getName() : "",
                vc.getStatus(), vc.getReviewedBy(), vc.getReviewedAt(), vc.getReviewComment(), vc.getCreatedAt()
        );
    }
}

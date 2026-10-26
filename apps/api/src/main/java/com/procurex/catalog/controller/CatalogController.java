package com.procurex.catalog.controller;

import com.procurex.catalog.dto.CatalogDtos.*;
import com.procurex.catalog.service.CatalogService;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogService catalogService;
    private final UserRepository userRepository;

    public CatalogController(CatalogService catalogService, UserRepository userRepository) {
        this.catalogService = catalogService;
        this.userRepository = userRepository;
    }

    // --- Categories (FR-CAT-001, FR-CAT-002, FR-ADM-003) ---

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryResponse>> listCategories(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(catalogService.listCategories(activeOnly));
    }

    @PostMapping("/categories")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CategoryCreateRequest request,
                                                           @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                           Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createCategory(request, actorId));
    }

    @GetMapping("/categories/{id}")
    public ResponseEntity<CategoryResponse> getCategory(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogService.getCategory(id));
    }

    @PutMapping("/categories/{id}/status")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<CategoryResponse> updateCategoryStatus(@PathVariable UUID id,
                                                                 @Valid @RequestBody CategoryStatusUpdateRequest request,
                                                                 @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                 Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.ok(catalogService.updateCategoryStatus(id, request.status(), actorId));
    }

    @DeleteMapping("/categories/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID id,
                                               @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                               Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        catalogService.deleteCategory(id, actorId);
        return ResponseEntity.noContent().build();
    }

    // --- Units of Measure (FR-CAT-003, FR-ADM-003) ---

    @GetMapping("/units-of-measure")
    public ResponseEntity<List<UnitOfMeasureResponse>> listUnitsOfMeasure(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(catalogService.listUnitsOfMeasure(activeOnly));
    }

    @PostMapping("/units-of-measure")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<UnitOfMeasureResponse> createUnitOfMeasure(@Valid @RequestBody UnitOfMeasureCreateRequest request,
                                                                     @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                     Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createUnitOfMeasure(request, actorId));
    }

    @GetMapping("/units-of-measure/{id}")
    public ResponseEntity<UnitOfMeasureResponse> getUnitOfMeasure(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogService.getUnitOfMeasure(id));
    }

    @PutMapping("/units-of-measure/{id}/status")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<UnitOfMeasureResponse> updateUnitOfMeasureStatus(@PathVariable UUID id,
                                                                         @Valid @RequestBody UnitOfMeasureStatusUpdateRequest request,
                                                                         @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                         Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.ok(catalogService.updateUnitOfMeasureStatus(id, request.status(), actorId));
    }

    @DeleteMapping("/units-of-measure/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<Void> deleteUnitOfMeasure(@PathVariable UUID id,
                                                   @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                   Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        catalogService.deleteUnitOfMeasure(id, actorId);
        return ResponseEntity.noContent().build();
    }

    // --- Catalog Items (FR-CAT-004) ---

    @GetMapping("/catalog-items")
    public ResponseEntity<List<CatalogItemResponse>> listCatalogItems(@RequestParam(required = false) UUID categoryId,
                                                                     @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(catalogService.listCatalogItems(categoryId, activeOnly));
    }

    @PostMapping("/catalog-items")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<CatalogItemResponse> createCatalogItem(@Valid @RequestBody CatalogItemCreateRequest request,
                                                                @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createCatalogItem(request, actorId));
    }

    @GetMapping("/catalog-items/{id}")
    public ResponseEntity<CatalogItemResponse> getCatalogItem(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogService.getCatalogItem(id));
    }

    @PutMapping("/catalog-items/{id}/status")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<CatalogItemResponse> updateCatalogItemStatus(@PathVariable UUID id,
                                                                      @Valid @RequestBody CatalogItemStatusUpdateRequest request,
                                                                      @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                      Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.ok(catalogService.updateCatalogItemStatus(id, request.status(), actorId));
    }

    // --- Vendor Categories (FR-CAT-005) ---

    @PostMapping("/vendors/{vendorId}/categories")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<VendorCategoryResponse> assignVendorCategory(@PathVariable UUID vendorId,
                                                                       @Valid @RequestBody VendorCategoryAssignRequest request,
                                                                       @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                       Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.assignVendorCategory(vendorId, request.categoryId(), actorId));
    }

    @PutMapping("/vendors/{vendorId}/categories/{categoryId}/review")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('PROCUREMENT_MANAGER', 'ADMINISTRATOR')")
    public ResponseEntity<VendorCategoryResponse> reviewVendorCategory(@PathVariable UUID vendorId,
                                                                       @PathVariable UUID categoryId,
                                                                       @Valid @RequestBody VendorCategoryReviewRequest request,
                                                                       @org.springframework.security.core.annotation.AuthenticationPrincipal User user,
                                                                       Principal principal) {
        ensureCanManageCatalog(user);
        UUID actorId = user != null ? user.getId() : getActorId(principal);
        return ResponseEntity.ok(catalogService.reviewVendorCategory(vendorId, categoryId, request, actorId));
    }

    @GetMapping("/vendors/{vendorId}/categories")
    public ResponseEntity<List<VendorCategoryResponse>> listVendorCategories(@PathVariable UUID vendorId) {
        return ResponseEntity.ok(catalogService.listVendorCategories(vendorId));
    }

    private void ensureCanManageCatalog(User user) {
        if (user == null) {
            throw new com.procurex.common.error.ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        if (!user.getRoles().contains(com.procurex.identity.domain.Role.PROCUREMENT_MANAGER) &&
            !user.getRoles().contains(com.procurex.identity.domain.Role.ADMINISTRATOR)) {
            throw new com.procurex.common.error.ApiException(HttpStatus.FORBIDDEN, "Only procurement managers and administrators may modify catalog and taxonomy");
        }
    }

    private UUID getActorId(Principal principal) {
        if (principal == null) return null;
        return userRepository.findByNormalizedEmail(principal.getName().trim().toLowerCase())
                .map(User::getId)
                .orElse(null);
    }
}

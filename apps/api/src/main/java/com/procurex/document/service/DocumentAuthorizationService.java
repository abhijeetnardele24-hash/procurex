package com.procurex.document.service;

import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalInstanceRepository;
import com.procurex.common.error.ApiException;
import com.procurex.document.domain.Document;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.quotation.domain.Quotation;
import com.procurex.quotation.domain.QuotationStatus;
import com.procurex.quotation.repository.QuotationRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentAuthorizationService {

    public enum DocumentOperation {
        UPLOAD,
        LIST,
        DETAIL,
        REPLACE,
        DELETE,
        CREATE_DOWNLOAD_TOKEN,
        DOWNLOAD,
        SCAN
    }

    private final RequisitionRepository requisitionRepository;
    private final ApprovalInstanceRepository approvalInstanceRepository;
    private final VendorRepository vendorRepository;
    private final VendorUserRepository vendorUserRepository;
    private final QuotationRepository quotationRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final RfqRepository rfqRepository;

    public DocumentAuthorizationService(RequisitionRepository requisitionRepository,
                                        ApprovalInstanceRepository approvalInstanceRepository,
                                        VendorRepository vendorRepository,
                                        VendorUserRepository vendorUserRepository,
                                        QuotationRepository quotationRepository,
                                        PurchaseOrderRepository purchaseOrderRepository,
                                        RfqRepository rfqRepository) {
        this.requisitionRepository = requisitionRepository;
        this.approvalInstanceRepository = approvalInstanceRepository;
        this.vendorRepository = vendorRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.quotationRepository = quotationRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.rfqRepository = rfqRepository;
    }

    /**
     * Authorizes an operation on an entity's documents or a specific document.
     */
    public void authorize(UUID orgId,
                          String entityType,
                          UUID entityId,
                          Document document,
                          DocumentOperation operation,
                          User actor) {
        if (actor == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        // Multi-tenant barrier: actor must belong to the organization (or vendor user mapped to vendor in org)
        if (!orgId.equals(actor.getOrganizationId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Entity or document not found");
        }

        String normalizedType = entityType != null ? entityType.trim().toUpperCase() : "";

        // Common document-state security checks for downloads
        if (document != null && (operation == DocumentOperation.DOWNLOAD || operation == DocumentOperation.CREATE_DOWNLOAD_TOKEN)) {
            if ("DELETED".equals(document.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot download deleted document");
            }
            if (!"ACTIVE".equals(document.getStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Document is not yet available for download (pending scan, quarantined, or infected)");
            }
        }

        Set<Role> roles = actor.getRoles();

        // 1. Role: ADMINISTRATOR
        if (roles.contains(Role.ADMINISTRATOR)) {
            authorizeAdministrator(normalizedType, entityId, document, operation);
            return;
        }

        // 2. Role: REQUESTER
        if (roles.contains(Role.REQUESTER)) {
            authorizeRequester(normalizedType, entityId, document, operation, actor);
            return;
        }

        // 3. Role: APPROVER
        if (roles.contains(Role.APPROVER)) {
            authorizeApprover(orgId, normalizedType, entityId, document, operation, actor);
            return;
        }

        // 4. Role: VENDOR_USER
        if (roles.contains(Role.VENDOR_USER)) {
            authorizeVendorUser(normalizedType, entityId, document, operation, actor);
            return;
        }

        throw new ApiException(HttpStatus.FORBIDDEN, "Unauthorized role for document operation: " + roles);
    }

    private void authorizeAdministrator(String entityType, UUID entityId, Document document, DocumentOperation operation) {
        // Administrator has broad oversight, but finalized transactional documents cannot be silently deleted
        if (operation == DocumentOperation.DELETE && document != null) {
            if ("REQUISITION".equals(entityType)) {
                Requisition req = requisitionRepository.findById(entityId).orElse(null);
                if (req != null && ("APPROVED".equals(req.getStatus()) || "PO_CREATED".equals(req.getStatus()))) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "Cannot delete document from finalized requisition");
                }
            } else if ("PURCHASE_ORDER".equals(entityType)) {
                PurchaseOrder po = purchaseOrderRepository.findById(entityId).orElse(null);
                if (po != null && !"DRAFT".equals(po.getStatus().name()) && !"CANCELLED".equals(po.getStatus().name())) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "Cannot delete document from issued purchase order");
                }
            }
        }
    }

    private void authorizeRequester(String entityType, UUID entityId, Document document, DocumentOperation operation, User actor) {
        if (!"REQUISITION".equals(entityType)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Requesters cannot access documents for " + entityType);
        }

        Requisition req = requisitionRepository.findById(entityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        // Must own the requisition
        if (!req.getRequesterId().equals(actor.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: requisition belongs to another user");
        }

        // Mutation operations require draft or returned status
        if (operation == DocumentOperation.UPLOAD || operation == DocumentOperation.REPLACE || operation == DocumentOperation.DELETE) {
            if (!"DRAFT".equals(req.getStatus()) && !"RETURNED".equals(req.getStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Cannot modify documents on submitted requisition (status: " + req.getStatus() + ")");
            }
        }
    }

    private void authorizeApprover(UUID orgId, String entityType, UUID entityId, Document document, DocumentOperation operation, User actor) {
        // Approvers receive strictly read-only access for assigned decisions
        if (operation == DocumentOperation.UPLOAD || operation == DocumentOperation.REPLACE ||
                operation == DocumentOperation.DELETE || operation == DocumentOperation.SCAN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Approvers have read-only document access");
        }

        if ("REQUISITION".equals(entityType)) {
            Requisition req = requisitionRepository.findById(entityId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

            // Must have an active approval step assigned or approval instance for this requisition
            List<ApprovalInstance> instances = approvalInstanceRepository.findByOrgIdAndRequisitionIdOrderByVersionDesc(orgId, entityId);
            boolean isAssigned = instances.stream()
                    .flatMap(i -> i.getSteps().stream())
                    .anyMatch(step -> "PENDING".equals(step.getStatus()) || "IN_PROGRESS".equals(step.getStatus()) ||
                            actor.getId().equals(step.getAssignedUserId()));

            if (!isAssigned && instances.isEmpty()) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Approver is not assigned to this requisition");
            }
        } else if ("PURCHASE_ORDER".equals(entityType)) {
            PurchaseOrder po = purchaseOrderRepository.findById(entityId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found"));
            // Approver can view PO attachments during PO review
            if (po.getAssignedApproverId() != null && !po.getAssignedApproverId().equals(actor.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Approver is not assigned to review this purchase order");
            }
        } else {
            throw new ApiException(HttpStatus.FORBIDDEN, "Approver cannot access documents for " + entityType);
        }
    }

    private void authorizeVendorUser(String entityType, UUID entityId, Document document, DocumentOperation operation, User actor) {
        Optional<VendorUser> vendorUserOpt = vendorUserRepository.findFirstByUserId(actor.getId());
        if (vendorUserOpt.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vendor user profile not found");
        }
        UUID myVendorId = vendorUserOpt.get().getVendorId();

        if ("VENDOR".equals(entityType) || "VENDOR_PROFILE".equals(entityType)) {
            if (!myVendorId.equals(entityId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Vendors cannot access another vendor's documents");
            }
            if (operation == DocumentOperation.DELETE) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Vendors cannot delete compliance documents directly");
            }
        } else if ("QUOTATION".equals(entityType)) {
            Quotation quotation = quotationRepository.findById(entityId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found"));

            if (!quotation.getVendor().getId().equals(myVendorId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Vendors cannot access competitor quotation documents");
            }

            if (operation == DocumentOperation.UPLOAD || operation == DocumentOperation.REPLACE || operation == DocumentOperation.DELETE) {
                if (quotation.getStatus() != QuotationStatus.DRAFT) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "Cannot modify documents on submitted quotation");
                }
            }
        } else if ("PURCHASE_ORDER".equals(entityType)) {
            PurchaseOrder po = purchaseOrderRepository.findById(entityId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found"));

            if (!po.getVendor().getId().equals(myVendorId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Vendors cannot access purchase orders of other vendors");
            }

            // Vendor has read-only access to PO documents
            if (operation == DocumentOperation.UPLOAD || operation == DocumentOperation.REPLACE ||
                    operation == DocumentOperation.DELETE || operation == DocumentOperation.SCAN) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Vendors have read-only access to purchase order documents");
            }
        } else {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vendors cannot access internal documents for " + entityType);
        }
    }
}

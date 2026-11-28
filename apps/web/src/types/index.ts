export interface User {
  id: string;
  organizationId: string;
  email: string;
  firstName: string;
  lastName: string;
  roles: string[];
  status: 'ACTIVE' | 'INVITED' | 'DEACTIVATED' | 'LOCKED';
  mfaEnabled: boolean;
  departmentId?: string;
  jobTitle?: string;
}

export interface Organization {
  id: string;
  code: string;
  name: string;
  baseCurrency: string;
  status: string;
}

export interface Department {
  id: string;
  organizationId: string;
  code: string;
  name: string;
  status: string;
}

export interface Location {
  id: string;
  organizationId: string;
  code: string;
  name: string;
  status: string;
}

export interface Category {
  id: string;
  organizationId: string;
  parentId?: string | null;
  code: string;
  name: string;
  description?: string;
  status: 'ACTIVE' | 'INACTIVE';
  path: string;
}

export interface UnitOfMeasure {
  id: string;
  organizationId: string;
  code: string;
  name: string;
  description?: string;
  allowFractions: boolean;
  status: 'ACTIVE' | 'INACTIVE';
}

export interface RequisitionLine {
  id?: string;
  lineNumber: number;
  categoryId: string;
  categoryName?: string;
  description: string;
  quantity: number;
  uomId: string;
  uomCode?: string;
  estimatedUnitPrice: number;
  lineTotal: number;
  specifications?: Record<string, any>;
}

export interface Requisition {
  id: string;
  organizationId: string;
  requisitionNumber: string;
  title: string;
  requesterId: string;
  requesterName?: string;
  departmentId: string;
  departmentName?: string;
  locationId?: string;
  locationName?: string;
  status: 'DRAFT' | 'SUBMITTED' | 'UNDER_APPROVAL' | 'APPROVED' | 'REJECTED' | 'RETURNED_FOR_CORRECTION' | 'CANCELLED';
  totalAmount: number;
  currency: string;
  requiredByDate: string;
  justification: string;
  version: number;
  submissionDate?: string;
  approvedDate?: string;
  returnComment?: string;
  createdAt: string;
  updatedAt: string;
  lines?: RequisitionLine[];
}

export interface ApprovalStepDecision {
  id: string;
  stepId: string;
  actorId: string;
  actorName: string;
  actingRole: string;
  onBehalfOfId?: string;
  onBehalfOfName?: string;
  decision: 'APPROVE' | 'REJECT' | 'RETURN';
  comment?: string;
  requisitionVersion: number;
  decidedAt: string;
}

export interface ApprovalStep {
  id: string;
  stepOrder: number;
  stepName: string;
  approverRole: string;
  assignedUserId?: string;
  assignedUserName?: string;
  financialLimit?: number;
  status: 'PENDING' | 'IN_PROGRESS' | 'APPROVED' | 'REJECTED' | 'RETURNED';
  dueDate?: string;
  overdue: boolean;
  completedAt?: string;
  decisions: ApprovalStepDecision[];
}

export interface ApprovalTimeline {
  instanceId: string;
  requisitionId: string;
  requisitionNumber: string;
  requisitionTitle: string;
  version: number;
  currentStepOrder: number;
  totalSteps: number;
  status: string;
  startedAt: string;
  completedAt?: string;
  steps: ApprovalStep[];
}

export interface PendingApprovalTask {
  taskId: string;
  instanceId: string;
  requisitionId: string;
  requisitionNumber: string;
  requisitionTitle: string;
  requesterName: string;
  totalAmount: number;
  currency: string;
  stepOrder: number;
  stepName: string;
  approverRole: string;
  dueDate: string;
  overdue: boolean;
}

export interface ApprovalRule {
  id: string;
  orgId: string;
  name: string;
  description?: string;
  departmentId?: string;
  categoryId?: string;
  minAmount: number;
  maxAmount?: number;
  stepOrder: number;
  approverRole: string;
  approverUserId?: string;
  dueDays: number;
  status: 'ACTIVE' | 'INACTIVE';
  createdAt: string;
  updatedAt: string;
}

export interface Vendor {
  id: string;
  organizationId?: string;
  vendorCode: string;
  name?: string;
  legalName: string;
  tradeName?: string;
  taxId?: string;
  businessStructure?: string;
  businessType?: string;
  primaryContactName?: string;
  primaryContactEmail?: string;
  contactEmail?: string;
  contactPhone?: string;
  currency?: string;
  paymentTerms?: string;
  status: 'DRAFT' | 'PENDING_APPROVAL' | 'RETURNED' | 'APPROVED' | 'REJECTED' | 'INVITED' | 'SUBMITTED' | 'ACTIVE' | 'SUSPENDED';
  hasActiveCompliance?: boolean;
  createdAt: string;
  bankDetails?: {
    bankName: string;
    routingNumber: string;
    maskedAccountNumber: string;
    accountHolderName: string;
  };
}

export interface VendorComplianceDoc {
  id: string;
  vendorId: string;
  documentType: string;
  documentName: string;
  documentNumber?: string;
  issuedDate?: string;
  expiryDate?: string;
  verificationStatus: 'PENDING' | 'VERIFIED' | 'REJECTED';
  verifiedAt?: string;
  isExpired: boolean;
  createdAt: string;
}

export interface DocumentAttachment {
  id: string;
  organizationId: string;
  entityType: string;
  entityId: string;
  fileName: string;
  originalFileName: string;
  contentType: string;
  fileSizeBytes: number;
  checksumSha256: string;
  currentVersion: number;
  status: string;
  uploadedBy: string;
  createdAt: string;
  updatedAt: string;
}

export interface DocumentVersion {
  id: string;
  documentId: string;
  versionNumber: number;
  fileName: string;
  contentType: string;
  fileSizeBytes: number;
  checksumSha256: string;
  uploadedBy: string;
  changeSummary?: string;
  createdAt: string;
}

export interface AuditEvent {
  id: string;
  organizationId: string;
  eventType: string;
  actorId?: string;
  actorEmail?: string;
  actingRole?: string;
  targetType: string;
  targetId: string;
  action: string;
  outcome: 'SUCCESS' | 'FAILURE' | 'DENIED';
  summary?: string;
  changePayload?: string;
  correlationId?: string;
  serverTimestamp: string;
}

export interface Delegation {
  id: string;
  organizationId: string;
  delegatorUserId: string;
  delegatorName?: string;
  delegateUserId: string;
  delegateName?: string;
  startDate: string;
  endDate: string;
  reason: string;
  delegatedRoles: string[];
  status: 'ACTIVE' | 'REVOKED' | 'EXPIRED';
  createdAt: string;
}

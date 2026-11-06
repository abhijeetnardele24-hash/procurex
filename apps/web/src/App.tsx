import React from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider, useAuth } from './context/AuthContext';
import { AppShell } from './components/layout/AppShell';

// Auth Views
import { LoginView } from './views/auth/LoginView';
import { MfaChallengeView } from './views/auth/MfaChallengeView';
import { ForgotPasswordView } from './views/auth/ForgotPasswordView';
import { ResetPasswordView } from './views/auth/ResetPasswordView';
import { AcceptInvitationView } from './views/auth/AcceptInvitationView';

// Core Business Views
import { RequisitionListView } from './views/requisitions/RequisitionListView';
import { RequisitionFormView } from './views/requisitions/RequisitionFormView';
import { RequisitionDetailView } from './views/requisitions/RequisitionDetailView';

// Sourcing & RFQ Views
import { RfqListView } from './views/sourcing/RfqListView';
import { RfqDetailView } from './views/sourcing/RfqDetailView';
import { QuotationEditorView } from './views/quotations/QuotationEditorView';
import { RfqEvaluationMatrixView } from './views/evaluation/RfqEvaluationMatrixView';

// Purchase Order Views
import { PurchaseOrderListView } from './views/orders/PurchaseOrderListView';
import { PurchaseOrderDetailView } from './views/orders/PurchaseOrderDetailView';
import { PoPrintView } from './views/orders/PoPrintView';

// Approval Views
import { ApprovalInboxView } from './views/approvals/ApprovalInboxView';
import { ApprovalRulesView } from './views/approvals/ApprovalRulesView';

// Vendor Views
import { VendorDirectoryView } from './views/vendors/VendorDirectoryView';
import { VendorDetailView } from './views/vendors/VendorDetailView';
import { VendorRegistrationView } from './views/vendors/VendorRegistrationView';
import { VendorScorecardView } from './views/vendors/VendorScorecardView';

// Governance & Reference Master Views
import { CatalogView } from './views/catalog/CatalogView';
import { OrganizationAdminView } from './views/organization/OrganizationAdminView';
import { AuditTrailView } from './views/audit/AuditTrailView';
import { AnalyticsDashboardView } from './views/reporting/AnalyticsDashboardView';
import { NotAuthorizedView } from './views/error/NotAuthorizedView';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

interface ProtectedRouteProps {
  children: React.ReactNode;
  allowedRoles?: string[];
}

const ProtectedRoute: React.FC<ProtectedRouteProps> = ({ children, allowedRoles }) => {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '100vh', background: 'var(--px-canvas-oat, #F2EEE6)' }}>
        <div style={{ textAlign: 'center', color: 'var(--px-ink-muted, #565C52)' }}>
          <div className="spinner-border text-primary" role="status" style={{ marginBottom: '1rem' }} />
          <div>Verifying security session...</div>
        </div>
      </div>
    );
  }

  if (!user) {
    return <Navigate to="/login" replace />;
  }

  if (allowedRoles && allowedRoles.length > 0) {
    const userRoles = user.roles || [];
    const isAllowed = userRoles.includes('ADMINISTRATOR') || allowedRoles.some((r) => userRoles.includes(r));
    if (!isAllowed) {
      return <NotAuthorizedView />;
    }
  }

  return <>{children}</>;
};

export const App: React.FC = () => {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            {/* Public Authentication & Onboarding Routes */}
            <Route path="/login" element={<LoginView />} />
            <Route path="/mfa-challenge" element={<MfaChallengeView />} />
            <Route path="/forgot-password" element={<ForgotPasswordView />} />
            <Route path="/reset-password" element={<ResetPasswordView />} />
            <Route path="/accept-invitation" element={<AcceptInvitationView />} />
            <Route path="/vendor-register" element={<VendorRegistrationView />} />

            {/* Authentication Path Compatibility Aliases */}
            <Route path="/auth/login" element={<Navigate to="/login" replace />} />
            <Route path="/auth/mfa" element={<Navigate to="/mfa-challenge" replace />} />
            <Route path="/auth/forgot-password" element={<Navigate to="/forgot-password" replace />} />
            <Route path="/auth/reset-password" element={<Navigate to="/reset-password" replace />} />
            <Route path="/auth/invitations/accept" element={<Navigate to="/accept-invitation" replace />} />
            <Route path="/auth/accept-invitation" element={<Navigate to="/accept-invitation" replace />} />
            <Route path="/not-authorized" element={<NotAuthorizedView />} />

            {/* Protected Enterprise Control Desk Routes */}
            <Route
              path="/"
              element={
                <ProtectedRoute>
                  <AppShell />
                </ProtectedRoute>
              }
            >
              <Route index element={<Navigate to="/requisitions" replace />} />

              {/* Requisitions */}
              <Route
                path="requisitions"
                element={
                  <ProtectedRoute allowedRoles={['REQUESTER', 'APPROVER', 'ADMINISTRATOR']}>
                    <RequisitionListView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="requisitions/new"
                element={
                  <ProtectedRoute allowedRoles={['REQUESTER', 'ADMINISTRATOR']}>
                    <RequisitionFormView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="requisitions/:id"
                element={
                  <ProtectedRoute allowedRoles={['REQUESTER', 'APPROVER', 'ADMINISTRATOR']}>
                    <RequisitionDetailView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="requisitions/:id/edit"
                element={
                  <ProtectedRoute allowedRoles={['REQUESTER', 'ADMINISTRATOR']}>
                    <RequisitionFormView />
                  </ProtectedRoute>
                }
              />

              {/* Sourcing & RFQs */}
              <Route
                path="rfqs"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <RfqListView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="rfqs/:id"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <RfqDetailView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="rfqs/:id/evaluation"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER']}>
                    <RfqEvaluationMatrixView />
                  </ProtectedRoute>
                }
              />

              {/* Quotations */}
              <Route
                path="quotations/new"
                element={
                  <ProtectedRoute allowedRoles={['VENDOR_USER']}>
                    <QuotationEditorView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="quotations/:id"
                element={
                  <ProtectedRoute allowedRoles={['VENDOR_USER', 'ADMINISTRATOR', 'APPROVER', 'REQUESTER']}>
                    <QuotationEditorView />
                  </ProtectedRoute>
                }
              />

              {/* Purchase Orders */}
              <Route
                path="orders"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <PurchaseOrderListView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="orders/:id"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <PurchaseOrderDetailView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="orders/:id/print"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <PoPrintView />
                  </ProtectedRoute>
                }
              />

              {/* Approvals */}
              <Route
                path="approvals"
                element={
                  <ProtectedRoute allowedRoles={['APPROVER', 'ADMINISTRATOR']}>
                    <ApprovalInboxView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="approvals/rules"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR']}>
                    <ApprovalRulesView />
                  </ProtectedRoute>
                }
              />

              {/* Vendors */}
              <Route
                path="vendors"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <VendorDirectoryView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="vendors/:id"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <VendorDetailView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="vendors/:id/scorecard"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <VendorScorecardView />
                  </ProtectedRoute>
                }
              />
              <Route
                path="vendors/my-scorecard"
                element={
                  <ProtectedRoute allowedRoles={['VENDOR_USER']}>
                    <VendorScorecardView />
                  </ProtectedRoute>
                }
              />

              {/* Catalog Master */}
              <Route
                path="catalog"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'REQUESTER']}>
                    <CatalogView />
                  </ProtectedRoute>
                }
              />

              {/* Organization & Users */}
              <Route
                path="organization"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR']}>
                    <OrganizationAdminView />
                  </ProtectedRoute>
                }
              />

              {/* Forensic Audit Trail */}
              <Route
                path="audit"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR']}>
                    <AuditTrailView />
                  </ProtectedRoute>
                }
              />

              {/* Reports & Analytics */}
              <Route
                path="reports"
                element={
                  <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                    <AnalyticsDashboardView />
                  </ProtectedRoute>
                }
              />
            </Route>

            {/* Fallback */}
            <Route path="*" element={<Navigate to="/requisitions" replace />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
};

export default App;

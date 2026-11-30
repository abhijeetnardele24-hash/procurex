import React, { Suspense } from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider, useAuth } from './context/AuthContext';
import { AppShell } from './components/layout/AppShell';
import { ServiceUnavailableState } from './components/common/ServiceUnavailableState';

// Auth Views (Code Splitting via React.lazy)
const LoginView = React.lazy(() => import('./views/auth/LoginView').then((m) => ({ default: m.LoginView })));
const MfaChallengeView = React.lazy(() => import('./views/auth/MfaChallengeView').then((m) => ({ default: m.MfaChallengeView })));
const ForgotPasswordView = React.lazy(() => import('./views/auth/ForgotPasswordView').then((m) => ({ default: m.ForgotPasswordView })));
const ResetPasswordView = React.lazy(() => import('./views/auth/ResetPasswordView').then((m) => ({ default: m.ResetPasswordView })));
const AcceptInvitationView = React.lazy(() => import('./views/auth/AcceptInvitationView').then((m) => ({ default: m.AcceptInvitationView })));

// Core Business Views
const RequisitionListView = React.lazy(() => import('./views/requisitions/RequisitionListView').then((m) => ({ default: m.RequisitionListView })));
const RequisitionFormView = React.lazy(() => import('./views/requisitions/RequisitionFormView').then((m) => ({ default: m.RequisitionFormView })));
const RequisitionDetailView = React.lazy(() => import('./views/requisitions/RequisitionDetailView').then((m) => ({ default: m.RequisitionDetailView })));

// Sourcing & RFQ Views
const RfqListView = React.lazy(() => import('./views/sourcing/RfqListView').then((m) => ({ default: m.RfqListView })));
const RfqDetailView = React.lazy(() => import('./views/sourcing/RfqDetailView').then((m) => ({ default: m.RfqDetailView })));
const QuotationEditorView = React.lazy(() => import('./views/quotations/QuotationEditorView').then((m) => ({ default: m.QuotationEditorView })));
const RfqEvaluationMatrixView = React.lazy(() => import('./views/evaluation/RfqEvaluationMatrixView').then((m) => ({ default: m.RfqEvaluationMatrixView })));

// Purchase Order Views
const PurchaseOrderListView = React.lazy(() => import('./views/orders/PurchaseOrderListView').then((m) => ({ default: m.PurchaseOrderListView })));
const PurchaseOrderDetailView = React.lazy(() => import('./views/orders/PurchaseOrderDetailView').then((m) => ({ default: m.PurchaseOrderDetailView })));
const PoPrintView = React.lazy(() => import('./views/orders/PoPrintView').then((m) => ({ default: m.PoPrintView })));

// Approval Views
const ApprovalInboxView = React.lazy(() => import('./views/approvals/ApprovalInboxView').then((m) => ({ default: m.ApprovalInboxView })));
const ApprovalRulesView = React.lazy(() => import('./views/approvals/ApprovalRulesView').then((m) => ({ default: m.ApprovalRulesView })));

// Vendor Views
const VendorDirectoryView = React.lazy(() => import('./views/vendors/VendorDirectoryView').then((m) => ({ default: m.VendorDirectoryView })));
const VendorDetailView = React.lazy(() => import('./views/vendors/VendorDetailView').then((m) => ({ default: m.VendorDetailView })));
const VendorSelfServiceView = React.lazy(() => import('./views/vendors/VendorSelfServiceView').then((m) => ({ default: m.VendorSelfServiceView })));
const VendorRegistrationView = React.lazy(() => import('./views/vendors/VendorRegistrationView').then((m) => ({ default: m.VendorRegistrationView })));
const VendorScorecardView = React.lazy(() => import('./views/vendors/VendorScorecardView').then((m) => ({ default: m.VendorScorecardView })));

// Governance & Reference Master Views
const CatalogView = React.lazy(() => import('./views/catalog/CatalogView').then((m) => ({ default: m.CatalogView })));
const OrganizationAdminView = React.lazy(() => import('./views/organization/OrganizationAdminView').then((m) => ({ default: m.OrganizationAdminView })));
const AuditTrailView = React.lazy(() => import('./views/audit/AuditTrailView').then((m) => ({ default: m.AuditTrailView })));
const AnalyticsDashboardView = React.lazy(() => import('./views/reporting/AnalyticsDashboardView').then((m) => ({ default: m.AnalyticsDashboardView })));
const NotAuthorizedView = React.lazy(() => import('./views/error/NotAuthorizedView').then((m) => ({ default: m.NotAuthorizedView })));
const NotFoundView = React.lazy(() => import('./views/error/NotFoundView').then((m) => ({ default: m.NotFoundView })));
const AccountSecurityView = React.lazy(() => import('./views/auth/AccountSecurityView').then((m) => ({ default: m.AccountSecurityView })));
const AdminDataCenterView = React.lazy(() => import('./views/admin/AdminDataCenterView').then((m) => ({ default: m.AdminDataCenterView })));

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
  const { user, loading, serviceUnavailable, sessionExpired, retryAuth } = useAuth();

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

  if (serviceUnavailable && !user) {
    return <ServiceUnavailableState retrying={loading} onRetry={retryAuth ?? (async () => {})} />;
  }

  if (!user) {
    return <Navigate to={sessionExpired ? '/login?expired=1' : '/login'} replace />;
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

const PageFallback: React.FC = () => (
  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '60vh' }}>
    <div className="text-center text-muted">
      <div className="spinner-border text-primary" role="status" style={{ marginBottom: '0.75rem' }} />
      <div>Loading workspace...</div>
    </div>
  </div>
);

const RootRedirect: React.FC = () => {
  const { user } = useAuth();
  if (user?.roles?.includes('VENDOR_USER') && !user?.roles?.includes('ADMINISTRATOR')) {
    return <Navigate to="/rfqs" replace />;
  }
  return <Navigate to="/requisitions" replace />;
};

export const App: React.FC = () => {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <Suspense fallback={<PageFallback />}>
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
                <Route index element={<RootRedirect />} />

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
                    <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER']}>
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
                    <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER']}>
                      <VendorDirectoryView />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="vendors/me"
                  element={
                    <ProtectedRoute allowedRoles={['VENDOR_USER']}>
                      <VendorSelfServiceView />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="vendors/my-scorecard"
                  element={
                    <ProtectedRoute allowedRoles={['VENDOR_USER', 'ADMINISTRATOR']}>
                      <VendorScorecardView />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="vendors/:id"
                  element={
                    <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER']}>
                      <VendorDetailView />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="vendors/:id/scorecard"
                  element={
                    <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER']}>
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
                <Route
                  path="security"
                  element={
                    <ProtectedRoute allowedRoles={['ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER']}>
                      <AccountSecurityView />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="admin/data"
                  element={
                    <ProtectedRoute allowedRoles={['ADMINISTRATOR']}>
                      <AdminDataCenterView />
                    </ProtectedRoute>
                  }
                />
                <Route path="*" element={<NotFoundView />} />
              </Route>

              {/* Fallback */}
              <Route path="*" element={<NotFoundView />} />
            </Routes>
          </Suspense>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
};

export default App;

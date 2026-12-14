import { BrowserRouter as Router, Routes, Route, Link } from 'react-router-dom';
import { Home } from './pages/Home';
import { Login } from './pages/Login';
import { AuthProvider } from './context/AuthContext';
import { ProtectedRoute } from './components/ProtectedRoute';
import { Dashboard } from './pages/Dashboard';
import { PackageCreate } from './pages/PackageCreate';
import { PackageTransfer } from './pages/PackageTransfer';
import { PackageUpdate } from './pages/PackageUpdate';
import { PackageQuery } from './pages/PackageQuery';
import { PackageVerify } from './pages/PackageVerify';
import ScanPackage from './pages/ScanPackage';
import { ReportPackage } from './pages/ReportPackage';
import { ConsumerLogin } from './pages/ConsumerLogin';
import { ScanHistory } from './pages/ScanHistory';
import { PageLayout } from './components/ui/PageLayout';
import { PrivacyPolicy } from './pages/PrivacyPolicy';
import { Terms } from './pages/Terms';
import { AdminHome } from './pages/admin/AdminHome';
import { AdminReports } from './pages/admin/AdminReports';
import { AdminUsers } from './pages/admin/AdminUsers';
import { AdminAudit } from './pages/admin/AdminAudit';
import { ManufacturerDashboard } from './pages/manufacturer/ManufacturerDashboard';
import { ManufacturerPackageDetail } from './pages/manufacturer/ManufacturerPackageDetail';
import { ManufacturerReports } from './pages/manufacturer/ManufacturerReports';
import { AuthorityReports } from './pages/authority/AuthorityReports';

function App() {
  return (
    <AuthProvider>
      <Router>
        <PageLayout>
          <Routes>
            <Route path="/" element={<Home />} />
            <Route path="/login" element={<Login />} />

            <Route path="/dashboard" element={
              <ProtectedRoute>
                <Dashboard />
              </ProtectedRoute>
            } />

            <Route path="/package/create" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER']}>
                <PackageCreate />
              </ProtectedRoute>
            } />

            <Route path="/package/transfer" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY']}>
                <PackageTransfer />
              </ProtectedRoute>
            } />

            <Route path="/package/update" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'ADMIN']}>
                <PackageUpdate />
              </ProtectedRoute>
            } />

            <Route path="/package/query" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'AUTHORITY', 'ADMIN']}>
                <PackageQuery />
              </ProtectedRoute>
            } />

            <Route path="/packages/verify" element={<PackageVerify />} />
            <Route path="/scan" element={<ScanPackage />} />
            <Route path="/consumer/login" element={<ConsumerLogin />} />
            <Route path="/consumer/history" element={
              <ProtectedRoute allowedRoles={['CONSUMER']} redirectTo="/consumer/login">
                <ScanHistory />
              </ProtectedRoute>
            } />
            {/* Public consumer report form - no auth required */}
            <Route path="/report" element={<ReportPackage />} />
            
            <Route path="/privacy" element={<PrivacyPolicy />} />
            <Route path="/terms" element={<Terms />} />

            {/* Admin Dashboard Routes */}
            <Route path="/admin" element={
              <ProtectedRoute allowedRoles={['ADMIN']}>
                <AdminHome />
              </ProtectedRoute>
            } />
            <Route path="/admin/reports" element={
              <ProtectedRoute allowedRoles={['ADMIN']}>
                <AdminReports />
              </ProtectedRoute>
            } />
            <Route path="/admin/users" element={
              <ProtectedRoute allowedRoles={['ADMIN']}>
                <AdminUsers />
              </ProtectedRoute>
            } />
            <Route path="/admin/audit" element={
              <ProtectedRoute allowedRoles={['ADMIN']}>
                <AdminAudit />
              </ProtectedRoute>
            } />

            {/* Phase 4 Routes */}
            <Route path="/manufacturer/dashboard" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER']}>
                <ManufacturerDashboard />
              </ProtectedRoute>
            } />
            <Route path="/manufacturer/packages/:packageId" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER']}>
                <ManufacturerPackageDetail />
              </ProtectedRoute>
            } />
            <Route path="/manufacturer/reports" element={
              <ProtectedRoute allowedRoles={['MANUFACTURER']}>
                <ManufacturerReports />
              </ProtectedRoute>
            } />
            <Route path="/authority/reports" element={
              <ProtectedRoute allowedRoles={['AUTHORITY']}>
                <AuthorityReports />
              </ProtectedRoute>
            } />

            <Route path="*" element={
              <div style={{ maxWidth: '520px', margin: '3rem auto', textAlign: 'center' }}>
                <h1 style={{ fontSize: '2rem', marginBottom: '0.75rem' }}>404: Page Not Found</h1>
                <p style={{ color: 'var(--text-secondary)', marginBottom: '1.5rem' }}>
                  The requested page does not exist or has been moved.
                </p>
                <Link to="/">Return to Home</Link>
              </div>
            } />
          </Routes>
        </PageLayout>
      </Router>
    </AuthProvider>
  );
}

export default App;

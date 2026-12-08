import { Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext.jsx';
import { ConfirmProvider } from './context/ConfirmContext.jsx';
import { useAuth } from './hooks/useAuth.js';
import LoginPage from './pages/auth/LoginPage.jsx';
import RegisterPage from './pages/auth/RegisterPage.jsx';
import ForgotPasswordPage from './pages/auth/ForgotPasswordPage.jsx';
import DashboardPage from './pages/common/DashboardPage.jsx';
import EditAccountPage from './pages/common/EditAccountPage.jsx';
import AssessmentsPage from './pages/instructor/AssessmentsPage.jsx';
import AssessmentBuilderPage from './pages/instructor/AssessmentBuilderPage.jsx';
import AnalyticsPage from './pages/instructor/AnalyticsPage.jsx';
import TakeAssessmentPage from './pages/student/TakeAssessmentPage.jsx';
import ResultPage from './pages/student/ResultPage.jsx';
import HistoryPage from './pages/student/HistoryPage.jsx';
import AdminUsersPage from './pages/admin/AdminUsersPage.jsx';
import AdminSkillsPage from './pages/admin/AdminSkillsPage.jsx';
import AdminSystemPage from './pages/admin/AdminSystemPage.jsx';
import ClassesPage from './pages/common/ClassesPage.jsx';
import StudentClassDashboardPage from './pages/student/StudentClassDashboardPage.jsx';
import NotFoundPage from './pages/common/NotFoundPage.jsx';

function PrivateRoute({ children, role, roles }) {
  const { user, isAuthenticated, loading } = useAuth();

  if (loading) {
    return (
      <div className="container">
        <p className="muted">Authenticating…</p>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  if (role && user.role !== role) {
    return <Navigate to="/dashboard" replace />;
  }

  if (roles && !roles.includes(user.role)) {
    return <Navigate to="/dashboard" replace />;
  }

  return children;
}

export default function App() {
  return (
    <AuthProvider>
      <ConfirmProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          
          {/* Protected general routes */}
          <Route path="/dashboard" element={<PrivateRoute><DashboardPage /></PrivateRoute>} />
          <Route path="/account" element={<PrivateRoute><EditAccountPage /></PrivateRoute>} />
          <Route path="/classes" element={<PrivateRoute roles={['INSTRUCTOR', 'STUDENT']}><ClassesPage /></PrivateRoute>} />
          <Route path="/classes/:id" element={<PrivateRoute role="STUDENT"><StudentClassDashboardPage /></PrivateRoute>} />

          {/* Instructor routes */}
          <Route path="/assessments" element={<PrivateRoute role="INSTRUCTOR"><AssessmentsPage /></PrivateRoute>} />
          <Route path="/assessments/:id" element={<PrivateRoute role="INSTRUCTOR"><AssessmentBuilderPage /></PrivateRoute>} />
          <Route path="/analytics" element={<PrivateRoute role="INSTRUCTOR"><AnalyticsPage /></PrivateRoute>} />

          {/* Student routes */}
          <Route path="/take/:id" element={<PrivateRoute role="STUDENT"><TakeAssessmentPage /></PrivateRoute>} />
          <Route path="/results/:id" element={<PrivateRoute role="STUDENT"><ResultPage /></PrivateRoute>} />
          <Route path="/history" element={<PrivateRoute role="STUDENT"><HistoryPage /></PrivateRoute>} />

          {/* Admin routes */}
          <Route path="/admin/users" element={<PrivateRoute role="ADMIN"><AdminUsersPage /></PrivateRoute>} />
          <Route path="/admin/skills" element={<PrivateRoute role="ADMIN"><AdminSkillsPage /></PrivateRoute>} />
          <Route path="/admin/system" element={<PrivateRoute role="ADMIN"><AdminSystemPage /></PrivateRoute>} />

          {/* Root & Fallback */}
          <Route path="/" element={<Navigate to="/login" replace />} />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </ConfirmProvider>
    </AuthProvider>
  );
}

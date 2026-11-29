import { BrowserRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext.jsx';
import DashboardLayout from './components/DashboardLayout.jsx';
import Footer from './components/Footer.jsx';
import Navbar from './components/Navbar.jsx';
import ProtectedRoute from './components/ProtectedRoute.jsx';
import AboutPage from './pages/AboutPage.jsx';
import AdminCentersPage from './pages/AdminCentersPage.jsx';
import AdminUsersPage from './pages/AdminUsersPage.jsx';
import CenterApplicationPage from './pages/CenterApplicationPage.jsx';
import CenterDetailsPage from './pages/CenterDetailsPage.jsx';
import CenterProfilePage from './pages/CenterProfilePage.jsx';
import CentersPage from './pages/CentersPage.jsx';
import ContributionPage from './pages/ContributionPage.jsx';
import CreateRequestPage from './pages/CreateRequestPage.jsx';
import DashboardPage from './pages/DashboardPage.jsx';
import HomePage from './pages/HomePage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import NotFoundPage from './pages/NotFoundPage.jsx';
import ProfilePage from './pages/ProfilePage.jsx';
import RecyclingGuidePage from './pages/RecyclingGuidePage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import RequestDetailsPage from './pages/RequestDetailsPage.jsx';
import RequestsPage from './pages/RequestsPage.jsx';

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Navbar />
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/about" element={<AboutPage />} />
          <Route path="/recycling-guide" element={<RecyclingGuidePage />} />
          <Route path="/centers" element={<CentersPage />} />
          <Route path="/centers/:id" element={<CenterDetailsPage />} />
          <Route path="/sign-in" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route element={<ProtectedRoute />}>
            <Route element={<DashboardLayout />}>
              <Route path="/dashboard" element={<DashboardPage />} />
              <Route path="/profile" element={<ProfilePage />} />
              <Route element={<ProtectedRoute roles={['USER']} />}>
                <Route path="/requests/new" element={<CreateRequestPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['USER', 'CENTER_STAFF']} />}>
                <Route path="/center-application" element={<CenterApplicationPage />} />
                <Route path="/requests" element={<RequestsPage />} />
                <Route path="/contribution" element={<ContributionPage />} />
                <Route path="/requests/:id" element={<RequestDetailsPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['CENTER_STAFF']} />}>
                <Route path="/center-profile" element={<CenterProfilePage />} />
                <Route path="/center-requests" element={<RequestsPage assigned />} />
              </Route>
              <Route element={<ProtectedRoute roles={['ADMIN']} />}>
                <Route path="/admin/centers" element={<AdminCentersPage />} />
                <Route path="/admin/users" element={<AdminUsersPage />} />
                <Route path="/admin/requests" element={<RequestsPage admin />} />
                <Route path="/admin/requests/:id" element={<RequestDetailsPage admin />} />
              </Route>
            </Route>
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
        <Footer />
      </AuthProvider>
    </BrowserRouter>
  );
}

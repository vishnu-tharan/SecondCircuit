import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';

export default function ProtectedRoute({ roles }) {
  const { user, status, refreshSession } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return <main className="page-width account-page"><p role="status">Checking your session…</p></main>;
  }
  if (status === 'unavailable') {
    return (
      <main className="page-width account-page">
        <p role="alert">Your session could not be checked.</p>
        <button className="secondary-button" type="button" onClick={refreshSession}>Try again</button>
      </main>
    );
  }
  if (!user) {
    return <Navigate to="/sign-in" replace state={{ from: location.pathname, query: location.search }} />;
  }
  if (roles && !roles.includes(user.role)) {
    return <Navigate to="/dashboard" replace />;
  }
  return <Outlet />;
}

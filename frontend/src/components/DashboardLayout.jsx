import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';

export default function DashboardLayout() {
  const { user } = useAuth();
  return (
    <main className="page-width dashboard-layout">
      <nav className="account-nav" aria-label="Account navigation">
        <NavLink to="/dashboard">Dashboard</NavLink>
        <NavLink to="/profile">Profile</NavLink>
        {user.role !== 'ADMIN' && <NavLink to="/requests">My requests</NavLink>}
        {user.role !== 'ADMIN' && <NavLink to="/contribution">My contribution</NavLink>}
        {user.role === 'CENTER_STAFF' && <NavLink to="/center-requests">Center requests</NavLink>}
        {user.role === 'CENTER_STAFF' && <NavLink to="/center-profile">Center profile</NavLink>}
        {user.role !== 'ADMIN' && <NavLink to="/center-application">Center application</NavLink>}
        {user.role === 'ADMIN' && <>
          <NavLink to="/admin/requests">Collection requests</NavLink>
          <NavLink to="/admin/centers">Recycling centers</NavLink>
          <NavLink to="/admin/users">Users</NavLink>
        </>}
      </nav>
      <Outlet />
    </main>
  );
}

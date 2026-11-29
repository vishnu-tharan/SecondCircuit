import { NavLink, Outlet } from 'react-router-dom';

export default function DashboardLayout() {
  return (
    <main className="page-width dashboard-layout">
      <nav className="account-nav" aria-label="Account navigation">
        <NavLink to="/dashboard">Dashboard</NavLink>
        <NavLink to="/profile">Profile</NavLink>
      </nav>
      <Outlet />
    </main>
  );
}

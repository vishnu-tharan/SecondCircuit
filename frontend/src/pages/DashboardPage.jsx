import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';

const roleTitles = {
  USER: 'Your dashboard',
  CENTER_STAFF: 'Recycling center dashboard',
  ADMIN: 'Administrator dashboard',
};

export default function DashboardPage() {
  const { user } = useAuth();

  return (
    <section className="account-panel" aria-labelledby="dashboard-heading">
      <h1 id="dashboard-heading">{roleTitles[user.role]}</h1>
      <p>Welcome, {user.name}.</p>
      <Link className="primary-link" to="/profile">View your profile</Link>
    </section>
  );
}

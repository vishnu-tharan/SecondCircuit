import { Link } from 'react-router-dom';

export default function NotFoundPage() {
  return (
    <main className="page-width account-page">
      <section className="account-panel">
        <h1>Page not found</h1>
        <Link className="primary-link" to="/">Go to the homepage</Link>
      </section>
    </main>
  );
}

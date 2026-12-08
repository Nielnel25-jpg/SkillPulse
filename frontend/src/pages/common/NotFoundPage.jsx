import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';

export default function NotFoundPage() {
  const { isAuthenticated } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const content = (
    <div className="card" style={{ maxWidth: '520px', margin: '0 auto', textAlign: 'center' }}>
      <div className="badge badge-red" style={{ marginBottom: '0.75rem' }}>404</div>
      <h1>Page not found</h1>
      <p className="subtitle" style={{ marginBottom: '1rem' }}>
        No page exists at <code>{location.pathname}</code>.
      </p>
      <div className="row" style={{ justifyContent: 'center', gap: '0.75rem' }}>
        <Link className="btn btn-primary" style={{ width: 'auto' }} to={isAuthenticated ? '/dashboard' : '/login'}>
          {isAuthenticated ? 'Back to Dashboard' : 'Go to Sign In'}
        </Link>
        <button type="button" className="btn btn-ghost" onClick={() => navigate(-1)}>
          Go Back
        </button>
      </div>
    </div>
  );

  if (isAuthenticated) {
    return (
      <Layout>
        <div style={{ paddingTop: '2rem' }}>{content}</div>
      </Layout>
    );
  }

  return <div className="container">{content}</div>;
}

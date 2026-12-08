import { useState, useEffect } from 'react';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import { useConfirm } from '../../hooks/useConfirm.js';
import Layout from '../../components/Layout.jsx';

export default function AdminUsersPage() {
  const { user } = useAuth();
  const confirm = useConfirm();
  const [users, setUsers] = useState([]);
  const [roleFilter, setRoleFilter] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Forms state
  const [showAddForm, setShowAddForm] = useState(false);
  const [showBulkImport, setShowBulkImport] = useState(false);
  const [bulkCsv, setBulkCsv] = useState('');
  const [importResult, setImportResult] = useState(null);

  const [form, setForm] = useState({
    fullName: '',
    email: '',
    password: '',
    role: 'STUDENT',
    studentNumber: '',
    department: '',
  });

  const refreshUsers = async () => {
    setLoading(true);
    try {
      const data = await api.getUsers(roleFilter, user?.token);
      setUsers(data || []);
    } catch (err) {
      setError(err.message || 'Failed to load users');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let ignore = false;
    api.getUsers(roleFilter, user?.token)
      .then((data) => {
        if (!ignore) {
          setUsers(data || []);
          setLoading(false);
        }
      })
      .catch((err) => {
        if (!ignore) {
          setError(err.message || 'Failed to load users');
          setLoading(false);
        }
      });
    return () => { ignore = true; };
  }, [roleFilter, user?.token]);

  const handleToggleActive = async (id, currentActive) => {
    const ok = await confirm({
      title: `${currentActive ? 'Deactivate' : 'Reactivate'} user?`,
      message: `Are you sure you want to ${currentActive ? 'deactivate' : 'reactivate'} this user?`,
      confirmLabel: currentActive ? 'Deactivate' : 'Reactivate',
      danger: currentActive,
    });
    if (!ok) return;
    setError('');
    setSuccess('');
    try {
      await api.setUserActive(id, !currentActive, user?.token);
      setSuccess(`User ${currentActive ? 'deactivated' : 'reactivated'} successfully.`);
      refreshUsers();
    } catch (err) {
      setError(err.message || 'Action failed');
    }
  };

  const handleDeletePermanently = async (id, name) => {
    const ok = await confirm({
      title: 'Permanently delete user?',
      message: `Warning: Permanently delete ${name}? This action cannot be undone.`,
      confirmLabel: 'Delete permanently',
      danger: true,
    });
    if (!ok) return;
    setError('');
    setSuccess('');
    try {
      await api.deleteUserPermanently(id, user?.token);
      setSuccess(`User deleted permanently.`);
      refreshUsers();
    } catch (err) {
      setError(err.message || 'Delete failed');
    }
  };

  const handleCreateUser = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    try {
      await api.createUser(
        {
          fullName: form.fullName.trim(),
          email: form.email.trim(),
          password: form.password,
          role: form.role,
          studentNumber: form.role === 'STUDENT' ? form.studentNumber.trim() : null,
          department: form.role === 'INSTRUCTOR' ? form.department.trim() : null,
        },
        user?.token
      );
      setSuccess('User created successfully!');
      setShowAddForm(false);
      setForm({ fullName: '', email: '', password: '', role: 'STUDENT', studentNumber: '', department: '' });
      refreshUsers();
    } catch (err) {
      setError(err.fields ? Object.values(err.fields).join(', ') : (err.message || 'Failed to create user'));
    }
  };

  const handleBulkImport = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    setImportResult(null);
    try {
      const res = await api.bulkImportUsers(bulkCsv, user?.token);
      setImportResult(res);
      setSuccess(`Import complete: ${res.createdCount} user(s) created, ${res.skippedCount} skipped.`);
      setBulkCsv('');
      refreshUsers();
    } catch (err) {
      setError(err.message || 'Bulk import failed');
    }
  };

  return (
    <Layout>
      <div className="row-between" style={{ marginBottom: '1.5rem' }}>
        <div>
          <h1 className="page-title" style={{ margin: 0 }}>User Management</h1>
          <p className="muted">Manage accounts, assign roles, and review account statuses</p>
        </div>
        <div className="row">
          <button
            className="btn btn-ghost btn-sm"
            onClick={async () => {
              if (showBulkImport) {
                const ok = await confirm({
                  title: 'Close bulk import?',
                  message: 'Close the bulk CSV import panel?',
                  confirmLabel: 'Close',
                });
                if (!ok) return;
              }
              setShowBulkImport((s) => !s);
              setShowAddForm(false);
            }}
          >
            {showBulkImport ? 'Close Import' : '📥 Bulk CSV Import'}
          </button>
          <button
            className="btn btn-primary btn-sm"
            onClick={() => { setShowAddForm((s) => !s); setShowBulkImport(false); }}
          >
            {showAddForm ? 'Cancel' : '+ Add User'}
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {success && <div className="alert alert-success">{success}</div>}

      {/* Bulk CSV Import Panel (FE-17) */}
      {showBulkImport && (
        <div className="panel" style={{ border: '2px dashed var(--primary)' }}>
          <h2>📥 Bulk Import Users (CSV)</h2>
          <p className="muted" style={{ marginBottom: '0.75rem' }}>
            Paste comma-separated rows. Expected format: <code>fullName,email,password,role,extraField(studentNumber/department)</code>
          </p>
          <form onSubmit={handleBulkImport}>
            <div className="form-group">
              <textarea
                rows={6}
                className="input"
                required
                placeholder="John Doe,john@example.edu,secret123,STUDENT,2024-0010&#10;Jane Smith,jane@example.edu,secret123,INSTRUCTOR,Computer Science"
                value={bulkCsv}
                onChange={(e) => setBulkCsv(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" style={{ width: 'auto' }}>
              Import Users Now
            </button>
          </form>

          {importResult?.messages?.length > 0 && (
            <div style={{ marginTop: '1rem', fontSize: '0.8rem', color: 'var(--muted)' }}>
              <strong>Notice:</strong>
              <ul>
                {importResult.messages.map((m, idx) => (
                  <li key={idx}>{m}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}

      {showAddForm && (
        <div className="panel">
          <h2>Create New User Account</h2>
          <form onSubmit={handleCreateUser}>
            <div className="grid-2">
              <div className="form-group">
                <label>Full Name</label>
                <input
                  type="text"
                  required
                  value={form.fullName}
                  onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                  placeholder="e.g. Jane Doe"
                />
              </div>
              <div className="form-group">
                <label>Email Address</label>
                <input
                  type="email"
                  required
                  value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })}
                  placeholder="jane@skillpulse.edu"
                />
              </div>
            </div>

            <div className="grid-2">
              <div className="form-group">
                <label>Temporary Password</label>
                <input
                  type="password"
                  required
                  minLength={8}
                  value={form.password}
                  onChange={(e) => setForm({ ...form, password: e.target.value })}
                  placeholder="At least 8 characters"
                />
              </div>
              <div className="form-group">
                <label>System Role</label>
                <select
                  value={form.role}
                  onChange={(e) => setForm({ ...form, role: e.target.value })}
                >
                  <option value="STUDENT">Student</option>
                  <option value="INSTRUCTOR">Instructor</option>
                  <option value="ADMIN">Administrator</option>
                </select>
              </div>
            </div>

            {form.role === 'STUDENT' && (
              <div className="form-group">
                <label>Student Number (Optional)</label>
                <input
                  type="text"
                  value={form.studentNumber}
                  onChange={(e) => setForm({ ...form, studentNumber: e.target.value })}
                  placeholder="e.g. 2024-1002"
                />
              </div>
            )}

            {form.role === 'INSTRUCTOR' && (
              <div className="form-group">
                <label>Academic Department</label>
                <input
                  type="text"
                  value={form.department}
                  onChange={(e) => setForm({ ...form, department: e.target.value })}
                  placeholder="e.g. Computer Science"
                />
              </div>
            )}

            <button type="submit" className="btn btn-primary" style={{ width: 'auto' }}>
              Create Account
            </button>
          </form>
        </div>
      )}

      <div className="panel">
        <div className="row-between" style={{ marginBottom: '1rem' }}>
          <h2>Users Directory ({users.length})</h2>
          <div className="row">
            <span className="muted">Filter by Role:</span>
            <select
              className="input"
              style={{ width: 'auto', padding: '0.25rem 0.5rem' }}
              value={roleFilter}
              onChange={(e) => {
                setRoleFilter(e.target.value);
                setLoading(true);
              }}
            >
              <option value="">All Roles</option>
              <option value="STUDENT">Students</option>
              <option value="INSTRUCTOR">Instructors</option>
              <option value="ADMIN">Admins</option>
            </select>
          </div>
        </div>

        {loading ? (
          <p className="muted">Loading users…</p>
        ) : users.length === 0 ? (
          <p className="muted">No users found.</p>
        ) : (
          <div>
            {users.map((u) => (
              <div key={u.id} className="list-item row-between">
                <div>
                  <strong>{u.fullName}</strong>
                  <span className="badge" style={{ marginLeft: '0.5rem' }}>{u.role}</span>
                  {!u.active && <span className="badge badge-red" style={{ marginLeft: '0.5rem' }}>Deactivated</span>}
                  <div className="muted">
                    {u.email}
                    {u.studentNumber && ` · ID: ${u.studentNumber}`}
                    {u.department && ` · Dept: ${u.department}`}
                  </div>
                </div>
                <div className="row">
                  <button
                    className={`btn btn-sm ${u.active ? 'btn-danger' : 'btn-primary'}`}
                    onClick={() => handleToggleActive(u.id, u.active)}
                  >
                    {u.active ? 'Deactivate' : 'Reactivate'}
                  </button>
                  <button
                    className="btn btn-sm btn-ghost"
                    style={{ color: 'var(--danger)' }}
                    onClick={() => handleDeletePermanently(u.id, u.fullName)}
                    title="Permanent delete"
                  >
                    Delete
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </Layout>
  );
}

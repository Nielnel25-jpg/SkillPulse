import { useState, useEffect } from 'react';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';

function getInitials(name) {
  if (!name) return 'SP';
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function formatRole(role) {
  if (!role) return 'Member';
  return role.charAt(0) + role.slice(1).toLowerCase();
}

function formatJoined(iso) {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleDateString(undefined, { month: 'short', year: 'numeric' });
}

export default function EditAccountPage() {
  const { user, updateUser } = useAuth();

  const [form, setForm] = useState({
    fullName: user?.fullName || '',
    email: user?.email || '',
    studentNumber: '',
    department: '',
  });
  const [meta, setMeta] = useState({
    role: user?.role || '',
    active: true,
    createdAt: null,
  });
  const [editing, setEditing] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [loading, setLoading] = useState(false);

  const [changingPassword, setChangingPassword] = useState(false);
  const [pwForm, setPwForm] = useState({
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
  });
  const [showPasswords, setShowPasswords] = useState(false);
  const [pwFieldErrors, setPwFieldErrors] = useState({});
  const [pwError, setPwError] = useState('');
  const [pwSuccess, setPwSuccess] = useState('');
  const [pwLoading, setPwLoading] = useState(false);

  useEffect(() => {
    if (!user?.id) return;
    let isMounted = true;
    api.getMe(user.id, user.token)
      .then((data) => {
        if (!isMounted || !data) return;
        setForm((prev) => ({
          ...prev,
          fullName: data.fullName || prev.fullName,
          email: data.email || prev.email,
          studentNumber: data.studentNumber || '',
          department: data.department || '',
        }));
        setMeta({
          role: data.role || user?.role || '',
          active: data.active ?? true,
          createdAt: data.createdAt || null,
        });
      })
      .catch(() => { });
    return () => { isMounted = false; };
  }, [user?.id, user?.token, user?.role]);

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }));
  const setPw = (k) => (e) => {
    setPwForm((f) => ({ ...f, [k]: e.target.value }));
    setPwFieldErrors((prev) => ({ ...prev, [k]: undefined }));
    if (pwError) setPwError('');
  };

  async function submitPasswordChange(e) {
    e.preventDefault();
    setPwError('');
    setPwSuccess('');
    const errs = {};
    if (!pwForm.currentPassword) errs.currentPassword = 'Current password is required';
    if (!pwForm.newPassword) errs.newPassword = 'New password is required';
    else if (pwForm.newPassword.length < 8) errs.newPassword = 'Password must be at least 8 characters';
    else if (pwForm.newPassword === pwForm.currentPassword) errs.newPassword = 'New password must be different from your current password';
    if (pwForm.confirmPassword !== pwForm.newPassword) errs.confirmPassword = 'Passwords do not match';
    if (Object.keys(errs).length > 0) {
      setPwFieldErrors(errs);
      return;
    }

    setPwFieldErrors({});
    setPwLoading(true);
    try {
      await api.changePassword(pwForm.currentPassword, pwForm.newPassword, user.token);
      setPwForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
      setChangingPassword(false);
      setPwSuccess('Password changed successfully!');
    } catch (err) {
      if (err.fields) setPwFieldErrors(err.fields);
      else setPwError(err.message || 'Failed to change password');
    } finally {
      setPwLoading(false);
    }
  }

  async function submit(e) {
    e.preventDefault();
    setError(''); setFieldErrors({}); setSuccess('');
    setLoading(true);
    try {
      const body = {};
      if (form.fullName && form.fullName.trim() !== user?.fullName) {
        body.fullName = form.fullName.trim();
      }
      if (form.email && form.email.trim().toLowerCase() !== user?.email?.toLowerCase()) {
        body.email = form.email.trim();
      }
      if (user?.role === 'STUDENT' && form.studentNumber !== undefined) {
        body.studentNumber = form.studentNumber.trim();
      }
      if (user?.role === 'INSTRUCTOR' && form.department !== undefined) {
        body.department = form.department.trim();
      }

      const updated = await api.updateMe(user.id, body, user.token);
      updateUser({
        fullName: updated.fullName,
        email: updated.email,
      });
      setForm((prev) => ({
        ...prev,
        fullName: updated.fullName || prev.fullName,
        email: updated.email || prev.email,
        studentNumber: updated.studentNumber ?? prev.studentNumber,
        department: updated.department ?? prev.department,
      }));
      setEditing(false);
      setSuccess('Profile updated successfully!');
    } catch (err) {
      if (err.fields) setFieldErrors(err.fields);
      else setError(err.message || 'Update failed');
    } finally {
      setLoading(false);
    }
  }

  const displayRole = formatRole(meta.role || user?.role);
  const subtitleParts = [displayRole];
  if (user?.role === 'INSTRUCTOR' && form.department) subtitleParts.push(form.department);
  if (user?.role === 'STUDENT' && form.studentNumber) subtitleParts.push(`ID ${form.studentNumber}`);
  if (user?.role === 'ADMIN') subtitleParts.push('SkillPulse Governance');

  return (
    <Layout>
      <div className="profile-shell">
        <div className="profile-hero">
          <span className="profile-hero-title">Profile</span>
          <span className="profile-status-chip">
            <span className={`profile-status-dot${meta.active ? '' : ' inactive'}`} />
            {meta.active ? 'Active' : 'Inactive'}
          </span>
        </div>

        <div className="profile-body">
          <div className="profile-avatar-wrap">
            <div className="profile-avatar">{getInitials(form.fullName || user?.fullName)}</div>
          </div>

          <div className="profile-identity">
            <h1>{form.fullName || user?.fullName}</h1>
            <p className="profile-identity-sub">{subtitleParts.join(' · ')}</p>
          </div>

          <div className="profile-stats">
            <div className="profile-stat">
              <div className="profile-stat-value">{displayRole}</div>
              <div className="profile-stat-label">Role</div>
            </div>
            <div className="profile-stat">
              <div className="profile-stat-value">{meta.active ? 'Active' : 'Inactive'}</div>
              <div className="profile-stat-label">Account Status</div>
            </div>
            <div className="profile-stat">
              <div className="profile-stat-value">{formatJoined(meta.createdAt)}</div>
              <div className="profile-stat-label">Joined</div>
            </div>
          </div>

          {error && <div className="alert alert-error">{error}</div>}
          {success && <div className="alert alert-success">{success}</div>}

          <div className="profile-section-head">
            <h2>Account Details</h2>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => {
                setEditing((v) => !v);
                setError('');
                setSuccess('');
                setFieldErrors({});
              }}
            >
              {editing ? 'Cancel' : 'Edit Profile'}
            </button>
          </div>

          {!editing ? (
            <div className="profile-rows">
              <div className="profile-row-card clickable" onClick={() => setEditing(true)}>
                <span className="profile-row-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2" />
                    <circle cx="12" cy="7" r="4" />
                  </svg>
                </span>
                <div className="profile-row-text">
                  <div className="profile-row-title">Full Name</div>
                  <div className="profile-row-sub">{form.fullName || 'Not set'}</div>
                </div>
                <span className="profile-row-chevron">›</span>
              </div>

              <div className="profile-row-card clickable" onClick={() => setEditing(true)}>
                <span className="profile-row-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <rect x="2" y="4" width="20" height="16" rx="2" />
                    <path d="m22 7-10 6L2 7" />
                  </svg>
                </span>
                <div className="profile-row-text">
                  <div className="profile-row-title">Email Address</div>
                  <div className="profile-row-sub">{form.email || 'Not set'}</div>
                </div>
                <span className="profile-row-chevron">›</span>
              </div>

              <div className="profile-row-card">
                <span className="profile-row-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" />
                  </svg>
                </span>
                <div className="profile-row-text">
                  <div className="profile-row-title">Role</div>
                  <div className="profile-row-sub">{displayRole}</div>
                </div>
                <span className="badge">{meta.role || user?.role}</span>
              </div>

              {user?.role === 'STUDENT' && (
                <div className="profile-row-card clickable" onClick={() => setEditing(true)}>
                  <span className="profile-row-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <rect x="3" y="4" width="18" height="16" rx="2" />
                      <line x1="7" y1="9" x2="17" y2="9" />
                      <line x1="7" y1="13" x2="13" y2="13" />
                    </svg>
                  </span>
                  <div className="profile-row-text">
                    <div className="profile-row-title">Student Number</div>
                    <div className="profile-row-sub">{form.studentNumber || 'Not set'}</div>
                  </div>
                  <span className="profile-row-chevron">›</span>
                </div>
              )}

              {user?.role === 'INSTRUCTOR' && (
                <div className="profile-row-card clickable" onClick={() => setEditing(true)}>
                  <span className="profile-row-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <path d="M3 21h18" />
                      <path d="M5 21V7l7-4 7 4v14" />
                      <path d="M9 21v-4h6v4" />
                    </svg>
                  </span>
                  <div className="profile-row-text">
                    <div className="profile-row-title">Department</div>
                    <div className="profile-row-sub">{form.department || 'Not set'}</div>
                  </div>
                  <span className="profile-row-chevron">›</span>
                </div>
              )}
            </div>
          ) : (
            <div className="profile-edit-box">
              <form onSubmit={submit}>
                <div className="form-group">
                  <label>Full Name</label>
                  <input value={form.fullName} onChange={set('fullName')} required />
                  {fieldErrors.fullName && <p className="field-error">{fieldErrors.fullName}</p>}
                </div>
                <div className="form-group">
                  <label>Email</label>
                  <input type="email" value={form.email} onChange={set('email')} required />
                  {fieldErrors.email && <p className="field-error">{fieldErrors.email}</p>}
                </div>
                {user?.role === 'STUDENT' && (
                  <div className="form-group">
                    <label>Student Number</label>
                    <input value={form.studentNumber} onChange={set('studentNumber')} placeholder="e.g. 2024-0001" />
                  </div>
                )}
                {user?.role === 'INSTRUCTOR' && (
                  <div className="form-group">
                    <label>Department</label>
                    <input value={form.department} onChange={set('department')} placeholder="e.g. Computer Science" />
                  </div>
                )}
                <div className="row" style={{ marginTop: '0.5rem' }}>
                  <button className="btn btn-primary btn-sm" type="submit" disabled={loading}>
                    {loading ? 'Saving…' : 'Save changes'}
                  </button>
                  <button className="btn btn-ghost btn-sm" type="button" onClick={() => setEditing(false)}>
                    Cancel
                  </button>
                </div>
              </form>
            </div>
          )}

          <div className="profile-section-head" style={{ marginTop: '1.75rem' }}>
            <h2>Security</h2>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => {
                setChangingPassword((v) => !v);
                setPwError('');
                setPwSuccess('');
                setPwFieldErrors({});
                setPwForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
              }}
            >
              {changingPassword ? 'Cancel' : 'Change Password'}
            </button>
          </div>

          {pwError && <div className="alert alert-error" role="alert">{pwError}</div>}
          {pwSuccess && <div className="alert alert-success" role="status">{pwSuccess}</div>}

          {!changingPassword ? (
            <div className="profile-rows">
              <div
                className="profile-row-card clickable"
                onClick={() => {
                  setChangingPassword(true);
                  setPwError('');
                  setPwSuccess('');
                }}
              >
                <span className="profile-row-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <rect x="3" y="11" width="18" height="11" rx="2" ry="2" />
                    <path d="M7 11V7a5 5 0 0 1 10 0v4" />
                  </svg>
                </span>
                <div className="profile-row-text">
                  <div className="profile-row-title">Password</div>
                  <div className="profile-row-sub">•••••••• (click to update)</div>
                </div>
                <span className="profile-row-chevron">›</span>
              </div>
            </div>
          ) : (
            <div className="profile-edit-box">
              <form onSubmit={submitPasswordChange} noValidate>
                <div className="form-group">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <label htmlFor="currentPassword" style={{ margin: 0 }}>Current Password</label>
                    <button
                      type="button"
                      className="btn btn-ghost"
                      style={{ fontSize: '0.75rem' }}
                      onClick={() => setShowPasswords((s) => !s)}
                    >
                      {showPasswords ? 'Hide' : 'Show'}
                    </button>
                  </div>
                  <input
                    id="currentPassword"
                    type={showPasswords ? 'text' : 'password'}
                    value={pwForm.currentPassword}
                    onChange={setPw('currentPassword')}
                    placeholder="Enter your current password"
                    style={{ marginTop: '0.375rem' }}
                    className={pwFieldErrors.currentPassword ? 'input-error' : ''}
                    required
                  />
                  {pwFieldErrors.currentPassword && <p className="field-error">{pwFieldErrors.currentPassword}</p>}
                </div>

                <div className="form-group">
                  <label htmlFor="newPassword">New Password</label>
                  <input
                    id="newPassword"
                    type={showPasswords ? 'text' : 'password'}
                    value={pwForm.newPassword}
                    onChange={setPw('newPassword')}
                    placeholder="At least 8 characters"
                    className={pwFieldErrors.newPassword ? 'input-error' : ''}
                    required
                  />
                  {pwFieldErrors.newPassword && <p className="field-error">{pwFieldErrors.newPassword}</p>}
                </div>

                <div className="form-group">
                  <label htmlFor="confirmPassword">Confirm New Password</label>
                  <input
                    id="confirmPassword"
                    type={showPasswords ? 'text' : 'password'}
                    value={pwForm.confirmPassword}
                    onChange={setPw('confirmPassword')}
                    placeholder="Re-enter your new password"
                    className={pwFieldErrors.confirmPassword ? 'input-error' : ''}
                    required
                  />
                  {pwFieldErrors.confirmPassword && <p className="field-error">{pwFieldErrors.confirmPassword}</p>}
                </div>

                <div className="row" style={{ marginTop: '0.5rem' }}>
                  <button className="btn btn-primary btn-sm" type="submit" disabled={pwLoading}>
                    {pwLoading ? 'Updating…' : 'Update password'}
                  </button>
                  <button
                    className="btn btn-ghost btn-sm"
                    type="button"
                    onClick={() => {
                      setChangingPassword(false);
                      setPwError('');
                      setPwFieldErrors({});
                      setPwForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
                    }}
                  >
                    Cancel
                  </button>
                </div>
              </form>
            </div>
          )}
        </div>
      </div>
    </Layout>
  );
}

import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../../services/api.js';
import BrandLogo from '../../components/BrandLogo.jsx';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function ForgotPasswordPage() {
  const navigate = useNavigate();

  // step: 'email' -> 'reset' -> 'done'
  const [step, setStep] = useState('email');
  const [email, setEmail] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  function describeError(err, fallback) {
    if (err?.name === 'TypeError' || err?.message === 'Failed to fetch') {
      return 'Unable to connect to the server. Please check your backend connection.';
    }
    if (err?.fields) {
      return Object.entries(err.fields).map(([k, v]) => `${k}: ${v}`).join(', ');
    }
    return err?.message || fallback;
  }

  async function submitEmail(e) {
    e.preventDefault();
    setError('');
    const clean = email.trim();
    if (!clean) return setFieldErrors({ email: 'Email is required' });
    if (!EMAIL_REGEX.test(clean)) return setFieldErrors({ email: 'Please enter a valid email address' });
    setFieldErrors({});

    setLoading(true);
    try {
      await api.verifyResetEmail(clean);
      setEmail(clean);
      setStep('reset');
    } catch (err) {
      setError(describeError(err, 'Could not verify email. Please try again.'));
    } finally {
      setLoading(false);
    }
  }

  async function submitReset(e) {
    e.preventDefault();
    setError('');
    const errs = {};
    if (!newPassword) errs.newPassword = 'New password is required';
    else if (newPassword.length < 8) errs.newPassword = 'Password must be at least 8 characters';
    if (confirmPassword !== newPassword) errs.confirmPassword = 'Passwords do not match';
    if (Object.keys(errs).length > 0) return setFieldErrors(errs);
    setFieldErrors({});

    setLoading(true);
    try {
      await api.resetPassword(email, newPassword);
      setStep('done');
    } catch (err) {
      setError(describeError(err, 'Could not reset password. Please try again.'));
    } finally {
      setLoading(false);
    }
  }

  function backToEmail() {
    setStep('email');
    setNewPassword('');
    setConfirmPassword('');
    setFieldErrors({});
    setError('');
  }

  return (
    <div className="container">
      <div className="card">
        <div className="auth-brand">
          <BrandLogo />
          <span>SkillPulse</span>
        </div>

        {step === 'email' && (
          <>
            <h1>Forgot password?</h1>
            <p className="subtitle">Enter the email linked to your account</p>
            {error && <div className="alert alert-error" role="alert">{error}</div>}
            <form onSubmit={submitEmail} noValidate>
              <div className="form-group">
                <label htmlFor="email">Email</label>
                <input
                  id="email"
                  type="email"
                  value={email}
                  onChange={(e) => { setEmail(e.target.value); setFieldErrors({}); setError(''); }}
                  placeholder="name@example.edu"
                  autoFocus
                  className={fieldErrors.email ? 'input-error' : ''}
                />
                {fieldErrors.email && <div className="field-error">{fieldErrors.email}</div>}
              </div>
              <button type="submit" className="btn btn-primary" disabled={loading}>
                {loading ? 'Checking…' : 'Continue'}
              </button>
            </form>
          </>
        )}

        {step === 'reset' && (
          <>
            <h1>Set a new password</h1>
            <p className="subtitle">Resetting password for <strong>{email}</strong></p>
            {error && <div className="alert alert-error" role="alert">{error}</div>}
            <form onSubmit={submitReset} noValidate>
              <div className="form-group">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <label htmlFor="newPassword" style={{ margin: 0 }}>New Password</label>
                  <button
                    type="button"
                    className="btn btn-ghost"
                    style={{ fontSize: '0.75rem' }}
                    onClick={() => setShowPassword((s) => !s)}
                  >
                    {showPassword ? 'Hide' : 'Show'}
                  </button>
                </div>
                <input
                  id="newPassword"
                  type={showPassword ? 'text' : 'password'}
                  value={newPassword}
                  onChange={(e) => { setNewPassword(e.target.value); setFieldErrors({}); }}
                  placeholder="At least 8 characters"
                  autoFocus
                  style={{ marginTop: '0.375rem' }}
                  className={fieldErrors.newPassword ? 'input-error' : ''}
                />
                {fieldErrors.newPassword && <div className="field-error">{fieldErrors.newPassword}</div>}
              </div>
              <div className="form-group">
                <label htmlFor="confirmPassword">Confirm New Password</label>
                <input
                  id="confirmPassword"
                  type={showPassword ? 'text' : 'password'}
                  value={confirmPassword}
                  onChange={(e) => { setConfirmPassword(e.target.value); setFieldErrors({}); }}
                  placeholder="Re-enter new password"
                  className={fieldErrors.confirmPassword ? 'input-error' : ''}
                />
                {fieldErrors.confirmPassword && <div className="field-error">{fieldErrors.confirmPassword}</div>}
              </div>
              <button type="submit" className="btn btn-primary" disabled={loading}>
                {loading ? 'Updating…' : 'Update password'}
              </button>
            </form>
            <div className="link-row">
              <button type="button" className="btn btn-ghost" onClick={backToEmail}>
                Use a different email
              </button>
            </div>
          </>
        )}

        {step === 'done' && (
          <>
            <h1>Password updated</h1>
            <p className="subtitle">You can now sign in with your new password.</p>
            <div className="alert alert-success" role="status">
              The password for <strong>{email}</strong> has been changed.
            </div>
            <button type="button" className="btn btn-primary" onClick={() => navigate('/login')}>
              Back to sign in
            </button>
          </>
        )}

        {step !== 'done' && (
          <div className="link-row">
            <span>Remembered it? <Link className="btn btn-ghost" to="/login">Sign in</Link></span>
          </div>
        )}
      </div>
    </div>
  );
}

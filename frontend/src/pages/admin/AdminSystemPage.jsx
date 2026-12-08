import { useState, useEffect } from 'react';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';

export default function AdminSystemPage() {
  const { user } = useAuth();
  const [settings, setSettings] = useState({
    atRiskThreshold: '60',
    masteryThreshold: '80',
    allowSelfRegistration: 'true',
  });
  const [auditLogs, setAuditLogs] = useState([]);
  const [filters, setFilters] = useState({
    action: '',
    performedBy: '',
    entityType: '',
    from: '',
    to: '',
  });
  const [logsLoading, setLogsLoading] = useState(false);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  useEffect(() => {
    let ignore = false;
    Promise.all([api.getSettings(user?.token), api.getAuditLogs(user?.token)])
      .then(([s, logs]) => {
        if (!ignore) {
          if (s) setSettings((prev) => ({ ...prev, ...s }));
          setAuditLogs(logs || []);
          setLoading(false);
        }
      })
      .catch((err) => {
        if (!ignore) {
          setError(err.message || 'Failed to load system configuration');
          setLoading(false);
        }
      });
    return () => { ignore = true; };
  }, [user?.token]);

  const handleSaveSettings = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    setSuccess('');
    try {
      const res = await api.updateSettings(settings, user?.token);
      setSettings((prev) => ({ ...prev, ...res }));
      setSuccess('System thresholds and settings saved successfully!');
      // Refresh audit logs
      const updatedLogs = await api.getAuditLogs(user?.token, filters);
      setAuditLogs(updatedLogs || []);
    } catch (err) {
      setError(err.message || 'Failed to save settings');
    } finally {
      setSaving(false);
    }
  };

  const fetchFilteredLogs = async (nextFilters) => {
    setLogsLoading(true);
    setError('');
    try {
      const logs = await api.getAuditLogs(user?.token, nextFilters);
      setAuditLogs(logs || []);
    } catch (err) {
      setError(err.message || 'Failed to filter audit logs');
    } finally {
      setLogsLoading(false);
    }
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    fetchFilteredLogs(filters);
  };

  const handleResetFilters = () => {
    const empty = { action: '', performedBy: '', entityType: '', from: '', to: '' };
    setFilters(empty);
    fetchFilteredLogs(empty);
  };

  return (
    <Layout>
      <div className="row-between" style={{ marginBottom: '1.5rem' }}>
        <div>
          <h1 className="page-title" style={{ margin: 0 }}>System Thresholds &amp; Audit Logs</h1>
          <p className="muted">Configure diagnostic thresholds and inspect real-time administrative logs</p>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {success && <div className="alert alert-success">{success}</div>}

      <div className="grid-2">
        {/* Settings Form */}
        <div className="panel">
          <h2>Diagnostic Threshold Configuration</h2>
          <form onSubmit={handleSaveSettings}>
            <div className="form-group">
              <label>At-Risk Threshold (% below which students are flagged)</label>
              <input
                type="number"
                min="1"
                max="99"
                required
                value={settings.atRiskThreshold}
                onChange={(e) => setSettings({ ...settings, atRiskThreshold: e.target.value })}
              />
              <span className="muted" style={{ fontSize: '0.75rem' }}>Default: 60%. Students below this will trigger at-risk warnings.</span>
            </div>

            <div className="form-group">
              <label>Mastery Pass Threshold (% required to be Proficient/Mastered)</label>
              <input
                type="number"
                min="1"
                max="100"
                required
                value={settings.masteryThreshold}
                onChange={(e) => setSettings({ ...settings, masteryThreshold: e.target.value })}
              />
              <span className="muted" style={{ fontSize: '0.75rem' }}>Default: 80%. Marks full competency proficiency.</span>
            </div>

            <div className="form-group">
              <label>Allow Student / Instructor Self-Registration</label>
              <select
                value={settings.allowSelfRegistration}
                onChange={(e) => setSettings({ ...settings, allowSelfRegistration: e.target.value })}
              >
                <option value="true">Enabled (Public Registration Open)</option>
                <option value="false">Disabled (Admin Invitation Only)</option>
              </select>
            </div>

            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving Changes…' : 'Save Configurations'}
            </button>
          </form>
        </div>

        {/* Audit Log Overview */}
        <div className="panel">
          <div className="row-between" style={{ marginBottom: '0.75rem' }}>
            <h2 style={{ margin: 0 }}>System Audit Logs ({auditLogs.length})</h2>
          </div>

          <form onSubmit={handleApplyFilters} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(120px, 1fr))', gap: '0.5rem', marginBottom: '0.75rem' }}>
            <input
              type="text"
              placeholder="Action..."
              value={filters.action}
              onChange={(e) => setFilters({ ...filters, action: e.target.value })}
              className="input"
              style={{ padding: '0.25rem 0.5rem', fontSize: '0.8rem' }}
            />
            <input
              type="text"
              placeholder="User email..."
              value={filters.performedBy}
              onChange={(e) => setFilters({ ...filters, performedBy: e.target.value })}
              className="input"
              style={{ padding: '0.25rem 0.5rem', fontSize: '0.8rem' }}
            />
            <input
              type="text"
              placeholder="Entity type..."
              value={filters.entityType}
              onChange={(e) => setFilters({ ...filters, entityType: e.target.value })}
              className="input"
              style={{ padding: '0.25rem 0.5rem', fontSize: '0.8rem' }}
            />
            <input
              type="date"
              title="From date"
              value={filters.from}
              onChange={(e) => setFilters({ ...filters, from: e.target.value })}
              className="input"
              style={{ padding: '0.25rem 0.5rem', fontSize: '0.8rem' }}
            />
            <input
              type="date"
              title="To date"
              value={filters.to}
              onChange={(e) => setFilters({ ...filters, to: e.target.value })}
              className="input"
              style={{ padding: '0.25rem 0.5rem', fontSize: '0.8rem' }}
            />
            <div style={{ display: 'flex', gap: '0.35rem' }}>
              <button type="submit" className="btn btn-primary btn-sm" disabled={logsLoading}>
                {logsLoading ? 'Filtering…' : 'Filter'}
              </button>
              <button type="button" className="btn btn-ghost btn-sm" onClick={handleResetFilters} disabled={logsLoading}>
                Reset
              </button>
            </div>
          </form>

          {loading || logsLoading ? (
            <p className="muted">Loading audit entries…</p>
          ) : auditLogs.length === 0 ? (
            <p className="muted">No audit logs match the current filters.</p>
          ) : (
            <div style={{ maxHeight: '420px', overflowY: 'auto' }}>
              {auditLogs.map((log) => (
                <div key={log.id} className="list-item">
                  <div className="row-between">
                    <div style={{ display: 'flex', gap: '0.35rem', alignItems: 'center' }}>
                      <span className="badge" style={{ fontSize: '0.7rem' }}>{log.action}</span>
                      {log.entityType && (
                        <span className="muted" style={{ fontSize: '0.7rem' }}>{log.entityType}</span>
                      )}
                    </div>
                    <span className="muted" style={{ fontSize: '0.75rem' }}>
                      {new Date(log.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })} · {new Date(log.timestamp).toLocaleDateString()}
                    </span>
                  </div>
                  <div style={{ fontSize: '0.85rem', marginTop: '0.25rem' }}>
                    <strong>{log.performedBy}</strong>: {log.details}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </Layout>
  );
}

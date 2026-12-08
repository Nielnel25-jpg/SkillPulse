import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';

const STATUS_CLASS = { DRAFT: 'badge-gray', PUBLISHED: 'badge-green', CLOSED: 'badge-red' };

export default function AssessmentsPage() {
  const { user } = useAuth();
  const [list, setList] = useState(null);
  const [classes, setClasses] = useState([]);
  const [classFilter, setClassFilter] = useState('ALL');
  const [form, setForm] = useState({ title: '', description: '', dueAt: '', timeLimitMinutes: '', classroomId: '' });
  const [error, setError] = useState('');

  const load = useCallback(() => {
    Promise.all([api.myAssessments(user.token), api.myClasses(user.token)])
      .then(([a, c]) => {
        const classList = c || [];
        setList(a);
        setClasses(classList);
        setForm((prev) => (
          prev.classroomId || classList.length === 0
            ? prev
            : { ...prev, classroomId: String(classList[0].id) }
        ));
      })
      .catch((e) => setError(e.message));
  }, [user.token]);
  useEffect(() => { load(); }, [load]);

  async function create(e) {
    e.preventDefault();
    setError('');
    if (!form.classroomId) {
      setError('Please select a class for this assessment.');
      return;
    }
    try {
      await api.createAssessment({
        title: form.title,
        description: form.description || null,
        dueAt: form.dueAt ? new Date(form.dueAt).toISOString() : null,
        timeLimitMinutes: form.timeLimitMinutes ? Number(form.timeLimitMinutes) : null,
        classroomId: Number(form.classroomId),
      }, user.token);
      setForm((prev) => ({
        title: '',
        description: '',
        dueAt: '',
        timeLimitMinutes: '',
        classroomId: prev.classroomId || (classes[0] ? String(classes[0].id) : ''),
      }));
      load();
    } catch (err) { setError(err.fields ? Object.values(err.fields).join(', ') : err.message); }
  }

  async function remove(id) {
    try { await api.deleteAssessment(id, user.token); load(); } catch (err) { setError(err.message); }
  }

  async function reopen(id) {
    setError('');
    try { await api.setStatus(id, 'PUBLISHED', user.token); load(); } catch (err) { setError(err.message); }
  }

  const filteredList = (list || []).filter((a) => {
    if (classFilter === 'ALL') return true;
    return String(a.classroomId) === classFilter;
  });

  return (
    <Layout>
      <p className="page-title">Assessments</p>
      {error && <div className="alert alert-error">{error}</div>}
      <div className="panel">
        <h2>New assessment</h2>
        {classes.length === 0 ? (
          <p className="muted">
            Every assessment must belong to a class.{' '}
            <Link className="link-btn" to="/classes">Create a class first →</Link>
          </p>
        ) : (
          <form onSubmit={create}>
            <div className="grid-2">
              <div className="form-group"><label>Title</label>
                <input className="input" required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} /></div>
              <div className="form-group"><label>Class</label>
                <select className="input" required value={form.classroomId} onChange={(e) => setForm({ ...form, classroomId: e.target.value })}>
                  <option value="" disabled>Select a class…</option>
                  {classes.map((c) => (
                    <option key={c.id} value={c.id}>{c.name} ({c.code})</option>
                  ))}
                </select></div>
            </div>
            <div className="form-group"><label>Description</label>
              <input className="input" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} /></div>
            <div className="row">
              <div className="form-group"><label>Due (optional)</label>
                <input className="input" type="datetime-local" value={form.dueAt} onChange={(e) => setForm({ ...form, dueAt: e.target.value })} /></div>
              <div className="form-group"><label>Time limit, minutes (optional)</label>
                <input className="input" type="number" min="1" value={form.timeLimitMinutes} onChange={(e) => setForm({ ...form, timeLimitMinutes: e.target.value })} /></div>
            </div>
            <button className="btn btn-primary btn-sm" type="submit">Create draft</button>
          </form>
        )}
      </div>
      <div className="panel">
        <div className="row-between" style={{ marginBottom: '1rem' }}>
          <h2 style={{ margin: 0 }}>Your assessments</h2>
          <select
            className="input"
            style={{ width: 'auto', padding: '0.25rem 0.5rem' }}
            value={classFilter}
            onChange={(e) => setClassFilter(e.target.value)}
          >
            <option value="ALL">All Classes</option>
            {classes.map((c) => (
              <option key={c.id} value={String(c.id)}>{c.name}</option>
            ))}
          </select>
        </div>
        {!list ? <p className="muted">Loading…</p> : filteredList.length === 0 ? <p className="muted">None yet.</p> : filteredList.map((a) => (
          <div className="list-item row-between" key={a.id}>
            <div>
              <strong>{a.title}</strong>{' '}
              <span className={`badge ${STATUS_CLASS[a.status]}`}>{a.status}</span>{' '}
              {a.classroomName && <span className="badge badge-gray">{a.classroomName}</span>}
              <div className="muted">{a.questionCount} questions{a.dueAt ? ` · due ${new Date(a.dueAt).toLocaleString()}` : ''}</div>
            </div>
            <div className="row">
              <Link className="link-btn" to={`/assessments/${a.id}`}>{a.status === 'DRAFT' ? 'Edit' : 'View'}</Link>
              {a.status === 'CLOSED' && <button type="button" className="btn btn-primary btn-sm" onClick={() => reopen(a.id)}>Reopen</button>}
              {a.status === 'DRAFT' && <button type="button" className="btn btn-danger btn-sm" onClick={() => remove(a.id)}>Delete</button>}
            </div>
          </div>
        ))}
      </div>
    </Layout>
  );
}

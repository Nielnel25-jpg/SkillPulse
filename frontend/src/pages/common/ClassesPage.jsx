import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import { useConfirm } from '../../hooks/useConfirm.js';
import Layout from '../../components/Layout.jsx';

function InstructorClasses({ user }) {
  const confirm = useConfirm();
  const [classes, setClasses] = useState(null);
  const [form, setForm] = useState({ name: '', code: '', description: '' });
  const [selectedClass, setSelectedClass] = useState(null);
  const [loadingRoster, setLoadingRoster] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const load = useCallback(() => {
    api.myClasses(user.token)
      .then(setClasses)
      .catch((e) => setError(e.message || 'Failed to load classes'));
  }, [user.token]);

  useEffect(() => {
    load();
  }, [load]);

  async function handleCreate(e) {
    e.preventDefault();
    setError('');
    setSuccess('');
    try {
      const created = await api.createClass(
        {
          name: form.name.trim(),
          code: form.code.trim() || null,
          description: form.description.trim() || null,
        },
        user.token
      );
      setForm({ name: '', code: '', description: '' });
      setSuccess(`Created class "${created.name}" (Code: ${created.code}).`);
      load();
    } catch (err) {
      setError(err.fields ? Object.values(err.fields).join(', ') : (err.message || 'Failed to create class'));
    }
  }

  async function openRoster(id) {
    setError('');
    setLoadingRoster(true);
    try {
      const detail = await api.getClass(id, user.token);
      setSelectedClass(detail);
    } catch (err) {
      setError(err.message || 'Failed to load class roster');
    } finally {
      setLoadingRoster(false);
    }
  }

  async function handleDelete(c) {
    const ok = await confirm({
      title: 'Delete class?',
      message: `Delete class "${c.name}"? Enrolled students will be removed and linked assessments will become unassigned.`,
      confirmLabel: 'Delete class',
      danger: true,
    });
    if (!ok) return;
    setError('');
    setSuccess('');
    try {
      await api.deleteClass(c.id, user.token);
      setSuccess(`Class "${c.name}" deleted.`);
      if (selectedClass?.id === c.id) setSelectedClass(null);
      load();
    } catch (err) {
      setError(err.message || 'Failed to delete class');
    }
  }

  async function handleRemoveStudent(studentId, fullName) {
    if (!selectedClass) return;
    const ok = await confirm({
      title: 'Remove student?',
      message: `Remove ${fullName} from ${selectedClass.name}?`,
      confirmLabel: 'Remove',
      danger: true,
    });
    if (!ok) return;
    setError('');
    setSuccess('');
    try {
      await api.removeStudentFromClass(selectedClass.id, studentId, user.token);
      setSuccess(`${fullName} removed from ${selectedClass.name}.`);
      await openRoster(selectedClass.id);
      load();
    } catch (err) {
      setError(err.message || 'Failed to remove student');
    }
  }

  function copyCode(code) {
    navigator.clipboard?.writeText(code).then(
      () => setSuccess(`Copied join code ${code} to clipboard.`),
      () => setSuccess(`Join code: ${code}`)
    );
  }

  return (
    <>
      <p className="page-title">My Classes</p>
      {error && <div className="alert alert-error">{error}</div>}
      {success && <div className="alert alert-success">{success}</div>}

      <div className="panel">
        <h2>Create New Class</h2>
        <form onSubmit={handleCreate}>
          <div className="grid-2">
            <div className="form-group">
              <label>Class Name</label>
              <input
                className="input"
                required
                placeholder="e.g. CS 101: Intro to Algorithms"
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
              />
            </div>
            <div className="form-group">
              <label>Join Code <span className="muted">(optional — auto-generated if blank)</span></label>
              <input
                className="input"
                placeholder="e.g. CS101A"
                value={form.code}
                onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })}
              />
            </div>
          </div>
          <div className="form-group">
            <label>Description <span className="muted">(optional)</span></label>
            <input
              className="input"
              placeholder="Section schedule, syllabus focus, or cohort details"
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
            />
          </div>
          <button className="btn btn-primary btn-sm" type="submit">Create Class</button>
        </form>
      </div>

      <div className="panel">
        <h2>Your Classes ({classes?.length ?? 0})</h2>
        {!classes ? (
          <p className="muted">Loading classes…</p>
        ) : classes.length === 0 ? (
          <p className="muted">No classes created yet. Create your first class above.</p>
        ) : (
          classes.map((c) => (
            <div className="list-item row-between" key={c.id}>
              <div>
                <div className="row" style={{ gap: '0.5rem' }}>
                  <strong>{c.name}</strong>
                  <span className="muted" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                    Code: <span className="badge">{c.code}</span>
                  </span>
                  <span className="muted" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                    Status:{' '}
                    <span className={`badge ${c.active ? 'badge-green' : 'badge-gray'}`}>
                      {c.active ? 'ACTIVE' : 'ARCHIVED'}
                    </span>
                  </span>
                </div>
                {c.description && <div className="muted" style={{ marginTop: '0.2rem' }}>{c.description}</div>}
                <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.2rem' }}>
                  {c.studentCount} student{c.studentCount === 1 ? '' : 's'} · {c.assessmentCount} assessment{c.assessmentCount === 1 ? '' : 's'}
                </div>
              </div>
              <div className="row">
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => copyCode(c.code)}>
                  Copy Code
                </button>
                <button type="button" className="btn btn-primary btn-sm" onClick={() => openRoster(c.id)}>
                  Roster
                </button>
                <button type="button" className="btn btn-danger btn-sm" onClick={() => handleDelete(c)}>
                  Delete
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      {(loadingRoster || selectedClass) && (
        <div className="panel" style={{ border: '2px solid var(--primary)' }}>
          <div className="row-between" style={{ marginBottom: '0.75rem' }}>
            <h2 style={{ margin: 0, display: 'inline-flex', alignItems: 'center', gap: '0.45rem', flexWrap: 'wrap' }}>
              <span>Roster: {selectedClass?.name || 'Loading…'}</span>
              {selectedClass && (
                <span className="muted" style={{ fontWeight: 500, display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                  Code: <span className="badge">{selectedClass.code}</span>
                </span>
              )}
            </h2>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={async () => {
                const ok = await confirm({
                  title: 'Close roster?',
                  message: 'Close the class roster panel?',
                  confirmLabel: 'Close',
                });
                if (ok) setSelectedClass(null);
              }}
            >
              ✕ Close
            </button>
          </div>
          {loadingRoster ? (
            <p className="muted">Loading enrolled students…</p>
          ) : !selectedClass?.students?.length ? (
            <p className="muted">No students enrolled yet. Share join code <strong>{selectedClass?.code}</strong> with your students.</p>
          ) : (
            selectedClass.students.map((s) => (
              <div className="list-item row-between" key={s.studentId}>
                <div>
                  <strong>{s.fullName}</strong>
                  <div className="muted">
                    {s.email}
                    {s.studentNumber && ` · ID: ${s.studentNumber}`}
                    {` · Joined ${new Date(s.enrolledAt).toLocaleDateString()}`}
                  </div>
                </div>
                <button
                  type="button"
                  className="btn btn-danger btn-sm"
                  onClick={() => handleRemoveStudent(s.studentId, s.fullName)}
                >
                  Remove
                </button>
              </div>
            ))
          )}
        </div>
      )}
    </>
  );
}

function StudentClasses({ user }) {
  const confirm = useConfirm();
  const [enrolled, setEnrolled] = useState(null);
  const [available, setAvailable] = useState(null);
  const [joinCode, setJoinCode] = useState('');
  const [enrollingClassId, setEnrollingClassId] = useState(null);
  const [enrollCode, setEnrollCode] = useState('');
  const [search, setSearch] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const load = useCallback(() => {
    Promise.all([api.enrolledClasses(user.token), api.availableClasses(user.token)])
      .then(([enr, avail]) => {
        setEnrolled(enr);
        setAvailable(avail);
      })
      .catch((e) => setError(e.message || 'Failed to load classes'));
  }, [user.token]);

  useEffect(() => {
    load();
  }, [load]);

  async function handleJoinByCode(e) {
    e.preventDefault();
    setError('');
    setSuccess('');
    try {
      const joined = await api.enrollByCode(joinCode.trim(), user.token);
      setJoinCode('');
      setSuccess(`Enrolled in ${joined.name} (${joined.code})!`);
      load();
    } catch (err) {
      setError(err.message || 'Could not join class');
    }
  }

  function startEnroll(c) {
    setError('');
    setSuccess('');
    setEnrollingClassId(c.id);
    setEnrollCode('');
  }

  async function handleEnrollSubmit(e, c) {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!enrollCode.trim()) {
      setError('Please enter the class join code.');
      return;
    }
    try {
      await api.enrollInClass(c.id, enrollCode.trim(), user.token);
      setEnrollingClassId(null);
      setEnrollCode('');
      setSuccess(`Enrolled in ${c.name}!`);
      load();
    } catch (err) {
      setError(err.message || 'Could not enroll in class');
    }
  }

  async function handleUnenroll(c) {
    const ok = await confirm({
      title: 'Unenroll from class?',
      message: `Unenroll from "${c.name}"?`,
      confirmLabel: 'Unenroll',
      danger: true,
    });
    if (!ok) return;
    setError('');
    setSuccess('');
    try {
      await api.unenrollFromClass(c.id, user.token);
      setSuccess(`Unenrolled from ${c.name}.`);
      load();
    } catch (err) {
      setError(err.message || 'Failed to unenroll');
    }
  }

  const filteredAvailable = (available || []).filter((c) => {
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      c.name.toLowerCase().includes(q) ||
      c.instructorName.toLowerCase().includes(q)
    );
  });

  return (
    <>
      <p className="page-title">Classes &amp; Enrollment</p>
      {error && <div className="alert alert-error">{error}</div>}
      {success && <div className="alert alert-success">{success}</div>}

      <div className="panel">
        <h2>Join a Class by Code</h2>
        <form onSubmit={handleJoinByCode} className="row">
          <input
            className="input"
            style={{ flex: 1, minWidth: '200px' }}
            required
            placeholder="Enter class join code (e.g. CS101A)"
            value={joinCode}
            onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
          />
          <button type="submit" className="btn btn-primary btn-sm">Join Class</button>
        </form>
      </div>

      <div className="panel">
        <h2>My Enrolled Classes ({enrolled?.length ?? 0})</h2>
        {!enrolled ? (
          <p className="muted">Loading…</p>
        ) : enrolled.length === 0 ? (
          <p className="muted">You are not enrolled in any classes yet.</p>
        ) : (
          enrolled.map((c) => (
            <div className="list-item row-between" key={c.id}>
              <div>
                <div className="row" style={{ gap: '0.5rem' }}>
                  <strong>{c.name}</strong>
                  <span className="muted" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                    Code: <span className="badge">{c.code}</span>
                  </span>
                  {!c.active && (
                    <span className="muted" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                      Status: <span className="badge badge-gray">ARCHIVED</span>
                    </span>
                  )}
                </div>
                {c.description && <div className="muted" style={{ marginTop: '0.2rem' }}>{c.description}</div>}
                <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.2rem' }}>
                  Instructor: {c.instructorName} · {c.assessmentCount} assessment{c.assessmentCount === 1 ? '' : 's'}
                </div>
              </div>
              <div className="row">
                <Link className="btn btn-primary btn-sm" to={`/classes/${c.id}`}>
                  Open Dashboard
                </Link>
                <button type="button" className="btn btn-danger btn-sm" onClick={() => handleUnenroll(c)}>
                  Unenroll
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      <div className="panel">
        <div className="row-between" style={{ marginBottom: '1rem' }}>
          <h2 style={{ margin: 0 }}>Browse Available Classes</h2>
          <input
            className="input"
            style={{ width: '240px', padding: '0.35rem 0.6rem' }}
            placeholder="Search by name or instructor..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
        {!available ? (
          <p className="muted">Loading…</p>
        ) : filteredAvailable.length === 0 ? (
          <p className="muted">No matching classes found.</p>
        ) : (
          filteredAvailable.map((c) => (
            <div className="list-item row-between" key={c.id}>
              <div>
                <div className="row" style={{ gap: '0.5rem' }}>
                  <strong>{c.name}</strong>
                  {!c.active && (
                    <span className="muted" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                      Status: <span className="badge badge-gray">ARCHIVED</span>
                    </span>
                  )}
                </div>
                {c.description && <div className="muted" style={{ marginTop: '0.2rem' }}>{c.description}</div>}
                <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.2rem' }}>
                  Instructor: {c.instructorName} · {c.studentCount} enrolled · {c.assessmentCount} assessment{c.assessmentCount === 1 ? '' : 's'}
                </div>
              </div>
              {c.enrolled ? (
                <div className="row">
                  <span className="badge badge-green">Enrolled</span>
                  <Link className="link-btn" to={`/classes/${c.id}`}>Open Dashboard →</Link>
                </div>
              ) : enrollingClassId === c.id ? (
                <form className="row" onSubmit={(e) => handleEnrollSubmit(e, c)}>
                  <input
                    className="input"
                    style={{ width: '165px', padding: '0.38rem 0.6rem' }}
                    required
                    autoFocus
                    placeholder="Enter class code"
                    value={enrollCode}
                    onChange={(e) => setEnrollCode(e.target.value.toUpperCase())}
                  />
                  <button type="submit" className="btn btn-primary btn-sm">Join</button>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => { setEnrollingClassId(null); setEnrollCode(''); }}
                  >
                    Cancel
                  </button>
                </form>
              ) : (
                <button type="button" className="btn btn-primary btn-sm" onClick={() => startEnroll(c)}>
                  Enroll
                </button>
              )}
            </div>
          ))
        )}
      </div>
    </>
  );
}

export default function ClassesPage() {
  const { user } = useAuth();
  return (
    <Layout>
      {user?.role === 'INSTRUCTOR' && <InstructorClasses user={user} />}
      {user?.role === 'STUDENT' && <StudentClasses user={user} />}
    </Layout>
  );
}

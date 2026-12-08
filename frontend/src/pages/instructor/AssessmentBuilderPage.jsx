import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import { useConfirm } from '../../hooks/useConfirm.js';
import Layout from '../../components/Layout.jsx';

const BLANK = { text: '', questionType: 'MULTIPLE_CHOICE', options: ['', ''], correctIndex: 0, points: 1, skillId: '' };

function buildQuestionPayload(form) {
  return form.questionType === 'SHORT_ANSWER'
    ? {
        text: form.text,
        questionType: 'SHORT_ANSWER',
        points: Number(form.points) || 1,
        skillId: Number(form.skillId),
      }
    : {
        text: form.text,
        questionType: 'MULTIPLE_CHOICE',
        options: form.options,
        correctIndex: form.correctIndex,
        points: Number(form.points) || 1,
        skillId: Number(form.skillId),
      };
}

export default function AssessmentBuilderPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const confirm = useConfirm();
  const [assessment, setAssessment] = useState(null);
  const [skills, setSkills] = useState([]);
  const [q, setQ] = useState(BLANK);
  const [editingId, setEditingId] = useState(null);
  const [editQ, setEditQ] = useState(BLANK);
  const [newSkill, setNewSkill] = useState('');
  const [error, setError] = useState('');

  const load = useCallback(() => {
    Promise.all([api.getAssessment(id, user.token), api.getSkills(user.token)])
      .then(([a, s]) => { setAssessment(a); setSkills(s); })
      .catch((e) => setError(e.message));
  }, [id, user.token]);
  useEffect(() => { load(); }, [load]);

  const guard = (fn) => async (...args) => {
    setError('');
    try { await fn(...args); } catch (err) { setError(err.fields ? Object.values(err.fields).join(', ') : err.message); }
  };

  const addSkill = guard(async (e) => {
    e.preventDefault();
    const s = await api.createSkill({ name: newSkill }, user.token);
    setNewSkill('');
    setSkills((prev) => [...prev, s].sort((a, b) => a.name.localeCompare(b.name)));
    setQ((prev) => ({ ...prev, skillId: s.id }));
    if (editingId !== null) setEditQ((prev) => ({ ...prev, skillId: s.id }));
  });

  const addQuestion = guard(async (e) => {
    e.preventDefault();
    const a = await api.addQuestion(id, buildQuestionPayload(q), user.token);
    setAssessment(a);
    setQ({ ...BLANK, questionType: q.questionType, skillId: q.skillId });
  });

  const startEdit = (qq) => {
    setError('');
    setEditingId(qq.id);
    const hasOptions = Array.isArray(qq.options) && qq.options.length >= 2;
    setEditQ({
      text: qq.text || '',
      questionType: qq.questionType || 'MULTIPLE_CHOICE',
      options: hasOptions ? [...qq.options] : ['', ''],
      correctIndex: hasOptions && qq.correctIndex >= 0 && qq.correctIndex < qq.options.length ? qq.correctIndex : 0,
      points: qq.points || 1,
      skillId: qq.skillId ?? '',
    });
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditQ(BLANK);
  };

  const saveEdit = guard(async (e) => {
    e.preventDefault();
    const a = await api.updateQuestion(id, editingId, buildQuestionPayload(editQ), user.token);
    setAssessment(a);
    setEditingId(null);
    setEditQ(BLANK);
  });

  const removeQuestion = guard(async (qid) => {
    setAssessment(await api.removeQuestion(id, qid, user.token));
    if (editingId === qid) cancelEdit();
  });
  const setStatus = guard(async (status) => {
    setAssessment(await api.setStatus(id, status, user.token));
    if (status !== 'DRAFT') cancelEdit();
  });

  const setOptionFor = (setter) => (i, v) =>
    setter((prev) => ({ ...prev, options: prev.options.map((o, j) => (j === i ? v : o)) }));
  const addOptionFor = (setter) => () =>
    setter((prev) => (prev.options.length < 6 ? { ...prev, options: [...prev.options, ''] } : prev));
  const dropOptionFor = (setter) => (i) =>
    setter((prev) => (prev.options.length > 2
      ? {
          ...prev,
          options: prev.options.filter((_, j) => j !== i),
          correctIndex: prev.correctIndex === i ? 0 : prev.correctIndex > i ? prev.correctIndex - 1 : prev.correctIndex,
        }
      : prev));

  const setOption = setOptionFor(setQ);
  const addOption = addOptionFor(setQ);
  const dropOption = dropOptionFor(setQ);

  const setEditOption = setOptionFor(setEditQ);
  const addEditOption = addOptionFor(setEditQ);
  const dropEditOption = dropOptionFor(setEditQ);

  if (!assessment) return <Layout>{error ? <div className="alert alert-error">{error}</div> : <p className="muted">Loading…</p>}</Layout>;
  const draft = assessment.status === 'DRAFT';

  return (
    <Layout>
      <div className="row-between">
        <p className="page-title">
          {assessment.title}{' '}
          <span className="badge">{assessment.status}</span>{' '}
          {assessment.classroomName && <span className="badge badge-gray">{assessment.classroomName}</span>}
        </p>
        <div className="row">
          {draft && <button type="button" className="btn btn-primary btn-sm" onClick={() => setStatus('PUBLISHED')}>Publish</button>}
          {assessment.status === 'PUBLISHED' && (
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={async () => {
                const ok = await confirm({
                  title: 'Close assessment?',
                  message: `Close "${assessment.title}"? Students will not be able to submit until you reopen it.`,
                  confirmLabel: 'Close assessment',
                  danger: true,
                });
                if (ok) setStatus('CLOSED');
              }}
            >
              Close
            </button>
          )}
          {assessment.status === 'CLOSED' && <button type="button" className="btn btn-primary btn-sm" onClick={() => setStatus('PUBLISHED')}>Reopen</button>}
        </div>
      </div>
      {error && <div className="alert alert-error">{error}</div>}

      <div className="panel">
        <h2>Questions ({assessment.questions.length})</h2>
        {assessment.questions.length === 0 && <p className="muted">No questions yet.</p>}
        {assessment.questions.map((qq, n) => (
          <div className="list-item" key={qq.id}>
            {draft && editingId === qq.id ? (
              <form onSubmit={saveEdit} style={{ padding: '0.5rem 0' }}>
                <div className="row-between" style={{ marginBottom: '0.75rem' }}>
                  <strong>Editing question {n + 1}</strong>
                  <button type="button" className="btn btn-ghost btn-sm" onClick={cancelEdit}>Cancel</button>
                </div>
                <div className="form-group">
                  <label>Question Type</label>
                  <select
                    className="input"
                    value={editQ.questionType}
                    onChange={(e) => {
                      const nextType = e.target.value;
                      setEditQ((prev) => ({
                        ...prev,
                        questionType: nextType,
                        options: nextType === 'MULTIPLE_CHOICE' && prev.options.length < 2 ? ['', ''] : prev.options,
                        correctIndex: nextType === 'MULTIPLE_CHOICE' && (prev.correctIndex < 0 || prev.correctIndex >= Math.max(prev.options.length, 2))
                          ? 0
                          : prev.correctIndex,
                      }));
                    }}
                  >
                    <option value="MULTIPLE_CHOICE">Multiple Choice</option>
                    <option value="SHORT_ANSWER">Short Answer (Manual Grading)</option>
                  </select>
                </div>
                <div className="form-group">
                  <label>Question</label>
                  <input className="input" required value={editQ.text} onChange={(e) => setEditQ({ ...editQ, text: e.target.value })} />
                </div>
                {editQ.questionType !== 'SHORT_ANSWER' && (
                  <>
                    <label className="muted">Options (select the correct one)</label>
                    {editQ.options.map((o, i) => (
                      <div className="row" key={i} style={{ marginBottom: '0.4rem' }}>
                        <input
                          type="radio"
                          name={`edit-correct-${qq.id}`}
                          checked={editQ.correctIndex === i}
                          onChange={() => setEditQ({ ...editQ, correctIndex: i })}
                          aria-label={`Option ${i + 1} is correct`}
                        />
                        <input
                          className="input"
                          style={{ flex: 1, width: 'auto' }}
                          required
                          value={o}
                          onChange={(e) => setEditOption(i, e.target.value)}
                        />
                        {editQ.options.length > 2 && (
                          <button type="button" className="btn btn-ghost btn-sm" onClick={() => dropEditOption(i)}>✕</button>
                        )}
                      </div>
                    ))}
                    {editQ.options.length < 6 && (
                      <button type="button" className="btn btn-ghost btn-sm" onClick={addEditOption}>+ option</button>
                    )}
                  </>
                )}
                <div className="row" style={{ marginTop: '1rem' }}>
                  <div className="form-group" style={{ flex: 1 }}>
                    <label>Skill / topic</label>
                    <select className="input" required value={editQ.skillId} onChange={(e) => setEditQ({ ...editQ, skillId: e.target.value })}>
                      <option value="">Select…</option>
                      {skills.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                    </select>
                  </div>
                  <div className="form-group" style={{ width: 90 }}>
                    <label>Points</label>
                    <input className="input" type="number" min="1" value={editQ.points} onChange={(e) => setEditQ({ ...editQ, points: e.target.value })} />
                  </div>
                </div>
                <div className="row">
                  <button className="btn btn-primary btn-sm" type="submit">Save changes</button>
                  <button className="btn btn-ghost btn-sm" type="button" onClick={cancelEdit}>Cancel</button>
                </div>
              </form>
            ) : (
              <>
                <div className="row-between">
                  <div>
                    <strong>{n + 1}. {qq.text}</strong>{' '}
                    <span className="badge badge-gray">{qq.questionType === 'SHORT_ANSWER' ? 'Short Answer' : 'Multiple Choice'}</span>
                  </div>
                  {draft && (
                    <div className="row">
                      <button type="button" className="btn btn-ghost btn-sm" onClick={() => startEdit(qq)}>Edit</button>
                      <button type="button" className="btn btn-danger btn-sm" onClick={() => removeQuestion(qq.id)}>Remove</button>
                    </div>
                  )}
                </div>
                <div className="muted">Skill: {qq.skillName} · {qq.points} pt{qq.points > 1 ? 's' : ''}</div>
                {qq.questionType !== 'SHORT_ANSWER' && qq.options?.length > 0 && (
                  <ul style={{ margin: '0.4rem 0 0 1.2rem', fontSize: '0.875rem' }}>
                    {qq.options.map((o, i) => <li key={i} style={i === qq.correctIndex ? { color: 'var(--success)', fontWeight: 600 } : undefined}>{o}</li>)}
                  </ul>
                )}
              </>
            )}
          </div>
        ))}
      </div>

      {draft && (
        <div className="grid-2">
          <div className="panel">
            <h2>Add question</h2>
            <form onSubmit={addQuestion}>
              <div className="form-group">
                <label>Question Type</label>
                <select
                  className="input"
                  value={q.questionType}
                  onChange={(e) => setQ({ ...q, questionType: e.target.value })}
                >
                  <option value="MULTIPLE_CHOICE">Multiple Choice</option>
                  <option value="SHORT_ANSWER">Short Answer (Manual Grading)</option>
                </select>
              </div>
              <div className="form-group"><label>Question</label>
                <input className="input" required value={q.text} onChange={(e) => setQ({ ...q, text: e.target.value })} /></div>
              {q.questionType !== 'SHORT_ANSWER' && (
                <>
                  <label className="muted">Options (select the correct one)</label>
                  {q.options.map((o, i) => (
                    <div className="row" key={i} style={{ marginBottom: '0.4rem' }}>
                      <input type="radio" name="correct" checked={q.correctIndex === i} onChange={() => setQ({ ...q, correctIndex: i })} aria-label={`Option ${i + 1} is correct`} />
                      <input className="input" style={{ flex: 1, width: 'auto' }} required value={o} onChange={(e) => setOption(i, e.target.value)} />
                      {q.options.length > 2 && <button type="button" className="btn btn-ghost btn-sm" onClick={() => dropOption(i)}>✕</button>}
                    </div>
                  ))}
                  {q.options.length < 6 && <button type="button" className="btn btn-ghost btn-sm" onClick={addOption}>+ option</button>}
                </>
              )}
              <div className="row" style={{ marginTop: '1rem' }}>
                <div className="form-group" style={{ flex: 1 }}><label>Skill / topic</label>
                  <select className="input" required value={q.skillId} onChange={(e) => setQ({ ...q, skillId: e.target.value })}>
                    <option value="">Select…</option>
                    {skills.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </select></div>
                <div className="form-group" style={{ width: 90 }}><label>Points</label>
                  <input className="input" type="number" min="1" value={q.points} onChange={(e) => setQ({ ...q, points: e.target.value })} /></div>
              </div>
              <button className="btn btn-primary btn-sm" type="submit">Add question</button>
            </form>
          </div>
          <div className="panel">
            <h2>New skill / topic</h2>
            <form onSubmit={addSkill} className="row">
              <input className="input" style={{ flex: 1, width: 'auto' }} required placeholder="e.g. Quadratic equations" value={newSkill} onChange={(e) => setNewSkill(e.target.value)} />
              <button className="btn btn-primary btn-sm" type="submit">Add</button>
            </form>
            <p className="muted" style={{ marginTop: '0.75rem' }}>Every question is tagged with a skill; mastery is computed per skill.</p>
          </div>
        </div>
      )}
    </Layout>
  );
}

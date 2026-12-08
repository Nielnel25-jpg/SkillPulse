import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';

export default function ResultPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const [result, setResult] = useState(null);
  const [assessment, setAssessment] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    Promise.all([api.myResult(id, user.token), api.getAssessment(id, user.token)])
      .then(([r, a]) => { setResult(r); setAssessment(a); })
      .catch((e) => setError(e.message));
  }, [id, user.token]);

  if (!result) return <Layout>{error ? <div className="alert alert-error">{error}</div> : <p className="muted">Loading…</p>}</Layout>;
  const optionsOf = (qid) => assessment?.questions.find((q) => q.id === qid)?.options ?? [];

  return (
    <Layout>
      <p className="page-title">{result.assessmentTitle}</p>
      <div className="panel">
        <div className="muted">Your score</div>
        <div className="stat">{result.score} / {result.maxScore} <span className="muted">({result.percent}%)</span></div>
      </div>
      {result.review.map((r, n) => {
        const isShortAnswer = r.questionType === 'SHORT_ANSWER';
        return (
          <div className="panel" key={r.questionId}>
            <div className="row-between" style={{ marginBottom: '0.6rem' }}>
              <p><strong>{n + 1}. {r.text}</strong> <span className="badge badge-gray">{r.skillName}</span></p>
              <span className="muted" style={{ fontSize: '0.8rem' }}>{r.pointsAwarded}/{r.points} pts</span>
            </div>

            {isShortAnswer ? (
              <div style={{ padding: '0.75rem', borderRadius: '6px', background: 'var(--bg)', border: '1px solid var(--border)' }}>
                <div className="muted" style={{ fontSize: '0.75rem', marginBottom: '0.25rem' }}>Your response:</div>
                <div>{r.studentResponseText ? r.studentResponseText : <span className="muted">Not answered.</span>}</div>
              </div>
            ) : (
              <>
                {optionsOf(r.questionId).map((o, i) => {
                  const cls = i === r.correctIndex ? 'correct' : i === r.selectedIndex ? 'wrong' : '';
                  return <div key={i} className={`option ${cls}`} style={{ cursor: 'default' }}>{o}{i === r.selectedIndex ? ' (your answer)' : ''}</div>;
                })}
                {r.selectedIndex === null && <p className="muted">Not answered.</p>}
              </>
            )}

            {r.instructorFeedback && (
              <div className="alert alert-success" style={{ marginTop: '0.75rem', marginBottom: 0 }}>
                <strong>Instructor feedback:</strong> {r.instructorFeedback}
              </div>
            )}
          </div>
        );
      })}
      <div className="row" style={{ gap: '1.25rem' }}>
        {assessment?.classroomId && (
          <Link className="link-btn" to={`/classes/${assessment.classroomId}`}>
            ← Back to {assessment.classroomName}
          </Link>
        )}
        <Link className="link-btn" to="/dashboard">← Back to dashboard</Link>
      </div>
    </Layout>
  );
}

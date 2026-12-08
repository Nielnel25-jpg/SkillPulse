import { useEffect, useState } from 'react';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import { useConfirm } from '../../hooks/useConfirm.js';
import Layout from '../../components/Layout.jsx';
import MasteryBars from '../../components/MasteryBars.jsx';

function toCsv(students) {
  const rows = [
    ['Student', 'Points earned', 'Points possible', 'Percent', 'At risk'],
    ...students.map((s) => [s.fullName, s.earned, s.possible, s.percent, s.atRisk ? 'yes' : 'no']),
  ];
  return rows.map((r) => r.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(',')).join('\n');
}

export default function AnalyticsPage() {
  const { user } = useAuth();
  const confirm = useConfirm();
  const [threshold, setThreshold] = useState(null);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  // Drill-down student state (FE-12, FE-19)
  const [selectedStudentId, setSelectedStudentId] = useState(null);
  const [drilldown, setDrilldown] = useState(null);
  const [loadingDrilldown, setLoadingDrilldown] = useState(false);
  const [feedbackSuccess, setFeedbackSuccess] = useState('');

  // Manual grading state: { [answerId]: { points: number, feedback: string } }
  const [gradeInputs, setGradeInputs] = useState({});

  useEffect(() => {
    let ignore = false;
    api.analytics(threshold, user?.token)
      .then((d) => {
        if (!ignore) {
          setData(d);
          setError('');
        }
      })
      .catch((e) => { if (!ignore) setError(e.message); });
    return () => { ignore = true; };
  }, [threshold, user?.token]);

  const loadStudentDrilldown = async (studentId) => {
    setSelectedStudentId(studentId);
    setLoadingDrilldown(true);
    setFeedbackSuccess('');
    setError('');
    try {
      const res = await api.getStudentDrilldown(studentId, user?.token);
      setDrilldown(res);
      const inputs = {};
      res.submissions?.forEach((sub) => {
        sub.review?.forEach((item) => {
          if (item.answerId) {
            inputs[item.answerId] = {
              points: item.pointsAwarded,
              feedback: item.instructorFeedback || '',
            };
          }
        });
      });
      setGradeInputs(inputs);
    } catch (err) {
      setError(err.message || 'Failed to load student drill-down');
    } finally {
      setLoadingDrilldown(false);
    }
  };

  const handleSaveFeedback = async (answerId) => {
    const input = gradeInputs[answerId];
    if (!input) return;
    setError('');
    setFeedbackSuccess('');
    try {
      await api.gradeAnswerFeedback(
        answerId,
        { pointsAwarded: Number(input.points), feedback: input.feedback },
        user?.token
      );
      setFeedbackSuccess('Feedback and score saved successfully!');
      // Refresh drilldown and analytics
      const updated = await api.getStudentDrilldown(selectedStudentId, user?.token);
      setDrilldown(updated);
      const updatedAnalytics = await api.analytics(threshold, user?.token);
      setData(updatedAnalytics);
    } catch (err) {
      setError(err.message || 'Failed to save grading feedback');
    }
  };

  function exportCsv() {
    if (!data?.students) return;
    const url = URL.createObjectURL(new Blob([toCsv(data.students)], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = 'class-performance.csv';
    a.click();
    URL.revokeObjectURL(url);
  }

  return (
    <Layout>
      <div className="row-between">
        <p className="page-title">Class Performance Analytics</p>
        <button className="btn btn-ghost btn-sm" disabled={!data?.students?.length} onClick={exportCsv}>
          📥 Export Class CSV
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="panel">
        <h2>Topics Ranked Weakest → Strongest</h2>
        {data ? <MasteryBars items={data.skills} /> : <p className="muted">Loading…</p>}
      </div>

      <div className="panel">
        <div className="row-between" style={{ marginBottom: '1rem' }}>
          <h2 style={{ margin: 0 }}>Enrolled Students ({data?.students?.length ?? 0})</h2>
          <div className="row">
            <label className="muted">
              At-risk threshold below:{' '}
              <input
                className="input"
                style={{ width: 65, display: 'inline-block' }}
                type="number"
                min="0"
                max="100"
                value={threshold ?? data?.threshold ?? 60}
                onChange={(e) => setThreshold(e.target.value === '' ? null : Number(e.target.value))}
              />%
            </label>
          </div>
        </div>

        {!data ? (
          <p className="muted">Loading student metrics…</p>
        ) : data.students.length === 0 ? (
          <p className="muted">No students enrolled in your classes yet.</p>
        ) : (
          <div>
            {data.students.map((s) => (
              <div
                key={s.studentId}
                className="list-item row-between"
                style={{
                  cursor: 'pointer',
                  padding: '0.75rem',
                  borderRadius: '6px',
                  background: selectedStudentId === s.studentId ? 'var(--border)' : 'transparent',
                }}
                onClick={() => loadStudentDrilldown(s.studentId)}
              >
                <div>
                  <strong>{s.fullName}</strong>
                  <div className="muted" style={{ fontSize: '0.75rem' }}>Click to view mastery breakdown &amp; manual feedback →</div>
                </div>
                <div className="row">
                  {s.possible > 0 ? (
                    <>
                      <span className="muted">{s.earned}/{s.possible} pts</span>
                      <span className={`badge ${s.atRisk ? 'badge-red' : 'badge-green'}`}>
                        {s.percent}%{s.atRisk ? ' · at risk' : ''}
                      </span>
                    </>
                  ) : (
                    <span className="badge badge-gray">No submissions yet</span>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Student Drill-Down & Feedback Panel (FE-12, FE-19) */}
      {selectedStudentId && (
        <div className="panel" style={{ border: '2px solid var(--primary)' }}>
          <div className="row-between">
            <h2>Student Mastery Drill-Down: {drilldown?.fullName || 'Loading…'}</h2>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={async () => {
                const ok = await confirm({
                  title: 'Close drill-down?',
                  message: 'Close the student mastery drill-down panel?',
                  confirmLabel: 'Close',
                });
                if (ok) setSelectedStudentId(null);
              }}
            >
              ✕ Close
            </button>
          </div>

          {feedbackSuccess && <div className="alert alert-success">{feedbackSuccess}</div>}

          {loadingDrilldown ? (
            <p className="muted">Loading student diagnostic profile…</p>
          ) : drilldown ? (
            <div>
              <div className="muted" style={{ marginBottom: '1rem' }}>
                {drilldown.email} {drilldown.studentNumber && `· Student Number: ${drilldown.studentNumber}`}
              </div>

              <h3>Competency Mastery Breakdown</h3>
              <div style={{ margin: '0.75rem 0 1.5rem 0' }}>
                {drilldown.mastery?.length > 0 ? (
                  <MasteryBars items={drilldown.mastery} />
                ) : (
                  <p className="muted">No competency data yet.</p>
                )}
              </div>

              <h3>Submission Review &amp; Instructor Grading Feedback</h3>
              {drilldown.submissions?.length === 0 ? (
                <p className="muted">No submissions for this instructor.</p>
              ) : (
                drilldown.submissions?.map((sub) => (
                  <div key={sub.id} style={{ marginTop: '1rem', borderTop: '1px solid var(--border)', paddingTop: '0.75rem' }}>
                    <div className="row-between">
                      <strong>{sub.assessmentTitle}</strong>
                      <span className="badge">{sub.score}/{sub.maxScore} pts ({sub.percent}%)</span>
                    </div>

                    <div style={{ marginTop: '0.5rem' }}>
                      {sub.review?.map((rev, idx) => (
                        <div key={rev.questionId} className="list-item" style={{ background: 'var(--card)', padding: '0.75rem', borderRadius: '4px', marginBottom: '0.5rem' }}>
                          <p style={{ margin: '0 0 0.25rem 0' }}>
                            <strong>Q{idx + 1}: {rev.text}</strong> ({rev.skillName})
                          </p>
                          <div className="muted" style={{ fontSize: '0.8rem' }}>
                            Status: <span style={{ color: rev.correct ? 'var(--success)' : 'var(--danger)', fontWeight: 600 }}>{rev.correct ? 'Correct' : 'Incorrect'}</span> · Points: {rev.pointsAwarded}/{rev.points}
                          </div>

                          {rev.studentResponseText && (
                            <div style={{ margin: '0.25rem 0', fontStyle: 'italic' }}>
                              Student response: &quot;{rev.studentResponseText}&quot;
                            </div>
                          )}

                          {/* Manual Grading & Feedback Controls (FE-19) */}
                          {rev.answerId && (
                            <div style={{ marginTop: '0.5rem', display: 'flex', gap: '0.5rem', alignItems: 'center', flexWrap: 'wrap' }}>
                              <label style={{ fontSize: '0.75rem', fontWeight: 600 }}>Adjust Points:</label>
                              <input
                                type="number"
                                min="0"
                                max={rev.points}
                                className="input"
                                style={{ width: 60, padding: '0.2rem 0.4rem', fontSize: '0.75rem' }}
                                value={gradeInputs[rev.answerId]?.points ?? rev.pointsAwarded}
                                onChange={(e) =>
                                  setGradeInputs({
                                    ...gradeInputs,
                                    [rev.answerId]: {
                                      ...gradeInputs[rev.answerId],
                                      points: e.target.value,
                                    },
                                  })
                                }
                              />
                              <input
                                type="text"
                                placeholder="Add instructor feedback comment..."
                                className="input"
                                style={{ flex: 1, minWidth: '180px', padding: '0.2rem 0.4rem', fontSize: '0.75rem' }}
                                value={gradeInputs[rev.answerId]?.feedback ?? (rev.instructorFeedback || '')}
                                onChange={(e) =>
                                  setGradeInputs({
                                    ...gradeInputs,
                                    [rev.answerId]: {
                                      ...gradeInputs[rev.answerId],
                                      feedback: e.target.value,
                                    },
                                  })
                                }
                              />
                              <button
                                className="btn btn-primary btn-sm"
                                style={{ fontSize: '0.75rem', padding: '0.25rem 0.6rem' }}
                                onClick={() => handleSaveFeedback(rev.answerId)}
                              >
                                Save Feedback
                              </button>
                            </div>
                          )}
                        </div>
                      ))}
                    </div>
                  </div>
                ))
              )}
            </div>
          ) : null}
        </div>
      )}
    </Layout>
  );
}

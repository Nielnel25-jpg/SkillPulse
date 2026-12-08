import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';
import MasteryBars from '../../components/MasteryBars.jsx';

function MasteryTrendChart({ trends }) {
  if (!trends || trends.length === 0) {
    return <p className="muted">Complete at least one assessment to view your mastery trend over time.</p>;
  }

  const width = 620;
  const height = 190;
  const padL = 36;
  const padR = 18;
  const padT = 16;
  const padB = 34;
  const chartW = width - padL - padR;
  const chartH = height - padT - padB;

  const points = trends.map((t, i) => {
    const x = trends.length === 1 ? padL + chartW / 2 : padL + (i / (trends.length - 1)) * chartW;
    const clamped = Math.max(0, Math.min(100, Number(t.percent) || 0));
    const y = padT + chartH - (clamped / 100) * chartH;
    return { ...t, x, y, pct: Math.round(clamped) };
  });

  const polylinePoints = points.map((p) => `${p.x},${p.y}`).join(' ');
  const areaPoints = `${points[0].x},${padT + chartH} ${polylinePoints} ${points[points.length - 1].x},${padT + chartH}`;

  return (
    <div>
      <svg
        viewBox={`0 0 ${width} ${height}`}
        style={{ width: '100%', height: 'auto', display: 'block' }}
        role="img"
        aria-label="Mastery progress trend over time"
      >
        {[0, 50, 100].map((v) => {
          const y = padT + chartH - (v / 100) * chartH;
          return (
            <g key={v}>
              <line x1={padL} y1={y} x2={width - padR} y2={y} stroke="var(--border)" strokeDasharray="3 3" />
              <text x={padL - 6} y={y + 4} textAnchor="end" fontSize="10" fill="var(--muted)">{v}%</text>
            </g>
          );
        })}

        {points.length > 1 && (
          <>
            <polygon points={areaPoints} fill="var(--primary, #6366f1)" fillOpacity="0.12" />
            <polyline fill="none" stroke="var(--primary, #6366f1)" strokeWidth="2.5" points={polylinePoints} />
          </>
        )}

        {points.map((p) => (
          <g key={p.submissionId}>
            <circle cx={p.x} cy={p.y} r="4.5" fill="var(--primary, #6366f1)" stroke="var(--card, #fff)" strokeWidth="1.5">
              <title>{`${p.assessmentTitle}: ${p.pct}% (${p.score}/${p.maxScore})`}</title>
            </circle>
            <text x={p.x} y={p.y - 9} textAnchor="middle" fontSize="10" fontWeight="600" fill="var(--text)">
              {p.pct}%
            </text>
            <text x={p.x} y={height - 10} textAnchor="middle" fontSize="9.5" fill="var(--muted)">
              {new Date(p.submittedAt).toLocaleDateString(undefined, { month: 'short', day: 'numeric' })}
            </text>
          </g>
        ))}
      </svg>
    </div>
  );
}

function StudentView({ user }) {
  const [mastery, setMastery] = useState(null);
  const [available, setAvailable] = useState(null);
  const [enrolledClasses, setEnrolledClasses] = useState([]);
  const [recommendations, setRecommendations] = useState([]);
  const [trends, setTrends] = useState([]);
  const [comparison, setComparison] = useState([]);
  const [error, setError] = useState('');

  useEffect(() => {
    let ignore = false;
    Promise.all([
      api.myMastery(user.token),
      api.availableAssessments(user.token),
      api.getRecommendations(user.token),
      api.getTrends(user.token),
      api.enrolledClasses(user.token),
      api.getClassComparison(user.token).catch(() => []),
    ])
      .then(([m, a, recs, tr, cls, cmp]) => {
        if (!ignore) {
          setMastery(m);
          setAvailable(a);
          setRecommendations(recs || []);
          setTrends(tr || []);
          setEnrolledClasses(cls || []);
          setComparison(cmp || []);
        }
      })
      .catch((e) => { if (!ignore) setError(e.message); });
    return () => { ignore = true; };
  }, [user.token]);

  // Overall student average
  const totalEarned = mastery ? mastery.reduce((acc, curr) => acc + curr.earned, 0) : 0;
  const totalPossible = mastery ? mastery.reduce((acc, curr) => acc + curr.possible, 0) : 0;
  const overallPct = totalPossible > 0 ? Math.round((totalEarned / totalPossible) * 100) : 0;

  async function handleDownloadCsv() {
    setError('');
    try {
      const blob = await api.downloadStudentMasteryCsv(user.token);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'my-mastery-report.csv';
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message || 'Failed to download mastery report');
    }
  }

  return (
    <>
      {error && <div className="alert alert-error">{error}</div>}

      {/* Progress Cards (FE-10) */}
      <div className="grid-2">
        <div className="panel">
          <div className="muted">Overall Mastery Proficiency</div>
          <div className="stat">{overallPct}%</div>
          <div className="bar-track" style={{ height: '8px', marginTop: '0.5rem' }}>
            <div
              className={`bar-fill ${overallPct >= 80 ? 'bar-strong' : overallPct >= 60 ? 'bar-mid' : 'bar-weak'}`}
              style={{ width: `${overallPct}%` }}
            />
          </div>
          <div className="muted" style={{ fontSize: '0.75rem', marginTop: '0.5rem' }}>
            {totalEarned} earned out of {totalPossible} total evaluated points
          </div>
        </div>

        <div className="panel">
          <div className="muted">Assessments Taken</div>
          <div className="stat">{trends.length}</div>
          <div style={{ marginTop: '0.5rem' }}>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              style={{ width: 'auto' }}
              onClick={handleDownloadCsv}
            >
              📥 Download Mastery CSV Report
            </button>
          </div>
        </div>
      </div>

      {/* Weak-Skill Recommendations (FE-18) */}
      {recommendations.length > 0 && (
        <div className="panel" style={{ borderLeft: '4px solid #f59e0b' }}>
          <h2>Personalized Practice Recommendations</h2>
          <p className="muted" style={{ marginBottom: '1rem' }}>
            Based on your recent assessment results, our diagnostic engine recommends focusing on these areas:
          </p>
          <div className="grid-2">
            {recommendations.map((rec) => (
              <div key={rec.skillId} className="list-item" style={{ background: 'var(--border)', padding: '0.75rem', borderRadius: '6px' }}>
                <div className="row-between">
                  <strong>{rec.skillName}</strong>
                  <span className={`badge ${rec.percent < 50 ? 'badge-red' : rec.percent < 75 ? 'badge-warn' : 'badge-green'}`}>
                    {rec.percent}% · {rec.level}
                  </span>
                </div>
                <p className="muted" style={{ fontSize: '0.8rem', margin: '0.35rem 0' }}>{rec.advice}</p>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Mastery Trend Chart & Anonymized Class Comparison (FE-18) */}
      <div className="grid-2">
        <div className="panel">
          <div className="row-between" style={{ marginBottom: '0.5rem' }}>
            <h2 style={{ margin: 0 }}>Mastery Progress Over Time</h2>
            <span className="muted" style={{ fontSize: '0.75rem' }}>
              {trends.length} assessment{trends.length === 1 ? '' : 's'}
            </span>
          </div>
          <MasteryTrendChart trends={trends} />
        </div>

        <div className="panel">
          <div className="row-between" style={{ marginBottom: '0.5rem' }}>
            <h2 style={{ margin: 0 }}>You vs. Class Average</h2>
            <span className="muted" style={{ fontSize: '0.75rem' }}>Anonymized</span>
          </div>
          {comparison.length === 0 ? (
            <p className="muted">Take a class assessment to see how your skill mastery compares with the anonymized class average.</p>
          ) : (
            <div>
              {comparison.map((c) => {
                const deltaLabel = c.deltaPercent > 0
                  ? `+${c.deltaPercent}% above avg`
                  : c.deltaPercent < 0
                    ? `${c.deltaPercent}% below avg`
                    : 'At class avg';
                const deltaClass = c.deltaPercent > 0 ? 'badge-green' : c.deltaPercent < 0 ? 'badge-red' : 'badge-gray';
                return (
                  <div key={c.skillId} className="list-item" style={{ padding: '0.6rem 0' }}>
                    <div className="row-between" style={{ marginBottom: '0.35rem' }}>
                      <strong style={{ fontSize: '0.9rem' }}>{c.skillName}</strong>
                      <span className={`badge ${deltaClass}`} style={{ fontSize: '0.72rem' }}>
                        {deltaLabel}
                      </span>
                    </div>
                    <div style={{ display: 'grid', gap: '0.3rem', fontSize: '0.78rem' }}>
                      <div className="row-between">
                        <span>You</span>
                        <strong>{c.studentPercent}%</strong>
                      </div>
                      <div className="bar-track" style={{ height: '7px' }}>
                        <div
                          className={`bar-fill ${c.studentPercent >= 80 ? 'bar-strong' : c.studentPercent >= 60 ? 'bar-mid' : 'bar-weak'}`}
                          style={{ width: `${Math.min(100, c.studentPercent)}%` }}
                        />
                      </div>
                      <div className="row-between muted">
                        <span>Class Avg ({c.peerCount} {c.peerCount === 1 ? 'student' : 'students'})</span>
                        <span>{c.classAveragePercent}%</span>
                      </div>
                      <div className="bar-track" style={{ height: '5px', opacity: 0.7 }}>
                        <div
                          className="bar-fill"
                          style={{ width: `${Math.min(100, c.classAveragePercent)}%`, background: 'var(--muted)' }}
                        />
                      </div>
                    </div>
                  </div>
                );
              })}
              <p className="muted" style={{ fontSize: '0.72rem', marginTop: '0.5rem', marginBottom: 0 }}>
                Class averages are aggregated across enrolled students in your classes; individual peer scores are never exposed.
              </p>
            </div>
          )}
        </div>
      </div>

      {/* Mastery Breakdown (FE-14) */}
      <div className="panel">
        <div className="row-between">
          <h2>Your Skill Mastery Breakdown <span className="muted">(Weakest First)</span></h2>
          <span className="muted">{mastery ? `${mastery.length} Competencies` : ''}</span>
        </div>
        {mastery ? <MasteryBars items={mastery} /> : <p className="muted">Loading…</p>}
      </div>

      {/* Enrolled Classes */}
      <div className="panel">
        <div className="row-between" style={{ marginBottom: '0.75rem' }}>
          <h2 style={{ margin: 0 }}>My Enrolled Classes ({enrolledClasses.length})</h2>
          <Link className="link-btn" to="/classes">Browse &amp; Enroll →</Link>
        </div>
        {enrolledClasses.length === 0 ? (
          <p className="muted">You are not enrolled in any classes yet. Join a class to unlock class assessments.</p>
        ) : (
          <div className="grid-2">
            {enrolledClasses.map((c) => (
              <div
                key={c.id}
                style={{
                  border: '1px solid var(--border)',
                  borderRadius: '8px',
                  padding: '0.9rem',
                  background: 'var(--bg)',
                }}
              >
                <div className="row-between" style={{ marginBottom: '0.35rem' }}>
                  <strong>{c.name}</strong>
                  <span className="badge">{c.code}</span>
                </div>
                <div className="muted" style={{ fontSize: '0.8rem', marginBottom: '0.6rem' }}>
                  {c.instructorName} · {c.assessmentCount} assessment{c.assessmentCount === 1 ? '' : 's'}
                </div>
                <Link className="btn btn-primary btn-sm" to={`/classes/${c.id}`}>
                  Open Class Dashboard →
                </Link>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Available Assessments */}
      <div className="panel">
        <h2>Available Assessments</h2>
        {!available ? <p className="muted">Loading…</p> : available.length === 0 ? <p className="muted">Nothing published yet.</p> :
          available.map((a) => (
            <div className="list-item row-between" key={a.id}>
              <div>
                <strong>{a.title}</strong>{' '}
                {a.classroomName && <span className="badge badge-gray">{a.classroomName}</span>}
                <div className="muted">
                  {a.questionCount} questions · {a.instructorName}
                  {a.dueAt ? ` · Due ${new Date(a.dueAt).toLocaleString()}` : ''}
                  {a.timeLimitMinutes ? ` · ⏱️ ${a.timeLimitMinutes} min limit` : ''}
                </div>
              </div>
              {a.submitted
                ? <Link className="link-btn" to={`/results/${a.id}`}>View Result</Link>
                : <Link className="btn btn-primary btn-sm" to={`/take/${a.id}`}>Start Quiz</Link>}
            </div>
          ))}
      </div>
    </>
  );
}

function InstructorView({ user }) {
  const [list, setList] = useState(null);
  const [classes, setClasses] = useState(null);
  const [analytics, setAnalytics] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let ignore = false;
    Promise.all([api.myAssessments(user.token), api.analytics(null, user.token), api.myClasses(user.token)])
      .then(([l, a, c]) => {
        if (!ignore) {
          setList(l);
          setAnalytics(a);
          setClasses(c);
        }
      })
      .catch((e) => { if (!ignore) setError(e.message); });
    return () => { ignore = true; };
  }, [user.token]);

  return (
    <>
      {error && <div className="alert alert-error">{error}</div>}
      <div className="grid-3" style={{ marginBottom: '1.5rem' }}>
        <div className="panel" style={{ marginBottom: 0 }}>
          <div className="muted">Active Classes</div>
          <div className="stat">{classes?.length ?? '–'}</div>
          <div style={{ marginTop: '0.5rem' }}>
            <Link className="link-btn" to="/classes">Manage Classes →</Link>
          </div>
        </div>
        <div className="panel" style={{ marginBottom: 0 }}><div className="muted">Created Assessments</div><div className="stat">{list?.length ?? '–'}</div></div>
        <div className="panel" style={{ marginBottom: 0 }}><div className="muted">Submissions Received</div><div className="stat">{analytics?.submissions ?? '–'}</div></div>
      </div>
      <div className="panel">
        <div className="row-between">
          <h2>Class Weakest Topics &amp; Competencies</h2>
          <Link className="link-btn" to="/analytics">Full Class Analytics &amp; Grading →</Link>
        </div>
        {analytics ? <MasteryBars items={analytics.skills.slice(0, 5)} /> : <p className="muted">Loading…</p>}
      </div>
      <div className="panel">
        <div className="row-between" style={{ marginBottom: '0.75rem' }}>
          <h2 style={{ margin: 0 }}>Enrolled Students ({analytics?.students?.length ?? 0})</h2>
          <Link className="link-btn" to="/classes">Manage Class Rosters →</Link>
        </div>
        {!analytics ? (
          <p className="muted">Loading…</p>
        ) : analytics.students.length === 0 ? (
          <p className="muted">No students are enrolled in your classes yet.</p>
        ) : (
          analytics.students.map((s) => (
            <div className="list-item row-between" key={s.studentId}>
              <strong>{s.fullName}</strong>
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
          ))
        )}
      </div>
    </>
  );
}

function AdminView({ user }) {
  const [userCount, setUserCount] = useState(null);
  const [skillCount, setSkillCount] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let ignore = false;
    Promise.all([api.getUsers(null, user?.token), api.getSkills(user?.token)])
      .then(([users, skills]) => {
        if (!ignore) {
          setUserCount(users?.length ?? 0);
          setSkillCount(skills?.length ?? 0);
        }
      })
      .catch((e) => { if (!ignore) setError(e.message); });
    return () => { ignore = true; };
  }, [user?.token]);

  return (
    <>
      {error && <div className="alert alert-error">{error}</div>}
      <div className="grid-2">
        <div className="panel">
          <div className="muted">Registered User Accounts</div>
          <div className="stat">{userCount ?? '–'}</div>
          <div style={{ marginTop: '0.75rem' }}>
            <Link className="btn btn-primary btn-sm" to="/admin/users">Manage Users →</Link>
          </div>
        </div>
        <div className="panel">
          <div className="muted">Taxonomy Competency Nodes</div>
          <div className="stat">{skillCount ?? '–'}</div>
          <div style={{ marginTop: '0.75rem' }}>
            <Link className="btn btn-primary btn-sm" to="/admin/skills">Manage Taxonomy →</Link>
          </div>
        </div>
      </div>

      <div className="panel">
        <h2>System Administration &amp; Governance</h2>
        <p className="muted" style={{ marginBottom: '1.25rem' }}>
          Configure institution-wide diagnostic thresholds, monitor administrative audit logging, manage users, and import bulk taxonomies.
        </p>
        <div className="row">
          <Link className="btn btn-primary btn-sm" to="/admin/users">👥 User Directory &amp; Roles</Link>
          <Link className="btn btn-primary btn-sm" to="/admin/skills">🏷️ Skill Taxonomy Manager</Link>
          <Link className="btn btn-primary btn-sm" to="/admin/system">⚙️ Thresholds &amp; Audit Logs</Link>
        </div>
      </div>
    </>
  );
}

export default function DashboardPage() {
  const { user } = useAuth();
  return (
    <Layout>
      <div className="page-title">
        <span>Welcome back, {user?.fullName}</span>
        <span className="badge">{user?.role}</span>
      </div>
      {user?.role === 'STUDENT' && <StudentView user={user} />}
      {user?.role === 'INSTRUCTOR' && <InstructorView user={user} />}
      {user?.role === 'ADMIN' && <AdminView user={user} />}
    </Layout>
  );
}

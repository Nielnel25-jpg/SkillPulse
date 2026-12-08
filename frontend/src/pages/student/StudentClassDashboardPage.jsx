import { useEffect, useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import Layout from '../../components/Layout.jsx';
import MasteryBars from '../../components/MasteryBars.jsx';

function sanitizeCsvCell(value) {
  const raw = String(value ?? '');
  const safe = /^[=+\-@]/.test(raw) ? `'${raw}` : raw;
  return `"${safe.replace(/"/g, '""')}"`;
}

function compareByDueDate(a, b) {
  if (!a.dueAt && !b.dueAt) return 0;
  if (!a.dueAt) return 1;
  if (!b.dueAt) return -1;
  return new Date(a.dueAt) - new Date(b.dueAt);
}

function QuizScoreTrend({ trends }) {
  if (trends.length === 0) {
    return <p className="muted">Complete a quiz in this class to see your score progression.</p>;
  }

  if (trends.length === 1) {
    const only = trends[0];
    return (
      <div>
        <p className="muted" style={{ marginBottom: '0.85rem' }}>
          Complete at least 2 quizzes in this class to visualize your score trend over time.
        </p>
        <div className="bar-row" style={{ gridTemplateColumns: '1fr auto', marginBottom: 0 }}>
          <span className="bar-label">Baseline · {only.assessmentTitle}</span>
          <span className="badge badge-green">{only.score}/{only.maxScore} · {only.percent}%</span>
        </div>
      </div>
    );
  }

  const width = 360;
  const height = 112;
  const pad = { top: 14, right: 14, bottom: 18, left: 30 };
  const innerW = width - pad.left - pad.right;
  const innerH = height - pad.top - pad.bottom;

  const points = trends.map((t, i) => {
    const x = pad.left + (i / (trends.length - 1)) * innerW;
    const clamped = Math.max(0, Math.min(100, Number(t.percent) || 0));
    const y = pad.top + ((100 - clamped) / 100) * innerH;
    return { ...t, x, y, clamped };
  });

  const polylinePoints = points.map((p) => `${p.x},${p.y}`).join(' ');
  const areaPoints = `${points[0].x},${pad.top + innerH} ${polylinePoints} ${points[points.length - 1].x},${pad.top + innerH}`;

  return (
    <div>
      <svg
        viewBox={`0 0 ${width} ${height}`}
        style={{ width: '100%', height: 'auto', display: 'block', marginBottom: '0.65rem' }}
        role="img"
        aria-label="Quiz score trend chart"
      >
        <defs>
          <linearGradient id="spTrendFill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="var(--primary)" stopOpacity="0.28" />
            <stop offset="100%" stopColor="var(--primary)" stopOpacity="0.02" />
          </linearGradient>
        </defs>
        {[100, 50, 0].map((tick) => {
          const y = pad.top + ((100 - tick) / 100) * innerH;
          return (
            <g key={tick}>
              <line
                x1={pad.left}
                y1={y}
                x2={width - pad.right}
                y2={y}
                stroke="var(--border)"
                strokeDasharray="3 3"
              />
              <text
                x={pad.left - 6}
                y={y + 3}
                textAnchor="end"
                fontSize="9"
                fill="var(--muted)"
              >
                {tick}%
              </text>
            </g>
          );
        })}
        <polygon points={areaPoints} fill="url(#spTrendFill)" />
        <polyline
          fill="none"
          stroke="var(--primary)"
          strokeWidth="2.5"
          strokeLinecap="round"
          strokeLinejoin="round"
          points={polylinePoints}
        />
        {points.map((p) => (
          <circle
            key={p.submissionId}
            cx={p.x}
            cy={p.y}
            r="4"
            fill="var(--card)"
            stroke="var(--primary)"
            strokeWidth="2.5"
          >
            <title>{`${p.assessmentTitle}: ${p.score}/${p.maxScore} (${p.percent}%)`}</title>
          </circle>
        ))}
      </svg>
      <div>
        {trends.map((t, idx) => (
          <div className="bar-row" key={t.submissionId} style={{ gridTemplateColumns: '24px 1fr auto' }}>
            <span className="muted" style={{ fontSize: '0.75rem' }}>#{idx + 1}</span>
            <span className="bar-label">{t.assessmentTitle}</span>
            <span className="badge">{t.score}/{t.maxScore} · {t.percent}%</span>
          </div>
        ))}
      </div>
    </div>
  );
}

export default function StudentClassDashboardPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const [data, setData] = useState(null);
  const [quizFilter, setQuizFilter] = useState('ALL');
  const [error, setError] = useState('');

  useEffect(() => {
    let ignore = false;
    api.studentClassDashboard(id, user.token)
      .then((res) => {
        if (!ignore) {
          setData(res);
          setError('');
        }
      })
      .catch((e) => {
        if (!ignore) setError(e.message || 'Failed to load class dashboard');
      });
    return () => { ignore = true; };
  }, [id, user.token]);

  const trendByAssessment = useMemo(() => {
    const map = new Map();
    (data?.trends || []).forEach((t) => {
      map.set(t.assessmentId, t);
    });
    return map;
  }, [data]);

  const quizGroups = useMemo(() => {
    const list = data?.quizzes || [];
    const pending = [];
    const missing = [];
    const completed = [];

    for (const q of list) {
      if (q.submitted) completed.push(q);
      else if (q.status === 'PUBLISHED') pending.push(q);
      else if (q.status === 'CLOSED') missing.push(q);
    }

    pending.sort(compareByDueDate);
    missing.sort(compareByDueDate);
    completed.sort((a, b) => {
      const ta = trendByAssessment.get(a.id)?.submittedAt;
      const tb = trendByAssessment.get(b.id)?.submittedAt;
      return new Date(tb || 0) - new Date(ta || 0);
    });

    return {
      all: [...pending, ...missing, ...completed],
      pending,
      missing,
      completed,
    };
  }, [data, trendByAssessment]);

  const filteredQuizzes = useMemo(() => {
    if (quizFilter === 'PENDING') return quizGroups.pending;
    if (quizFilter === 'MISSING') return quizGroups.missing;
    if (quizFilter === 'COMPLETED') return quizGroups.completed;
    return quizGroups.all;
  }, [quizGroups, quizFilter]);

  function exportClassMasteryCsv() {
    if (!data?.mastery?.length) return;
    const rows = [
      ['Topic / Skill', 'Points Earned', 'Points Possible', 'Mastery %', 'Proficiency Level'],
      ...data.mastery.map((m) => [m.skillName, m.earned, m.possible, `${m.percent}%`, m.level]),
    ];
    const csv = rows.map((r) => r.map(sanitizeCsvCell).join(',')).join('\n');
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = `${(data.classroom?.code || 'class').toLowerCase()}-mastery-report.csv`;
    a.click();
    URL.revokeObjectURL(url);
  }

  if (!data) {
    return (
      <Layout>
        <div className="row" style={{ marginBottom: '1rem' }}>
          <Link className="link-btn" to="/classes">← Back to Classes</Link>
        </div>
        {error ? <div className="alert alert-error">{error}</div> : <p className="muted">Loading class dashboard…</p>}
      </Layout>
    );
  }

  const { classroom, pointsEarned, pointsPossible, overallPercent, completedQuizzes, totalPublishedQuizzes, mastery, recommendations, trends } = data;
  const totalAssignedQuizzes = Math.max(totalPublishedQuizzes ?? 0, quizGroups.all.length);
  const quizCompletionPct = totalAssignedQuizzes > 0
    ? Math.min(100, Math.round((completedQuizzes / totalAssignedQuizzes) * 100))
    : 0;
  const pendingCount = quizGroups.pending.length;
  const missingCount = quizGroups.missing.length;
  const completedCount = quizGroups.completed.length;
  const quizStatusCaption = totalAssignedQuizzes === 0
    ? 'No assigned quizzes in this class yet'
    : completedQuizzes === totalAssignedQuizzes && pendingCount === 0 && missingCount === 0
      ? 'All assigned quizzes completed'
      : [
          completedCount > 0 ? `${completedCount} Completed` : null,
          pendingCount > 0 ? `${pendingCount} Pending` : null,
          missingCount > 0 ? `${missingCount} Missing` : null,
        ].filter(Boolean).join(' · ');

  return (
    <Layout>
      <div className="row-between" style={{ marginBottom: '0.75rem' }}>
        <div className="row" style={{ gap: '1rem' }}>
          <Link className="link-btn" to="/classes">← Classes</Link>
          <Link className="link-btn" to="/dashboard">← Overview</Link>
        </div>
        <button
          type="button"
          className="btn btn-ghost btn-sm"
          disabled={!mastery.length}
          onClick={exportClassMasteryCsv}
        >
          📥 Export Class Mastery CSV
        </button>
      </div>

      <div style={{ marginBottom: '1.5rem' }}>
        <div className="page-title" style={{ marginBottom: '0.35rem' }}>
          <span>{classroom.name}</span>
          <span className="badge">{classroom.code}</span>
          {!classroom.active && <span className="badge badge-gray">ARCHIVED</span>}
        </div>
        <div className="muted">
          Instructor: {classroom.instructorName}
          {classroom.description && ` · ${classroom.description}`}
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {/* Summary KPIs */}
      <div className="grid-3" style={{ marginBottom: '1.5rem' }}>
        <div className="panel" style={{ marginBottom: 0 }}>
          <div className="muted">Class Mastery</div>
          <div className="stat">{overallPercent}%</div>
          <div className="bar-track" style={{ height: '8px', marginTop: '0.5rem' }}>
            <div
              className={`bar-fill ${overallPercent >= 80 ? 'bar-strong' : overallPercent >= 60 ? 'bar-mid' : 'bar-weak'}`}
              style={{ width: `${overallPercent}%` }}
            />
          </div>
          <div className="muted" style={{ fontSize: '0.75rem', marginTop: '0.5rem' }}>
            {pointsEarned} / {pointsPossible} points earned
          </div>
        </div>

        <div className="panel" style={{ marginBottom: 0 }}>
          <div className="muted">Quizzes Completed</div>
          <div className="stat">{completedQuizzes} / {totalAssignedQuizzes}</div>
          <div className="bar-track" style={{ height: '8px', marginTop: '0.5rem' }}>
            <div className="bar-fill bar-strong" style={{ width: `${quizCompletionPct}%` }} />
          </div>
          <div className="muted" style={{ fontSize: '0.75rem', marginTop: '0.5rem' }}>
            {quizStatusCaption}
          </div>
        </div>

        <div className="panel" style={{ marginBottom: 0 }}>
          <div className="muted">Skills Evaluated</div>
          <div className="stat">{mastery.length}</div>
          <div className="muted" style={{ fontSize: '0.75rem', marginTop: '0.5rem' }}>
            {recommendations.length > 0
              ? `${recommendations.length} topic${recommendations.length === 1 ? '' : 's'} to reinforce`
              : 'All evaluated topics on track'}
          </div>
        </div>
      </div>

      {/* Class Quizzes */}
      <div className="panel">
        <div className="row-between" style={{ marginBottom: '1rem', flexWrap: 'wrap', gap: '0.75rem' }}>
          <h2 style={{ margin: 0 }}>Class Quizzes ({filteredQuizzes.length})</h2>
          <div className="row" style={{ gap: '0.4rem', flexWrap: 'wrap' }}>
            {[
              ['ALL', `All (${quizGroups.all.length})`],
              ['PENDING', `Pending (${pendingCount})`],
              ['MISSING', `Missing (${missingCount})`],
              ['COMPLETED', `Completed (${completedCount})`],
            ].map(([key, label]) => (
              <button
                key={key}
                type="button"
                className={`btn btn-sm ${quizFilter === key ? 'btn-primary' : 'btn-ghost'}`}
                onClick={() => setQuizFilter(key)}
              >
                {label}
              </button>
            ))}
          </div>
        </div>

        {filteredQuizzes.length === 0 ? (
          <p className="muted">
            {quizFilter === 'ALL'
              ? 'No assigned quizzes in this class yet.'
              : `No ${quizFilter.toLowerCase()} quizzes in this class.`}
          </p>
        ) : (
          filteredQuizzes.map((q) => {
            const tr = trendByAssessment.get(q.id);
            const isCompleted = !!q.submitted;
            const isMissing = !isCompleted && q.status === 'CLOSED';
            const isPending = !isCompleted && q.status === 'PUBLISHED';

            return (
              <div className="list-item row-between" key={q.id}>
                <div>
                  <div className="row" style={{ gap: '0.5rem', flexWrap: 'wrap' }}>
                    <strong>{q.title}</strong>
                    {isPending && <span className="badge">OPEN</span>}
                    {isMissing && (
                      <>
                        <span className="badge badge-gray">CLOSED</span>
                        <span className="badge badge-red">MISSING</span>
                      </>
                    )}
                    {isCompleted && (
                      <>
                        <span className="badge badge-green">COMPLETED</span>
                        {tr && (
                          <span className={`badge ${tr.percent < 50 ? 'badge-red' : tr.percent < 75 ? 'badge-warn' : 'badge-green'}`}>
                            {tr.score}/{tr.maxScore} · {tr.percent}%
                          </span>
                        )}
                      </>
                    )}
                  </div>
                  {q.description && <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.15rem' }}>{q.description}</div>}
                  <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.15rem' }}>
                    {q.questionCount} question{q.questionCount === 1 ? '' : 's'}
                    {isCompleted && tr?.submittedAt
                      ? ` · Submitted ${new Date(tr.submittedAt).toLocaleString()}`
                      : q.dueAt
                        ? ` · Due ${new Date(q.dueAt).toLocaleString()}`
                        : ''}
                    {isMissing ? ' · No submission' : ''}
                    {q.timeLimitMinutes ? ` · ⏱️ ${q.timeLimitMinutes} min limit` : ''}
                  </div>
                </div>
                {isCompleted ? (
                  <Link className="link-btn" to={`/results/${q.id}`}>View Result →</Link>
                ) : isPending ? (
                  <Link className="btn btn-primary btn-sm" to={`/take/${q.id}`}>Start Quiz →</Link>
                ) : (
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    disabled
                    title="This quiz is closed with no submission"
                    style={{ color: 'var(--muted)', opacity: 0.6, cursor: 'not-allowed' }}
                  >
                    View Details
                  </button>
                )}
              </div>
            );
          })
        )}
      </div>

      {/* Recommendations */}
      {recommendations.length > 0 && (
        <div className="panel" style={{ borderLeft: '4px solid #f59e0b' }}>
          <h2>Class Practice Recommendations</h2>
          <p className="muted" style={{ marginBottom: '1rem' }}>
            Topics in {classroom.name} that need additional practice:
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

      {/* Analytics: Skill Mastery & Score Trend */}
      <div className="grid-2">
        <div className="panel">
          <div className="row-between" style={{ marginBottom: '1rem' }}>
            <h2 style={{ margin: 0 }}>Topic Mastery <span className="muted">(Weakest First)</span></h2>
            <span className="muted">{mastery.length} Skills</span>
          </div>
          <MasteryBars items={mastery} />
        </div>

        <div className="panel">
          <h2>Quiz Score Trend</h2>
          <QuizScoreTrend trends={trends} />
        </div>
      </div>
    </Layout>
  );
}

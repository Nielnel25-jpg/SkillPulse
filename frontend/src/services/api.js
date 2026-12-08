const BASE = import.meta.env.VITE_API_BASE_URL || '/api';

async function request(method, path, body, token) {
  const headers = {};
  if (typeof body === 'string') {
    headers['Content-Type'] = 'text/plain';
  } else if (body) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) headers['Authorization'] = `Bearer ${token}`;

  const res = await fetch(`${BASE}${path}`, {
    method,
    headers,
    body: typeof body === 'string' ? body : body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => null);
  if (res.status === 401 && token && typeof window !== 'undefined') {
    window.dispatchEvent(new Event('sp:unauthorized'));
  }
  if (!res.ok) throw { status: res.status, message: data?.message || 'Request failed', fields: data?.fields };
  return data;
}

export const api = {
  // auth
  register: (body) => request('POST', '/auth/register', body),
  login: (body) => request('POST', '/auth/login', body),
  verifyResetEmail: (email) => request('POST', '/auth/forgot-password/verify', { email }),
  resetPassword: (email, newPassword) => request('POST', '/auth/forgot-password/reset', { email, newPassword }),
  changePassword: (currentPassword, newPassword, token) =>
    request('POST', '/auth/change-password', { currentPassword, newPassword }, token),
  getMe: (id, token) => request('GET', `/admin/users/${id}`, null, token),
  updateMe: (id, body, token) => request('PUT', `/admin/users/${id}`, body, token),

  // admin: user management
  getUsers: (role, token) => request('GET', role ? `/admin/users?role=${role}` : '/admin/users', null, token),
  getUser: (id, token) => request('GET', `/admin/users/${id}`, null, token),
  createUser: (body, token) => request('POST', '/admin/users', body, token),
  updateUser: (id, body, token) => request('PUT', `/admin/users/${id}`, body, token),
  setUserActive: (id, active, token) => request('PATCH', `/admin/users/${id}/active`, { active }, token),
  deactivateUser: (id, token) => request('DELETE', `/admin/users/${id}`, null, token),
  deleteUserPermanently: (id, token) => request('DELETE', `/admin/users/${id}/permanent`, null, token),
  bulkImportUsers: (csvText, token) => request('POST', '/admin/users/bulk-import', csvText, token),

  // admin: system & audit logs
  getAuditLogs: (token, filters = {}) => {
    const params = new URLSearchParams();
    if (filters.action) params.set('action', filters.action);
    if (filters.performedBy) params.set('performedBy', filters.performedBy);
    if (filters.entityType) params.set('entityType', filters.entityType);
    if (filters.from) params.set('from', filters.from);
    if (filters.to) params.set('to', filters.to);
    if (filters.limit) params.set('limit', String(filters.limit));
    const qs = params.toString();
    return request('GET', qs ? `/admin/audit-logs?${qs}` : '/admin/audit-logs', null, token);
  },
  getSettings: (token) => request('GET', '/admin/settings', null, token),
  updateSettings: (body, token) => request('PUT', '/admin/settings', body, token),

  // skills
  getSkills: (t) => request('GET', '/skills', null, t),
  createSkill: (body, t) => request('POST', '/skills', body, t),
  deleteSkill: (id, t) => request('DELETE', `/skills/${id}`, null, t),
  bulkImportSkills: (csvText, t) => request('POST', '/skills/bulk-import', csvText, t),

  // instructor: classes
  myClasses: (t) => request('GET', '/classes/mine', null, t),
  createClass: (body, t) => request('POST', '/classes', body, t),
  getClass: (id, t) => request('GET', `/classes/${id}`, null, t),
  updateClass: (id, body, t) => request('PUT', `/classes/${id}`, body, t),
  deleteClass: (id, t) => request('DELETE', `/classes/${id}`, null, t),
  removeStudentFromClass: (classId, studentId, t) => request('DELETE', `/classes/${classId}/students/${studentId}`, null, t),

  // student: classes & enrollment
  availableClasses: (t) => request('GET', '/classes/available', null, t),
  enrolledClasses: (t) => request('GET', '/classes/enrolled', null, t),
  studentClassDashboard: (classId, t) => request('GET', `/classes/${classId}/dashboard`, null, t),
  enrollInClass: (id, code, t) => request('POST', `/classes/${id}/enroll`, { code }, t),
  enrollByCode: (code, t) => request('POST', '/classes/enroll', { code }, t),
  unenrollFromClass: (id, t) => request('DELETE', `/classes/${id}/enroll`, null, t),

  // instructor: assessments
  myAssessments: (t) => request('GET', '/assessments/mine', null, t),
  createAssessment: (body, t) => request('POST', '/assessments', body, t),
  getAssessment: (id, t) => request('GET', `/assessments/${id}`, null, t),
  addQuestion: (id, body, t) => request('POST', `/assessments/${id}/questions`, body, t),
  updateQuestion: (id, qid, body, t) => request('PUT', `/assessments/${id}/questions/${qid}`, body, t),
  removeQuestion: (id, qid, t) => request('DELETE', `/assessments/${id}/questions/${qid}`, null, t),
  setStatus: (id, status, t) => request('PATCH', `/assessments/${id}/status`, { status }, t),
  deleteAssessment: (id, t) => request('DELETE', `/assessments/${id}`, null, t),
  analytics: (threshold, t) => request(
    'GET',
    threshold !== null && threshold !== undefined && threshold !== ''
      ? `/instructor/analytics?threshold=${threshold}`
      : '/instructor/analytics',
    null,
    t
  ),
  getStudentDrilldown: (studentId, t) => request('GET', `/instructor/student/${studentId}`, null, t),
  gradeAnswerFeedback: (answerId, body, t) => request('POST', `/instructor/answers/${answerId}/feedback`, body, t),

  // student
  availableAssessments: (t) => request('GET', '/assessments/available', null, t),
  submit: (id, answers, t) => request('POST', `/assessments/${id}/submit`, { answers }, t),
  myResult: (assessmentId, t) => request('GET', `/student/submissions/assessment/${assessmentId}`, null, t),
  myHistory: (t) => request('GET', '/student/submissions', null, t),
  myMastery: (t) => request('GET', '/student/mastery', null, t),
  getRecommendations: (t) => request('GET', '/student/recommendations', null, t),
  getTrends: (t) => request('GET', '/student/trends', null, t),
  getClassComparison: (t) => request('GET', '/student/comparison', null, t),
  downloadStudentMasteryCsv: async (token) => {
    const res = await fetch(`${BASE}/student/export/mastery.csv`, {
      method: 'GET',
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
    if (res.status === 401 && token && typeof window !== 'undefined') {
      window.dispatchEvent(new Event('sp:unauthorized'));
    }
    if (!res.ok) {
      const data = await res.json().catch(() => null);
      throw { status: res.status, message: data?.message || 'Failed to download mastery report' };
    }
    return res.blob();
  },
};

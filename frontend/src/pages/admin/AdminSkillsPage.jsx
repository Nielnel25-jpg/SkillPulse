import { useState, useEffect } from 'react';
import { api } from '../../services/api.js';
import { useAuth } from '../../hooks/useAuth.js';
import { useConfirm } from '../../hooks/useConfirm.js';
import Layout from '../../components/Layout.jsx';

export default function AdminSkillsPage() {
  const { user } = useAuth();
  const confirm = useConfirm();
  const [skills, setSkills] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Forms
  const [showBulkImport, setShowBulkImport] = useState(false);
  const [bulkCsv, setBulkCsv] = useState('');
  const [importResult, setImportResult] = useState(null);

  // New skill form
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [parentId, setParentId] = useState('');

  const refreshSkills = async () => {
    setLoading(true);
    try {
      const data = await api.getSkills(user?.token);
      setSkills(data || []);
    } catch (err) {
      setError(err.message || 'Failed to load skills taxonomy');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let ignore = false;
    api.getSkills(user?.token)
      .then((data) => {
        if (!ignore) {
          setSkills(data || []);
          setLoading(false);
        }
      })
      .catch((err) => {
        if (!ignore) {
          setError(err.message || 'Failed to load skills taxonomy');
          setLoading(false);
        }
      });
    return () => { ignore = true; };
  }, [user?.token]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    try {
      await api.createSkill(
        {
          name: name.trim(),
          description: description.trim() || undefined,
          parentId: parentId ? Number(parentId) : undefined,
        },
        user?.token
      );
      setSuccess('Skill node added to taxonomy.');
      setName('');
      setDescription('');
      setParentId('');
      refreshSkills();
    } catch (err) {
      setError(err.message || 'Failed to create skill');
    }
  };

  const handleBulkImport = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    setImportResult(null);
    try {
      const res = await api.bulkImportSkills(bulkCsv, user?.token);
      setImportResult(res);
      setSuccess(`Import complete: ${res.createdCount} skill(s) created, ${res.skippedCount} skipped.`);
      setBulkCsv('');
      refreshSkills();
    } catch (err) {
      setError(err.message || 'Bulk import failed');
    }
  };

  const handleDelete = async (id, skillName) => {
    const ok = await confirm({
      title: 'Delete skill?',
      message: `Delete skill "${skillName}"? Questions and child skills linked to it may be affected.`,
      confirmLabel: 'Delete skill',
      danger: true,
    });
    if (!ok) return;
    try {
      await api.deleteSkill(id, user?.token);
      setSuccess(`Skill "${skillName}" deleted.`);
      refreshSkills();
    } catch (err) {
      setError(err.message || 'Failed to delete skill');
    }
  };

  // Group into tree: roots (parentId === null or missing parent) and children
  const skillIds = new Set(skills.map((s) => s.id));
  const roots = skills.filter((s) => !s.parentId || !skillIds.has(s.parentId));
  const childrenMap = {};
  skills.forEach((s) => {
    if (s.parentId && skillIds.has(s.parentId)) {
      if (!childrenMap[s.parentId]) childrenMap[s.parentId] = [];
      childrenMap[s.parentId].push(s);
    }
  });

  const renderSkillNode = (node, depth = 0, visited = new Set()) => {
    if (visited.has(node.id)) return null;
    const nextVisited = new Set(visited);
    nextVisited.add(node.id);
    const children = childrenMap[node.id] || [];
    const isRoot = depth === 0;

    return (
      <div key={node.id} style={isRoot ? { marginBottom: '1.25rem' } : undefined}>
        <div
          className="row-between list-item"
          style={isRoot
            ? { background: 'var(--border)', padding: '0.5rem 0.75rem', borderRadius: '4px' }
            : { paddingLeft: `${depth * 1.5 + 0.5}rem`, borderBottom: '1px dashed var(--border)' }}
        >
          <div>
            {isRoot ? <strong>📁 {node.name}</strong> : <span>↳ <strong>{node.name}</strong></span>}
            {node.description && <div className="muted" style={{ fontSize: '0.75rem' }}>{node.description}</div>}
          </div>
          {user?.role === 'ADMIN' && (
            <button
              className="btn btn-sm btn-ghost"
              style={{ color: 'var(--danger)', fontSize: '0.75rem' }}
              onClick={() => handleDelete(node.id, node.name)}
            >
              Delete
            </button>
          )}
        </div>
        {children.map((child) => renderSkillNode(child, depth + 1, nextVisited))}
      </div>
    );
  };

  return (
    <Layout>
      <div className="row-between" style={{ marginBottom: '1.5rem' }}>
        <div>
          <h1 className="page-title" style={{ margin: 0 }}>Skill Taxonomy Manager</h1>
          <p className="muted">Define hierarchical topics, competencies, and diagnostic tracking tags</p>
        </div>
        <button
          className="btn btn-ghost btn-sm"
          onClick={async () => {
            if (showBulkImport) {
              const ok = await confirm({
                title: 'Close bulk import?',
                message: 'Close the bulk CSV import panel?',
                confirmLabel: 'Close',
              });
              if (!ok) return;
            }
            setShowBulkImport((s) => !s);
          }}
        >
          {showBulkImport ? 'Close Import' : '📥 Bulk CSV Import'}
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {success && <div className="alert alert-success">{success}</div>}

      {/* Bulk CSV Import Panel */}
      {showBulkImport && (
        <div className="panel" style={{ border: '2px dashed var(--primary)' }}>
          <h2>📥 Bulk Import Skill Taxonomy (CSV)</h2>
          <p className="muted" style={{ marginBottom: '0.75rem' }}>
            Paste comma-separated rows. Expected format: <code>SkillName,Description,ParentTopicName</code>
          </p>
          <form onSubmit={handleBulkImport}>
            <div className="form-group">
              <textarea
                rows={5}
                className="input"
                required
                placeholder="Programming Foundations,Core syntax and fundamentals,&#10;Variables and Data Types,Primitive types and scoping,Programming Foundations"
                value={bulkCsv}
                onChange={(e) => setBulkCsv(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" style={{ width: 'auto' }}>
              Import Taxonomy Nodes
            </button>
          </form>

          {importResult?.messages?.length > 0 && (
            <div style={{ marginTop: '1rem', fontSize: '0.8rem', color: 'var(--muted)' }}>
              <strong>Notice:</strong>
              <ul>
                {importResult.messages.map((m, idx) => (
                  <li key={idx}>{m}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}

      <div className="grid-2">
        {/* Creation Form */}
        <div className="panel">
          <h2>+ Add Taxonomy Node</h2>
          <form onSubmit={handleCreate}>
            <div className="form-group">
              <label>Skill / Topic Name</label>
              <input
                type="text"
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Asynchronous JavaScript"
              />
            </div>

            <div className="form-group">
              <label>Parent Topic (Optional for Root)</label>
              <select
                value={parentId}
                onChange={(e) => setParentId(e.target.value)}
              >
                <option value="">-- None (Top-level Domain / Topic) --</option>
                {skills.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.parentId ? `↳ ${s.name}` : s.name}
                  </option>
                ))}
              </select>
            </div>

            <div className="form-group">
              <label>Description / Learning Objective</label>
              <textarea
                rows={3}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Details on what this competency measures..."
                className="input"
              />
            </div>

            <button type="submit" className="btn btn-primary">
              Add to Taxonomy
            </button>
          </form>
        </div>

        {/* Tree Display */}
        <div className="panel">
          <h2>Taxonomy Hierarchy ({skills.length} nodes)</h2>
          {loading ? (
            <p className="muted">Loading skills…</p>
          ) : skills.length === 0 ? (
            <p className="muted">No skills in taxonomy yet. Create one to begin.</p>
          ) : (
            <div style={{ maxHeight: '500px', overflowY: 'auto' }}>
              {roots.map((root) => renderSkillNode(root, 0))}
            </div>
          )}
        </div>
      </div>
    </Layout>
  );
}

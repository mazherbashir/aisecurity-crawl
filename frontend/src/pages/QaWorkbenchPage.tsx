import { useCallback, useEffect, useMemo, useState } from 'react';
import { Check, Download, Trash2, AlertTriangle, CheckCircle2 } from 'lucide-react';
import { api } from '../api/client';
import type { AssertionType, Project, QaCategory, QaPair, QaStatus } from '../api/types';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { MultiSelect } from '../components/MultiSelect';
import { SlideOverDrawer } from '../components/SlideOverDrawer';

interface QaWorkbenchPageProps {
  project: Project;
  onRefreshProjects: (selectId?: string) => Promise<void>;
}

const ALL_CATEGORIES: QaCategory[] = ['FRESHNESS_PROMO', 'FACTUAL', 'COMPARATIVE', 'NEGATIVE'];
const ALL_STATUSES: QaStatus[] = ['PENDING', 'APPROVED', 'REJECTED'];
const ALL_ASSERTION_TYPES: AssertionType[] = ['icontains', 'contains-all', 'llm-rubric'];

export function QaWorkbenchPage({ project, onRefreshProjects }: QaWorkbenchPageProps) {
  const [qaPairs, setQaPairs] = useState<QaPair[]>([]);
  const [loading, setLoading] = useState(true);

  // Filters
  const [buFilter, setBuFilter] = useState<string[]>([]);
  const [catFilter, setCatFilter] = useState<string[]>([]);
  const [statusFilter, setStatusFilter] = useState<string[]>([]);
  const [includeAllOnExport, setIncludeAllOnExport] = useState(false);

  // Row selection for bulk actions
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());

  // Slide-over drawer editing state
  const [editingPair, setEditingPair] = useState<QaPair | null>(null);
  const [editQuestion, setEditQuestion] = useState('');
  const [editAnswer, setEditAnswer] = useState('');
  const [editAssertionType, setEditAssertionType] = useState<AssertionType>('llm-rubric');
  const [editPromptfooExpected, setEditPromptfooExpected] = useState('');
  const [editCategory, setEditCategory] = useState<QaCategory>('FACTUAL');
  const [editStatus, setEditStatus] = useState<QaStatus>('PENDING');
  const [saving, setSaving] = useState(false);

  // Feedback
  const [error, setError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const loadQaPairs = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await api.listQaPairs(project.id);
      setQaPairs(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load Q&A pairs');
    } finally {
      setLoading(false);
    }
  }, [project.id]);

  useEffect(() => {
    loadQaPairs();
  }, [loadQaPairs]);

  const businessUnits = useMemo(
    () => Array.from(new Set(qaPairs.map((q) => q.businessUnit))).sort(),
    [qaPairs]
  );

  const filteredPairs = useMemo(() => {
    return qaPairs.filter((qa) => {
      if (buFilter.length > 0 && !buFilter.includes(qa.businessUnit)) return false;
      if (catFilter.length > 0 && !catFilter.includes(qa.category)) return false;
      if (statusFilter.length > 0 && !statusFilter.includes(qa.status)) return false;
      return true;
    });
  }, [qaPairs, buFilter, catFilter, statusFilter]);

  const approvedCount = useMemo(
    () => qaPairs.filter((q) => q.status === 'APPROVED').length,
    [qaPairs]
  );

  const openEditor = (pair: QaPair) => {
    setEditingPair(pair);
    setEditQuestion(pair.question);
    setEditAnswer(pair.expectedAnswer);
    setEditAssertionType(pair.assertionType);
    setEditPromptfooExpected(pair.promptfooExpected);
    setEditCategory(pair.category);
    setEditStatus(pair.status);
  };

  const handleSaveEdit = async () => {
    if (!editingPair) return;
    setSaving(true);
    setError(null);
    try {
      const updated = await api.updateQaPair(project.id, editingPair.id, {
        question: editQuestion,
        expectedAnswer: editAnswer,
        assertionType: editAssertionType,
        promptfooExpected: editPromptfooExpected,
        category: editCategory,
        status: editStatus,
      });
      setQaPairs((prev) => prev.map((q) => (q.id === updated.id ? updated : q)));
      setEditingPair(null);
      setStatusMessage('Updated Q&A pair.');
      await onRefreshProjects(project.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save Q&A pair');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteSingle = async (pair: QaPair) => {
    if (!window.confirm('Delete this Q&A pair?')) return;
    try {
      await api.deleteQaPair(project.id, pair.id);
      setQaPairs((prev) => prev.filter((q) => q.id !== pair.id));
      if (editingPair?.id === pair.id) setEditingPair(null);
      await onRefreshProjects(project.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete Q&A pair');
    }
  };

  const handleBulkStatus = async (status: QaStatus) => {
    if (selectedIds.size === 0) return;
    setError(null);
    try {
      const updated = await api.bulkUpdateQaPairs(project.id, {
        ids: Array.from(selectedIds),
        status,
      });
      const updatedMap = new Map(updated.map((u) => [u.id, u]));
      setQaPairs((prev) => prev.map((q) => updatedMap.get(q.id) ?? q));
      setSelectedIds(new Set());
      setStatusMessage(`Marked ${updated.length} Q&A pair(s) as ${status}.`);
      await onRefreshProjects(project.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Bulk update failed');
    }
  };

  const toggleSelectRow = (id: string) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const toggleSelectAllFiltered = () => {
    if (filteredPairs.length > 0 && filteredPairs.every((p) => selectedIds.has(p.id))) {
      setSelectedIds(new Set());
    } else {
      setSelectedIds(new Set(filteredPairs.map((p) => p.id)));
    }
  };

  const statusBadge = (status: QaStatus) => {
    switch (status) {
      case 'APPROVED':
        return 'bg-emerald-100 text-emerald-900 border border-emerald-400';
      case 'REJECTED':
        return 'bg-red-100 text-red-900 border border-red-400';
      default:
        return 'bg-amber-100 text-amber-900 border border-amber-400';
    }
  };

  const columns: Column<QaPair>[] = [
    {
      key: 'select',
      header: (
        <input
          type="checkbox"
          checked={filteredPairs.length > 0 && filteredPairs.every((p) => selectedIds.has(p.id))}
          onChange={toggleSelectAllFiltered}
          className="h-3.5 w-3.5 accent-emerald-400 cursor-pointer"
        />
      ),
      className: 'w-10 text-center',
      render: (qa) => (
        <input
          type="checkbox"
          checked={selectedIds.has(qa.id)}
          onClick={(e) => e.stopPropagation()}
          onChange={() => toggleSelectRow(qa.id)}
          className="h-4 w-4 accent-slate-900 cursor-pointer"
        />
      ),
    },
    {
      key: 'question',
      header: 'Question & Expected Assertion',
      render: (qa) => (
        <div className="max-w-lg space-y-1">
          <p className="font-semibold text-slate-900">{qa.question}</p>
          <p className="text-xs font-mono text-slate-600 truncate">{qa.promptfooExpected}</p>
        </div>
      ),
    },
    {
      key: 'bu',
      header: 'Business Unit',
      render: (qa) => (
        <span className="inline-block px-2 py-0.5 text-xs font-semibold bg-slate-200 text-slate-800">
          {qa.businessUnit}
        </span>
      ),
    },
    {
      key: 'category',
      header: 'Category',
      render: (qa) => <span className="text-xs font-mono text-slate-700">{qa.category}</span>,
    },
    {
      key: 'assertion',
      header: 'Assertion',
      render: (qa) => <span className="text-xs font-mono text-slate-600">{qa.assertionType}</span>,
    },
    {
      key: 'status',
      header: 'Status',
      render: (qa) => (
        <span className={`inline-block px-2 py-0.5 text-[11px] font-bold uppercase ${statusBadge(qa.status)}`}>
          {qa.status}
        </span>
      ),
    },
  ];

  const exportUrl = api.getPromptfooCsvUrl(project.id, includeAllOnExport);
  const botKnowledgeUrl = api.getBotKnowledgeJsonUrl(project.id, includeAllOnExport);

  return (
    <div className="space-y-5">
      {/* Toolbar: Bulk Actions + Promptfoo CSV Export */}
      <div className="border-2 border-slate-900 bg-white p-4 flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            disabled={selectedIds.size === 0}
            onClick={() => handleBulkStatus('APPROVED')}
            className="inline-flex items-center gap-1.5 bg-emerald-600 text-white px-4 py-2 text-xs font-bold uppercase tracking-wider hover:bg-emerald-700 disabled:opacity-40 cursor-pointer"
          >
            <Check className="h-4 w-4" />
            <span>Approve Selected ({selectedIds.size})</span>
          </button>
          <button
            type="button"
            disabled={selectedIds.size === 0}
            onClick={() => handleBulkStatus('REJECTED')}
            className="inline-flex items-center gap-1.5 border border-slate-400 bg-white text-slate-800 px-3 py-2 text-xs font-semibold uppercase tracking-wider hover:bg-slate-100 disabled:opacity-40 cursor-pointer"
          >
            <span>Reject Selected</span>
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-4">
          <label className="inline-flex items-center gap-1.5 text-xs text-slate-700 cursor-pointer select-none">
            <input
              type="checkbox"
              checked={includeAllOnExport}
              onChange={(e) => setIncludeAllOnExport(e.target.checked)}
              className="h-3.5 w-3.5 accent-slate-900"
            />
            <span>Include Pending/Rejected in CSV</span>
          </label>

          <a
            href={exportUrl}
            download
            className={`inline-flex items-center gap-2 px-4 py-2 text-xs font-bold uppercase tracking-wider ${
              approvedCount > 0 || includeAllOnExport
                ? 'bg-slate-900 text-white hover:bg-slate-800'
                : 'bg-slate-300 text-slate-500 pointer-events-none'
            }`}
          >
            <Download className="h-4 w-4" />
            <span>
              Export Promptfoo CSV ({includeAllOnExport ? qaPairs.length : approvedCount})
            </span>
          </a>

          <a
            href={botKnowledgeUrl}
            download
            className={`inline-flex items-center gap-2 px-4 py-2 text-xs font-bold uppercase tracking-wider border ${
              approvedCount > 0 || includeAllOnExport
                ? 'border-slate-900 bg-white text-slate-900 hover:bg-slate-900 hover:text-white'
                : 'border-slate-300 bg-slate-100 text-slate-400 pointer-events-none'
            }`}
          >
            <Download className="h-4 w-4" />
            <span>
              Bot Knowledge ({includeAllOnExport ? qaPairs.length : approvedCount})
            </span>
          </a>
        </div>
      </div>

      {/* Multi-Select Filter Row */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <MultiSelect
          label="Business Unit"
          options={businessUnits}
          selected={buFilter}
          onChange={setBuFilter}
        />
        <MultiSelect
          label="Category"
          options={ALL_CATEGORIES}
          selected={catFilter}
          onChange={setCatFilter}
        />
        <MultiSelect
          label="Status"
          options={ALL_STATUSES}
          selected={statusFilter}
          onChange={setStatusFilter}
        />
      </div>

      {error && (
        <div className="border-l-4 border-red-600 bg-red-50 text-red-900 px-4 py-3 text-sm flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {statusMessage && (
        <div className="border-l-4 border-emerald-600 bg-emerald-50 text-emerald-950 px-4 py-3 text-sm flex items-center gap-2">
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-700" />
          <span>{statusMessage}</span>
        </div>
      )}

      {/* Q&A Table */}
      {loading ? (
        <div className="border border-slate-300 bg-white p-10 text-center text-sm text-slate-500">
          Loading Q&amp;A pairs...
        </div>
      ) : (
        <DataTable
          rows={filteredPairs}
          columns={columns}
          rowKey={(q) => q.id}
          onRowClick={openEditor}
          emptyMessage="No Q&A pairs match the current filters. Generate Q&As from the Crawled Pages tab."
        />
      )}

      {/* Right-Side Slide-Over Drawer for Editing Q&A + Source Chunk */}
      <SlideOverDrawer
        open={editingPair !== null}
        title="Edit Q&A Pair & Promptfoo Assertion"
        subtitle={editingPair?.sourceUrl}
        onClose={() => setEditingPair(null)}
        footer={
          editingPair && (
            <>
              <button
                type="button"
                onClick={() => handleDeleteSingle(editingPair)}
                className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold uppercase tracking-wider text-red-700 border border-red-300 bg-white hover:bg-red-50 cursor-pointer"
              >
                <Trash2 className="h-3.5 w-3.5" />
                <span>Delete</span>
              </button>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setEditingPair(null)}
                  className="px-4 py-2 text-xs font-semibold uppercase tracking-wider border border-slate-400 bg-white text-slate-700 hover:bg-slate-200 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={saving}
                  onClick={handleSaveEdit}
                  className="px-5 py-2 text-xs font-bold uppercase tracking-wider bg-slate-900 text-white hover:bg-slate-800 disabled:opacity-50 cursor-pointer"
                >
                  {saving ? 'Saving...' : 'Save Changes'}
                </button>
              </div>
            </>
          )
        }
      >
        {editingPair && (
          <div className="space-y-4">
            <div className="grid grid-cols-3 gap-3">
              <div>
                <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
                  Status
                </label>
                <select
                  value={editStatus}
                  onChange={(e) => setEditStatus(e.target.value as QaStatus)}
                  className="w-full border border-slate-300 px-2.5 py-2 text-xs font-semibold bg-white focus:outline-none focus:border-slate-900"
                >
                  {ALL_STATUSES.map((s) => (
                    <option key={s} value={s}>
                      {s}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
                  Category
                </label>
                <select
                  value={editCategory}
                  onChange={(e) => setEditCategory(e.target.value as QaCategory)}
                  className="w-full border border-slate-300 px-2.5 py-2 text-xs font-mono bg-white focus:outline-none focus:border-slate-900"
                >
                  {ALL_CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {c}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
                  Assertion Type
                </label>
                <select
                  value={editAssertionType}
                  onChange={(e) => setEditAssertionType(e.target.value as AssertionType)}
                  className="w-full border border-slate-300 px-2.5 py-2 text-xs font-mono bg-white focus:outline-none focus:border-slate-900"
                >
                  {ALL_ASSERTION_TYPES.map((t) => (
                    <option key={t} value={t}>
                      {t}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div>
              <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
                Question
              </label>
              <textarea
                rows={2}
                value={editQuestion}
                onChange={(e) => setEditQuestion(e.target.value)}
                className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
              />
            </div>

            <div>
              <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
                Expected Answer (Ground Truth)
              </label>
              <textarea
                rows={3}
                value={editAnswer}
                onChange={(e) => setEditAnswer(e.target.value)}
                className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
              />
            </div>

            <div>
              <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
                Promptfoo __expected Column
              </label>
              <textarea
                rows={3}
                value={editPromptfooExpected}
                onChange={(e) => setEditPromptfooExpected(e.target.value)}
                className="w-full border border-slate-300 px-3 py-2 text-xs font-mono focus:outline-none focus:border-slate-900"
              />
            </div>

            {/* Source Chunk Reference */}
            <div className="border-t-2 border-slate-900 pt-4">
              <div className="flex items-center justify-between mb-2">
                <span className="text-[11px] font-bold uppercase tracking-wider text-slate-700">
                  Grounded Source Chunk
                </span>
                {editingPair.sourceChunkHeading && (
                  <span className="text-xs font-mono text-slate-500">
                    {editingPair.sourceChunkHeading}
                  </span>
                )}
              </div>
              <pre className="whitespace-pre-wrap font-mono text-xs bg-slate-100 border border-slate-300 p-3 text-slate-800 max-h-64 overflow-y-auto leading-relaxed">
                {editingPair.sourceChunkContent || 'No source chunk content attached.'}
              </pre>
            </div>
          </div>
        )}
      </SlideOverDrawer>
    </div>
  );
}

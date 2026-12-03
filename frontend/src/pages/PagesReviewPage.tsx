import { useCallback, useEffect, useState } from 'react';
import { Eye, Sparkles, Trash2, AlertTriangle, CheckCircle2, ArrowRight } from 'lucide-react';
import { api } from '../api/client';
import type { ContentChunk, CostEstimate, CrawledPage, LlmProvider, Project } from '../api/types';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { SlideOverDrawer } from '../components/SlideOverDrawer';

interface PagesReviewPageProps {
  project: Project;
  onRefreshProjects: (selectId?: string) => Promise<void>;
  onGoToQa: () => void;
}

export function PagesReviewPage({ project, onRefreshProjects, onGoToQa }: PagesReviewPageProps) {
  const [pages, setPages] = useState<CrawledPage[]>([]);
  const [estimate, setEstimate] = useState<CostEstimate | null>(null);
  const [loading, setLoading] = useState(true);

  // Generation controls
  const [provider, setProvider] = useState<LlmProvider>('GEMINI');
  const [model, setModel] = useState('gemini-3.1-flash-lite');
  const [questionsPerChunk, setQuestionsPerChunk] = useState(3);
  const [generating, setGenerating] = useState(false);

  // Preview drawer
  const [previewPage, setPreviewPage] = useState<CrawledPage | null>(null);
  const [previewChunks, setPreviewChunks] = useState<ContentChunk[]>([]);
  const [previewTab, setPreviewTab] = useState<'markdown' | 'chunks'>('markdown');

  // Feedback
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [warnings, setWarnings] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [pageList, est] = await Promise.all([
        api.listPages(project.id),
        api.getEstimate(project.id),
      ]);
      setPages(pageList);
      setEstimate(est);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load pages');
    } finally {
      setLoading(false);
    }
  }, [project.id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleProviderChange = (next: LlmProvider) => {
    setProvider(next);
    if (next === 'GEMINI') {
      setModel(estimate?.defaultGeminiModel || 'gemini-3.1-flash-lite');
    } else {
      setModel(estimate?.defaultOllamaModel || 'llama3.2');
    }
  };

  const handleToggleSelect = async (page: CrawledPage) => {
    try {
      const updated = await api.togglePageSelect(page.id, !page.selectedForQa);
      setPages((prev) => prev.map((p) => (p.id === page.id ? updated : p)));
      const est = await api.getEstimate(project.id);
      setEstimate(est);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update page selection');
    }
  };

  const handleDeletePage = async (page: CrawledPage) => {
    if (!window.confirm(`Delete "${page.pageTitle}" and its chunks?`)) return;
    try {
      await api.deletePage(page.id);
      await loadData();
      await onRefreshProjects(project.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete page');
    }
  };

  const handleOpenPreview = async (page: CrawledPage) => {
    setPreviewPage(page);
    setPreviewTab('markdown');
    setPreviewChunks([]);
    try {
      const chunks = await api.listPageChunks(page.id);
      setPreviewChunks(chunks);
    } catch {
      // ignore chunk preview failure
    }
  };

  const handleGenerateQa = async () => {
    setError(null);
    setStatusMessage(null);
    setWarnings([]);
    setGenerating(true);
    try {
      const res = await api.generateQa(project.id, {
        provider,
        model: model.trim(),
        questionsPerChunk,
      });
      setWarnings(res.warnings);
      setStatusMessage(
        `Processed ${res.chunksProcessed} chunk(s) and generated ${res.qaPairsCreated} Q&A pair(s).`
      );
      await onRefreshProjects(project.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Q&A generation failed');
    } finally {
      setGenerating(false);
    }
  };

  const columns: Column<CrawledPage>[] = [
    {
      key: 'select',
      header: 'Use',
      className: 'w-12 text-center',
      render: (page) => (
        <input
          type="checkbox"
          checked={page.selectedForQa}
          onChange={() => handleToggleSelect(page)}
          className="h-4 w-4 accent-slate-900 cursor-pointer"
        />
      ),
    },
    {
      key: 'title',
      header: 'Page / Document',
      render: (page) => (
        <div className="max-w-md">
          <p className="font-semibold text-slate-900 truncate">{page.pageTitle}</p>
          <p className="text-xs text-slate-500 font-mono truncate">{page.sourceUrlOrFilename}</p>
        </div>
      ),
    },
    {
      key: 'bu',
      header: 'Business Unit',
      render: (page) => (
        <span className="inline-block px-2 py-0.5 text-xs font-semibold bg-slate-200 text-slate-800">
          {page.businessUnit}
        </span>
      ),
    },
    {
      key: 'sourceType',
      header: 'Source',
      render: (page) => (
        <span className="text-xs font-mono text-slate-600">{page.sourceType}</span>
      ),
    },
    {
      key: 'chunks',
      header: 'Chunks',
      className: 'text-right font-mono',
      render: (page) => page.chunkCount,
    },
    {
      key: 'tokens',
      header: 'Tokens',
      className: 'text-right font-mono',
      render: (page) => page.tokenEstimate.toLocaleString(),
    },
    {
      key: 'actions',
      header: 'Actions',
      className: 'w-32 text-right',
      render: (page) => (
        <div className="inline-flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => handleOpenPreview(page)}
            className="inline-flex items-center gap-1 px-2 py-1 text-xs border border-slate-300 bg-white hover:bg-slate-900 hover:text-white cursor-pointer"
            title="Preview cleaned Markdown"
          >
            <Eye className="h-3.5 w-3.5" />
            <span>Preview</span>
          </button>
          <button
            type="button"
            onClick={() => handleDeletePage(page)}
            className="p-1 text-slate-400 border border-slate-200 hover:text-red-600 hover:border-red-300 cursor-pointer"
            title="Delete page"
          >
            <Trash2 className="h-3.5 w-3.5" />
          </button>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-5">
      {/* Pre-Flight Generation Bar */}
      <section className="border-2 border-slate-900 bg-white p-4 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-200 pb-3">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-wider text-slate-500">
              Pre-Flight Cost &amp; Token Estimator
            </p>
            <p className="text-sm font-semibold text-slate-900 mt-0.5">
              Selected{' '}
              <span className="font-mono text-emerald-700">{estimate?.selectedPages ?? 0}</span> pages (
              <span className="font-mono">{estimate?.selectedChunks ?? 0}</span> chunks /{' '}
              <span className="font-mono">
                {(estimate?.totalInputTokens ?? 0).toLocaleString()}
              </span>{' '}
              input tokens) — Est. Gemini cost:{' '}
              <span className="font-mono text-emerald-700">
                ${provider === 'OLLAMA' ? '0.0000' : (estimate?.estimatedGeminiCostUsd ?? 0).toFixed(4)}
              </span>
            </p>
          </div>
          <button
            type="button"
            disabled={generating || (estimate?.selectedChunks ?? 0) === 0}
            onClick={handleGenerateQa}
            className="inline-flex items-center gap-2 bg-emerald-600 text-white px-5 py-2.5 text-xs font-bold uppercase tracking-wider hover:bg-emerald-700 disabled:opacity-40 cursor-pointer"
          >
            <Sparkles className="h-4 w-4" />
            <span>{generating ? 'Generating Q&As...' : 'Generate Q&A'}</span>
          </button>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
              LLM Provider
            </label>
            <select
              value={provider}
              onChange={(e) => handleProviderChange(e.target.value as LlmProvider)}
              className="w-full border border-slate-300 px-3 py-2 text-sm bg-white focus:outline-none focus:border-slate-900"
            >
              <option value="GEMINI">Gemini API (GOOGLE_API_KEY)</option>
              <option value="OLLAMA">Ollama Local ($0 Air-Gapped)</option>
            </select>
          </div>
          <div>
            <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
              Model Name
            </label>
            <input
              type="text"
              value={model}
              onChange={(e) => setModel(e.target.value)}
              className="w-full border border-slate-300 px-3 py-2 text-sm font-mono focus:outline-none focus:border-slate-900"
            />
          </div>
          <div>
            <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-600 mb-1">
              Questions per Chunk
            </label>
            <select
              value={questionsPerChunk}
              onChange={(e) => setQuestionsPerChunk(Number(e.target.value))}
              className="w-full border border-slate-300 px-3 py-2 text-sm font-mono bg-white focus:outline-none focus:border-slate-900"
            >
              {[1, 2, 3, 4, 5].map((n) => (
                <option key={n} value={n}>
                  {n} question{n > 1 ? 's' : ''} / chunk
                </option>
              ))}
            </select>
          </div>
        </div>
      </section>

      {error && (
        <div className="border-l-4 border-red-600 bg-red-50 text-red-900 px-4 py-3 text-sm flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {statusMessage && (
        <div className="border-l-4 border-emerald-600 bg-emerald-50 text-emerald-950 px-4 py-3 text-sm flex items-center justify-between gap-4">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-700" />
            <span>{statusMessage}</span>
          </div>
          <button
            type="button"
            onClick={onGoToQa}
            className="inline-flex items-center gap-1.5 px-3 py-1 bg-slate-900 text-white text-xs font-semibold uppercase tracking-wider hover:bg-slate-800 cursor-pointer"
          >
            <span>Open Q&amp;A Workbench</span>
            <ArrowRight className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {warnings.length > 0 && (
        <div className="border border-amber-400 bg-amber-50 text-amber-950 px-4 py-3 text-xs space-y-1">
          <p className="font-semibold uppercase tracking-wider">Generation Warnings</p>
          {warnings.map((w, idx) => (
            <p key={idx}>• {w}</p>
          ))}
        </div>
      )}

      {/* Crawled Pages Table */}
      {loading ? (
        <div className="border border-slate-300 bg-white p-10 text-center text-sm text-slate-500">
          Loading ingested pages...
        </div>
      ) : (
        <DataTable
          rows={pages}
          columns={columns}
          rowKey={(p) => p.id}
          emptyMessage="No crawled pages or uploaded documents yet. Go to Projects & Ingestion to add content."
        />
      )}

      {/* Markdown & Chunks Preview Drawer */}
      <SlideOverDrawer
        open={previewPage !== null}
        title={previewPage?.pageTitle || 'Page Preview'}
        subtitle={previewPage?.sourceUrlOrFilename}
        onClose={() => setPreviewPage(null)}
      >
        {previewPage && (
          <div className="space-y-4">
            <div className="flex border-b border-slate-300">
              <button
                type="button"
                onClick={() => setPreviewTab('markdown')}
                className={`px-4 py-2 text-xs font-bold uppercase tracking-wider border-b-2 cursor-pointer ${
                  previewTab === 'markdown'
                    ? 'border-slate-900 text-slate-900'
                    : 'border-transparent text-slate-500 hover:text-slate-800'
                }`}
              >
                Cleaned Markdown ({previewPage.tokenEstimate.toLocaleString()} tokens)
              </button>
              <button
                type="button"
                onClick={() => setPreviewTab('chunks')}
                className={`px-4 py-2 text-xs font-bold uppercase tracking-wider border-b-2 cursor-pointer ${
                  previewTab === 'chunks'
                    ? 'border-slate-900 text-slate-900'
                    : 'border-transparent text-slate-500 hover:text-slate-800'
                }`}
              >
                Chunks ({previewChunks.length})
              </button>
            </div>

            {previewTab === 'markdown' ? (
              <pre className="whitespace-pre-wrap font-mono text-xs bg-slate-50 border border-slate-300 p-4 text-slate-800 leading-relaxed">
                {previewPage.cleanedMarkdown}
              </pre>
            ) : (
              <div className="space-y-3">
                {previewChunks.map((chunk) => (
                  <div key={chunk.id} className="border border-slate-300 bg-slate-50 p-3">
                    <div className="flex items-center justify-between text-xs font-semibold text-slate-700 border-b border-slate-200 pb-1.5 mb-2">
                      <span>
                        #{chunk.chunkIndex + 1} — {chunk.sectionHeading}
                      </span>
                      <span className="font-mono text-slate-500">{chunk.tokenEstimate} tokens</span>
                    </div>
                    <pre className="whitespace-pre-wrap font-mono text-xs text-slate-800 leading-relaxed">
                      {chunk.content}
                    </pre>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </SlideOverDrawer>
    </div>
  );
}

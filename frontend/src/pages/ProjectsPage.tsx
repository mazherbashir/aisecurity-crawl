import { useRef, useState } from 'react';
import type { DragEvent, FormEvent } from 'react';
import { Globe, Plus, Trash2, Upload, ArrowRight, CheckCircle2, AlertTriangle } from 'lucide-react';
import { api } from '../api/client';
import type { Project } from '../api/types';

interface ProjectsPageProps {
  projects: Project[];
  selectedProject: Project | null;
  onSelectProject: (project: Project) => void;
  onRefreshProjects: (selectId?: string) => Promise<void>;
  onGoToPages: () => void;
}

export function ProjectsPage({
  projects,
  selectedProject,
  onSelectProject,
  onRefreshProjects,
  onGoToPages,
}: ProjectsPageProps) {
  // New project form
  const [projectName, setProjectName] = useState('');
  const [baseUrl, setBaseUrl] = useState('');
  const [creatingProject, setCreatingProject] = useState(false);

  // Crawl form
  const [seedUrl, setSeedUrl] = useState('');
  const [crawlBu, setCrawlBu] = useState('General');
  const [maxPages, setMaxPages] = useState(4);
  const [maxDepth, setMaxDepth] = useState(1);
  const [includePrefix, setIncludePrefix] = useState('');
  const [excludePatterns, setExcludePatterns] = useState('');
  const [renderJs, setRenderJs] = useState(false);
  const [crawling, setCrawling] = useState(false);

  // Upload form
  const [uploadBu, setUploadBu] = useState('General');
  const [selectedFiles, setSelectedFiles] = useState<File[]>([]);
  const [dragging, setDragging] = useState(false);
  const [uploading, setUploading] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Feedback banners
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [warnings, setWarnings] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);

  const handleCreateProject = async (e: FormEvent) => {
    e.preventDefault();
    if (!projectName.trim()) return;
    setError(null);
    setStatusMessage(null);
    setCreatingProject(true);
    try {
      const created = await api.createProject(projectName.trim(), baseUrl.trim() || undefined);
      setProjectName('');
      setBaseUrl('');
      if (created.baseUrl) {
        setSeedUrl(created.baseUrl);
      }
      await onRefreshProjects(created.id);
      setStatusMessage(`Created project "${created.name}".`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to create project');
    } finally {
      setCreatingProject(false);
    }
  };

  const handleDeleteProject = async (project: Project) => {
    if (!window.confirm(`Delete project "${project.name}" and all its pages and Q&As?`)) {
      return;
    }
    setError(null);
    try {
      await api.deleteProject(project.id);
      await onRefreshProjects();
      setStatusMessage(`Deleted project "${project.name}".`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete project');
    }
  };

  const handleStartCrawl = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedProject) return;
    const targetUrl = seedUrl.trim() || selectedProject.baseUrl || '';
    if (!targetUrl) {
      setError('Please enter a Seed URL to crawl.');
      return;
    }
    setError(null);
    setStatusMessage(null);
    setWarnings([]);
    setCrawling(true);
    try {
      const excludes = excludePatterns
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean);
      const res = await api.startCrawl(selectedProject.id, {
        seedUrl: targetUrl,
        businessUnit: crawlBu.trim() || 'General',
        maxDepth,
        maxPages,
        includePrefix: includePrefix.trim() || undefined,
        excludePatterns: excludes,
        renderJs,
      });
      setWarnings(res.warnings);
      setStatusMessage(`Crawled ${res.pagesCrawled} page(s) and created ${res.chunksCreated} chunk(s).`);
      await onRefreshProjects(selectedProject.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Crawl failed');
    } finally {
      setCrawling(false);
    }
  };

  const handleDrop = (e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    setDragging(false);
    const dropped = Array.from(e.dataTransfer.files);
    if (dropped.length > 0) {
      setSelectedFiles((prev) => [...prev, ...dropped]);
    }
  };

  const handleUpload = async () => {
    if (!selectedProject || selectedFiles.length === 0) return;
    setError(null);
    setStatusMessage(null);
    setWarnings([]);
    setUploading(true);
    try {
      const pages = await api.uploadDocuments(
        selectedProject.id,
        selectedFiles,
        uploadBu.trim() || 'General'
      );
      const totalChunks = pages.reduce((acc, p) => acc + p.chunkCount, 0);
      setSelectedFiles([]);
      setStatusMessage(`Uploaded ${pages.length} document(s) and created ${totalChunks} chunk(s).`);
      await onRefreshProjects(selectedProject.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Upload failed');
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Feedback Banners */}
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
          {selectedProject && selectedProject.pageCount > 0 && (
            <button
              type="button"
              onClick={onGoToPages}
              className="inline-flex items-center gap-1.5 px-3 py-1 bg-slate-900 text-white text-xs font-semibold uppercase tracking-wider hover:bg-slate-800 cursor-pointer"
            >
              <span>Review Crawled Pages</span>
              <ArrowRight className="h-3.5 w-3.5" />
            </button>
          )}
        </div>
      )}
      {warnings.length > 0 && (
        <div className="border border-amber-400 bg-amber-50 text-amber-950 px-4 py-3 text-xs space-y-1">
          <p className="font-semibold uppercase tracking-wider">Warnings</p>
          {warnings.map((w, idx) => (
            <p key={idx}>• {w}</p>
          ))}
        </div>
      )}

      {/* Top Row: Create Project & Project List */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <section className="border border-slate-300 bg-white p-5">
          <h2 className="text-xs font-bold uppercase tracking-wider text-slate-900 border-b border-slate-200 pb-2 mb-4">
            Create New Project
          </h2>
          <form onSubmit={handleCreateProject} className="space-y-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Project Name *
              </label>
              <input
                type="text"
                required
                value={projectName}
                onChange={(e) => setProjectName(e.target.value)}
                placeholder="e.g. Rogers Wireless Eval"
                className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Default Base URL (Optional)
              </label>
              <input
                type="url"
                value={baseUrl}
                onChange={(e) => setBaseUrl(e.target.value)}
                placeholder="https://example.com"
                className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
              />
            </div>
            <button
              type="submit"
              disabled={creatingProject}
              className="w-full inline-flex items-center justify-center gap-2 bg-slate-900 text-white px-4 py-2 text-xs font-semibold uppercase tracking-wider hover:bg-slate-800 disabled:opacity-50 cursor-pointer"
            >
              <Plus className="h-4 w-4" />
              <span>{creatingProject ? 'Creating...' : 'Create Project'}</span>
            </button>
          </form>
        </section>

        <section className="lg:col-span-2 border border-slate-300 bg-white p-5">
          <h2 className="text-xs font-bold uppercase tracking-wider text-slate-900 border-b border-slate-200 pb-2 mb-4">
            Projects ({projects.length})
          </h2>
          {projects.length === 0 ? (
            <p className="text-sm text-slate-500 py-6 text-center">
              Create your first project on the left to start crawling web pages or uploading documents.
            </p>
          ) : (
            <div className="divide-y divide-slate-200 border border-slate-200">
              {projects.map((p) => {
                const isSelected = selectedProject?.id === p.id;
                return (
                  <div
                    key={p.id}
                    onClick={() => {
                      onSelectProject(p);
                      if (p.baseUrl) setSeedUrl(p.baseUrl);
                    }}
                    className={`px-4 py-3 flex items-center justify-between gap-4 cursor-pointer transition-colors ${
                      isSelected ? 'bg-slate-900 text-white' : 'bg-white hover:bg-slate-50 text-slate-900'
                    }`}
                  >
                    <div className="min-w-0">
                      <p className="text-sm font-semibold truncate">{p.name}</p>
                      <p className={`text-xs truncate ${isSelected ? 'text-slate-300' : 'text-slate-500'}`}>
                        {p.baseUrl || 'No base URL set'}
                      </p>
                    </div>
                    <div className="flex items-center gap-4 shrink-0">
                      <div className="text-right text-xs">
                        <span className="font-mono font-semibold">{p.pageCount}</span> pages ·{' '}
                        <span className="font-mono font-semibold">{p.qaCount}</span> Q&amp;As ({p.approvedQaCount} approved)
                      </div>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          handleDeleteProject(p);
                        }}
                        className={`p-1.5 border cursor-pointer ${
                          isSelected
                            ? 'border-slate-700 text-slate-300 hover:text-red-400 hover:border-red-400'
                            : 'border-slate-200 text-slate-400 hover:text-red-600 hover:border-red-300'
                        }`}
                        title="Delete project"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>
      </div>

      {/* Bottom Row: Quick Crawl & Document Upload (requires selected project) */}
      {selectedProject && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Quick Crawl Form */}
          <section className="border border-slate-300 bg-white p-5">
            <div className="flex items-center gap-2 border-b border-slate-200 pb-2 mb-4">
              <Globe className="h-4 w-4 text-slate-900" />
              <h2 className="text-xs font-bold uppercase tracking-wider text-slate-900">
                Quick Web Crawl — {selectedProject.name}
              </h2>
            </div>

            <form onSubmit={handleStartCrawl} className="space-y-3">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Root / Seed URL *
                </label>
                <input
                  type="url"
                  required
                  value={seedUrl}
                  onChange={(e) => setSeedUrl(e.target.value)}
                  placeholder={selectedProject.baseUrl || 'https://example.com/docs'}
                  className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
                />
              </div>

              <div className="grid grid-cols-3 gap-3">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    Business Unit
                  </label>
                  <input
                    type="text"
                    value={crawlBu}
                    onChange={(e) => setCrawlBu(e.target.value)}
                    placeholder="Wireless"
                    className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    Max Pages
                  </label>
                  <input
                    type="number"
                    min={1}
                    max={200}
                    value={maxPages}
                    onChange={(e) => setMaxPages(Number(e.target.value))}
                    className="w-full border border-slate-300 px-3 py-2 text-sm font-mono focus:outline-none focus:border-slate-900"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    Max Depth
                  </label>
                  <input
                    type="number"
                    min={0}
                    max={5}
                    value={maxDepth}
                    onChange={(e) => setMaxDepth(Number(e.target.value))}
                    className="w-full border border-slate-300 px-3 py-2 text-sm font-mono focus:outline-none focus:border-slate-900"
                  />
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    Include URL Prefix (Optional)
                  </label>
                  <input
                    type="text"
                    value={includePrefix}
                    onChange={(e) => setIncludePrefix(e.target.value)}
                    placeholder="https://example.com/plans"
                    className="w-full border border-slate-300 px-3 py-2 text-xs focus:outline-none focus:border-slate-900"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    Exclude Substrings (Comma-sep)
                  </label>
                  <input
                    type="text"
                    value={excludePatterns}
                    onChange={(e) => setExcludePatterns(e.target.value)}
                    placeholder="/login, /cart, /privacy"
                    className="w-full border border-slate-300 px-3 py-2 text-xs focus:outline-none focus:border-slate-900"
                  />
                </div>
              </div>

              <label className="flex items-center gap-2 pt-1 text-xs text-slate-800 cursor-pointer select-none">
                <input
                  type="checkbox"
                  checked={renderJs}
                  onChange={(e) => setRenderJs(e.target.checked)}
                  className="h-4 w-4 accent-slate-900"
                />
                <span>
                  <strong>Render JavaScript (Playwright)</strong> — slower, use for SPA sites
                </span>
              </label>

              <button
                type="submit"
                disabled={crawling}
                className="w-full bg-slate-900 text-white px-4 py-2.5 text-xs font-semibold uppercase tracking-wider hover:bg-slate-800 disabled:opacity-50 cursor-pointer"
              >
                {crawling ? 'Crawling & Chunking...' : 'Start Crawl'}
              </button>
            </form>
          </section>

          {/* Document Upload Dropzone */}
          <section className="border border-slate-300 bg-white p-5 flex flex-col">
            <div className="flex items-center gap-2 border-b border-slate-200 pb-2 mb-4">
              <Upload className="h-4 w-4 text-slate-900" />
              <h2 className="text-xs font-bold uppercase tracking-wider text-slate-900">
                Upload Client Documents — {selectedProject.name}
              </h2>
            </div>

            <div className="space-y-3 flex-1 flex flex-col">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Business Unit Tag
                </label>
                <input
                  type="text"
                  value={uploadBu}
                  onChange={(e) => setUploadBu(e.target.value)}
                  placeholder="Internet, Wireless, Billing..."
                  className="w-full border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:border-slate-900"
                />
              </div>

              <div
                onDragOver={(e) => {
                  e.preventDefault();
                  setDragging(true);
                }}
                onDragLeave={() => setDragging(false)}
                onDrop={handleDrop}
                onClick={() => fileInputRef.current?.click()}
                className={`flex-1 min-h-[140px] border-2 border-dashed p-6 flex flex-col items-center justify-center text-center cursor-pointer transition-colors ${
                  dragging
                    ? 'border-slate-900 bg-slate-100'
                    : 'border-slate-300 bg-slate-50 hover:border-slate-500'
                }`}
              >
                <Upload className="h-6 w-6 text-slate-500 mb-2" />
                <p className="text-sm font-medium text-slate-800">
                  Drag &amp; drop files here, or click to browse
                </p>
                <p className="text-xs text-slate-500 mt-1">
                  Supports .pdf, .docx, .md, .txt (max 25MB per file)
                </p>
                <input
                  ref={fileInputRef}
                  type="file"
                  multiple
                  accept=".pdf,.docx,.md,.markdown,.txt"
                  className="hidden"
                  onChange={(e) => {
                    if (e.target.files) {
                      setSelectedFiles((prev) => [...prev, ...Array.from(e.target.files!)]);
                    }
                  }}
                />
              </div>

              {selectedFiles.length > 0 && (
                <div className="border border-slate-200 bg-slate-50 p-2.5 space-y-1 max-h-28 overflow-y-auto">
                  {selectedFiles.map((f, idx) => (
                    <div key={`${f.name}-${idx}`} className="flex items-center justify-between text-xs">
                      <span className="truncate font-mono">{f.name}</span>
                      <button
                        type="button"
                        onClick={() => setSelectedFiles((prev) => prev.filter((_, i) => i !== idx))}
                        className="text-red-600 hover:underline ml-2 cursor-pointer"
                      >
                        Remove
                      </button>
                    </div>
                  ))}
                </div>
              )}

              <button
                type="button"
                disabled={uploading || selectedFiles.length === 0}
                onClick={handleUpload}
                className="w-full bg-slate-900 text-white px-4 py-2.5 text-xs font-semibold uppercase tracking-wider hover:bg-slate-800 disabled:opacity-50 cursor-pointer"
              >
                {uploading
                  ? 'Extracting & Chunking...'
                  : `Upload & Parse (${selectedFiles.length} file${selectedFiles.length === 1 ? '' : 's'})`}
              </button>
            </div>
          </section>
        </div>
      )}
    </div>
  );
}

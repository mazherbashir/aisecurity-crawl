import type { ReactNode } from 'react';
import { Database, FileText, FolderKanban, Sparkles } from 'lucide-react';
import type { Project } from '../api/types';

export type ActiveTab = 'projects' | 'pages' | 'qa';

interface LayoutProps {
  activeTab: ActiveTab;
  onTabChange: (tab: ActiveTab) => void;
  projects: Project[];
  selectedProject: Project | null;
  onSelectProject: (project: Project) => void;
  children: ReactNode;
}

export function Layout({
  activeTab,
  onTabChange,
  projects,
  selectedProject,
  onSelectProject,
  children,
}: LayoutProps) {
  const navItems: { id: ActiveTab; label: string; icon: ReactNode; badge?: number }[] = [
    {
      id: 'projects',
      label: '1. Projects & Ingestion',
      icon: <FolderKanban className="h-4 w-4" />,
      badge: projects.length,
    },
    {
      id: 'pages',
      label: '2. Crawled Pages & Estimator',
      icon: <FileText className="h-4 w-4" />,
      badge: selectedProject?.pageCount,
    },
    {
      id: 'qa',
      label: '3. Q&A Workbench & Export',
      icon: <Sparkles className="h-4 w-4" />,
      badge: selectedProject?.qaCount,
    },
  ];

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 text-slate-900">
      {/* Top Enterprise Header */}
      <header className="bg-slate-950 text-white border-b border-slate-800">
        <div className="max-w-7xl mx-auto px-6 h-14 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="h-8 w-8 bg-emerald-500 text-slate-950 flex items-center justify-center font-bold">
              <Database className="h-4 w-4" />
            </div>
            <div>
              <h1 className="text-sm font-semibold tracking-wide uppercase">
                RAG Ground-Truth &amp; Promptfoo Generator
              </h1>
            </div>
          </div>

          {/* Active Project Selector */}
          <div className="flex items-center gap-3">
            <span className="text-xs uppercase tracking-wider text-slate-400">Active Project</span>
            <select
              className="bg-slate-900 border border-slate-700 text-white text-sm px-3 py-1.5 min-w-[220px] focus:outline-none focus:border-emerald-400"
              value={selectedProject?.id ?? ''}
              onChange={(e) => {
                const found = projects.find((p) => p.id === e.target.value);
                if (found) onSelectProject(found);
              }}
              disabled={projects.length === 0}
            >
              {projects.length === 0 ? (
                <option value="">No projects yet</option>
              ) : (
                projects.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name} ({p.pageCount} pages / {p.qaCount} Q&amp;As)
                  </option>
                ))
              )}
            </select>
          </div>
        </div>

        {/* Navigation Tabs */}
        <nav className="bg-slate-900 border-t border-slate-800">
          <div className="max-w-7xl mx-auto px-6 flex items-center gap-1">
            {navItems.map((item) => {
              const isActive = activeTab === item.id;
              const disabled = item.id !== 'projects' && !selectedProject;
              return (
                <button
                  key={item.id}
                  type="button"
                  disabled={disabled}
                  onClick={() => onTabChange(item.id)}
                  className={`flex items-center gap-2 px-4 py-3 text-xs font-semibold uppercase tracking-wider border-b-2 transition-colors cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed ${
                    isActive
                      ? 'border-emerald-400 text-white bg-slate-800/70'
                      : 'border-transparent text-slate-400 hover:text-white hover:bg-slate-800/40'
                  }`}
                >
                  {item.icon}
                  <span>{item.label}</span>
                  {item.badge !== undefined && (
                    <span className="ml-1 px-1.5 py-0.5 text-[10px] bg-slate-800 text-slate-200 border border-slate-700">
                      {item.badge}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </nav>
      </header>

      {/* Main Content */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-6 py-6">{children}</main>
    </div>
  );
}

import { useCallback, useEffect, useState } from 'react';
import { api } from './api/client';
import type { Project } from './api/types';
import { Layout } from './components/Layout';
import type { ActiveTab } from './components/Layout';
import { ProjectsPage } from './pages/ProjectsPage';
import { PagesReviewPage } from './pages/PagesReviewPage';
import { QaWorkbenchPage } from './pages/QaWorkbenchPage';

export default function App() {
  const [activeTab, setActiveTab] = useState<ActiveTab>('projects');
  const [projects, setProjects] = useState<Project[]>([]);
  const [selectedProjectId, setSelectedProjectId] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  const refreshProjects = useCallback(async (selectId?: string) => {
    try {
      setLoadError(null);
      const list = await api.listProjects();
      setProjects(list);
      setSelectedProjectId((current) => {
        if (selectId && list.some((p) => p.id === selectId)) {
          return selectId;
        }
        if (current && list.some((p) => p.id === current)) {
          return current;
        }
        return list.length > 0 ? list[0].id : null;
      });
    } catch (err) {
      setLoadError(err instanceof Error ? err.message : 'Unable to connect to backend API on port 8080.');
    }
  }, []);

  useEffect(() => {
    refreshProjects();
  }, [refreshProjects]);

  const selectedProject = projects.find((p) => p.id === selectedProjectId) ?? null;

  return (
    <Layout
      activeTab={activeTab}
      onTabChange={setActiveTab}
      projects={projects}
      selectedProject={selectedProject}
      onSelectProject={(project) => setSelectedProjectId(project.id)}
    >
      {loadError && (
        <div className="mb-4 border-l-4 border-red-600 bg-red-50 text-red-900 px-4 py-3 text-sm">
          {loadError}
        </div>
      )}

      {activeTab === 'projects' && (
        <ProjectsPage
          projects={projects}
          selectedProject={selectedProject}
          onSelectProject={(p) => setSelectedProjectId(p.id)}
          onRefreshProjects={refreshProjects}
          onGoToPages={() => setActiveTab('pages')}
        />
      )}

      {activeTab === 'pages' && selectedProject && (
        <PagesReviewPage
          project={selectedProject}
          onRefreshProjects={refreshProjects}
          onGoToQa={() => setActiveTab('qa')}
        />
      )}

      {activeTab === 'qa' && selectedProject && (
        <QaWorkbenchPage
          project={selectedProject}
          onRefreshProjects={refreshProjects}
        />
      )}
    </Layout>
  );
}

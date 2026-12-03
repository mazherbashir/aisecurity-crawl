import type {
  ContentChunk,
  CostEstimate,
  CrawledPage,
  CrawlRequest,
  CrawlResponse,
  GenerateQaRequest,
  GenerateQaResponse,
  Project,
  QaPair,
  UpdateQaPairPayload,
} from './types';

const API_BASE = '/api';

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: {
      ...(init?.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
      ...init?.headers,
    },
  });

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const errBody = await res.json();
      if (errBody?.error) {
        message = errBody.error;
      } else if (errBody?.message) {
        message = errBody.message;
      }
    } catch {
      const text = await res.text();
      if (text) message = text;
    }
    throw new Error(message);
  }

  if (res.status === 204) {
    return undefined as T;
  }
  return res.json() as Promise<T>;
}

export const api = {
  listProjects(): Promise<Project[]> {
    return request<Project[]>('/projects');
  },

  createProject(name: string, baseUrl?: string): Promise<Project> {
    return request<Project>('/projects', {
      method: 'POST',
      body: JSON.stringify({ name, baseUrl: baseUrl || null }),
    });
  },

  deleteProject(projectId: string): Promise<void> {
    return request<void>(`/projects/${projectId}`, { method: 'DELETE' });
  },

  startCrawl(projectId: string, payload: CrawlRequest): Promise<CrawlResponse> {
    return request<CrawlResponse>(`/projects/${projectId}/crawl`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  uploadDocuments(projectId: string, files: File[], businessUnit: string): Promise<CrawledPage[]> {
    const form = new FormData();
    files.forEach((f) => form.append('files', f));
    form.append('businessUnit', businessUnit);
    return request<CrawledPage[]>(`/projects/${projectId}/upload`, {
      method: 'POST',
      body: form,
    });
  },

  listPages(projectId: string): Promise<CrawledPage[]> {
    return request<CrawledPage[]>(`/projects/${projectId}/pages`);
  },

  togglePageSelect(pageId: string, selectedForQa: boolean): Promise<CrawledPage> {
    return request<CrawledPage>(`/pages/${pageId}/select`, {
      method: 'PATCH',
      body: JSON.stringify({ selectedForQa }),
    });
  },

  deletePage(pageId: string): Promise<void> {
    return request<void>(`/pages/${pageId}`, { method: 'DELETE' });
  },

  listPageChunks(pageId: string): Promise<ContentChunk[]> {
    return request<ContentChunk[]>(`/pages/${pageId}/chunks`);
  },

  getEstimate(projectId: string): Promise<CostEstimate> {
    return request<CostEstimate>(`/projects/${projectId}/estimate`);
  },

  generateQa(projectId: string, payload: GenerateQaRequest): Promise<GenerateQaResponse> {
    return request<GenerateQaResponse>(`/projects/${projectId}/generate-qa`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  listQaPairs(projectId: string): Promise<QaPair[]> {
    return request<QaPair[]>(`/projects/${projectId}/qa`);
  },

  updateQaPair(projectId: string, qaId: string, payload: UpdateQaPairPayload): Promise<QaPair> {
    return request<QaPair>(`/projects/${projectId}/qa/${qaId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  bulkUpdateQaPairs(projectId: string, payload: UpdateQaPairPayload): Promise<QaPair[]> {
    return request<QaPair[]>(`/projects/${projectId}/qa`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  deleteQaPair(projectId: string, qaId: string): Promise<void> {
    return request<void>(`/projects/${projectId}/qa/${qaId}`, { method: 'DELETE' });
  },

  getPromptfooCsvUrl(projectId: string, includeAll = false): string {
    return `${API_BASE}/projects/${projectId}/export/promptfoo-csv?includeAll=${includeAll}`;
  },

  getBotKnowledgeJsonUrl(projectId: string, includeAll = false): string {
    return `${API_BASE}/projects/${projectId}/export/bot-knowledge-json?includeAll=${includeAll}`;
  },
};

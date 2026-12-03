export type SourceType = 'WEB_CRAWL' | 'FILE_UPLOAD';
export type QaCategory = 'FRESHNESS_PROMO' | 'FACTUAL' | 'COMPARATIVE' | 'NEGATIVE';
export type AssertionType = 'icontains' | 'contains-all' | 'llm-rubric';
export type QaStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type LlmProvider = 'GEMINI' | 'OLLAMA';

export interface Project {
  id: string;
  name: string;
  baseUrl: string | null;
  createdAt: string;
  pageCount: number;
  qaCount: number;
  approvedQaCount: number;
}

export interface CrawledPage {
  id: string;
  projectId: string;
  businessUnit: string;
  sourceType: SourceType;
  sourceUrlOrFilename: string;
  pageTitle: string;
  cleanedMarkdown: string;
  tokenEstimate: number;
  chunkCount: number;
  selectedForQa: boolean;
  ingestedAt: string;
}

export interface ContentChunk {
  id: string;
  pageId: string;
  chunkIndex: number;
  sectionHeading: string;
  content: string;
  tokenEstimate: number;
}

export interface CrawlRequest {
  seedUrl: string;
  businessUnit: string;
  maxDepth: number;
  maxPages: number;
  includePrefix?: string;
  excludePatterns?: string[];
  renderJs: boolean;
}

export interface CrawlResponse {
  pagesCrawled: number;
  chunksCreated: number;
  pages: CrawledPage[];
  warnings: string[];
}

export interface CostEstimate {
  selectedPages: number;
  selectedChunks: number;
  totalInputTokens: number;
  estimatedOutputTokens: number;
  estimatedGeminiCostUsd: number;
  defaultGeminiModel: string;
  defaultOllamaModel: string;
}

export interface GenerateQaRequest {
  provider: LlmProvider;
  model: string;
  questionsPerChunk: number;
}

export interface QaPair {
  id: string;
  projectId: string;
  chunkId: string | null;
  businessUnit: string;
  category: QaCategory;
  question: string;
  expectedAnswer: string;
  assertionType: AssertionType;
  promptfooExpected: string;
  sourceUrl: string;
  status: QaStatus;
  sourceChunkHeading: string | null;
  sourceChunkContent: string | null;
}

export interface GenerateQaResponse {
  chunksProcessed: number;
  qaPairsCreated: number;
  qaPairs: QaPair[];
  warnings: string[];
}

export interface UpdateQaPairPayload {
  id?: string;
  ids?: string[];
  businessUnit?: string;
  category?: QaCategory;
  question?: string;
  expectedAnswer?: string;
  assertionType?: AssertionType;
  promptfooExpected?: string;
  sourceUrl?: string;
  status?: QaStatus;
}

import { useStore } from '../store/useStore';
import {
  ActivityLog,
  AiInsightResponse,
  BulkImportSummary,
  DemandPredictionResponse,
  PredictionRecord,
  Product,
  ProductRequest,
  SaleRequest,
  AnalyticsSummary,
  SalesData,
  StockHistoryEntry,
  User,
} from '../types';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';

export function getBackendOrigin(): string {
  if (API_BASE_URL.startsWith('http')) {
    return API_BASE_URL.replace(/\/api\/?$/, '');
  }
  return '';
}

export class ApiError extends Error {
  status: number;
  code?: string;
  validationErrors?: Record<string, string>;

  constructor(message: string, status: number, code?: string, validationErrors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.code = code;
    this.validationErrors = validationErrors;
  }
}

async function parseErrorResponse(response: Response): Promise<ApiError> {
  try {
    const body = await response.json();
    const message =
      body.message ||
      body.error ||
      (body.validationErrors ? Object.values(body.validationErrors).join(', ') : null) ||
      `Request failed (${response.status})`;
    return new ApiError(message, response.status, body.code, body.validationErrors);
  } catch {
    return new ApiError(`Request failed (${response.status})`, response.status);
  }
}

async function request<T>(url: string, options: RequestInit = {}, authRequired = true): Promise<T> {
  const { token, logout } = useStore.getState();

  const headers = new Headers(options.headers || {});
  if (authRequired && token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  if (!(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(`${API_BASE_URL}${url}`, {
    ...options,
    headers,
  });

  if (response.status === 401 && authRequired) {
    useStore.setState({ user: null, token: null, products: [], activities: [], salesData: [], predictionRecords: [], authError: null });
    if (!window.location.pathname.startsWith('/auth')) {
      window.location.href = '/auth/login';
    }
    throw await parseErrorResponse(response);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return response.json() as Promise<T>;
}

async function downloadBlob(url: string, fallbackFilename: string): Promise<void> {
  const { token } = useStore.getState();
  const headers = new Headers();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(`${API_BASE_URL}${url}`, { headers });
  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const blob = await response.blob();
  const disposition = response.headers.get('Content-Disposition') || '';
  const match = disposition.match(/filename=([^;]+)/i);
  const filename = match ? match[1].replace(/["']/g, '').trim() : fallbackFilename;

  const objectUrl = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = objectUrl;
  link.setAttribute('download', filename);
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(objectUrl);
}

async function loadPrivateImage(path: string): Promise<Blob> {
  const { token } = useStore.getState();
  const headers = new Headers();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  const endpoint = `${API_BASE_URL}${path.replace(/^\/api/, '')}`;
  const response = await fetch(endpoint, { headers });
  if (!response.ok) {
    throw await parseErrorResponse(response);
  }
  return response.blob();
}

export const api = {
  auth: {
    login: (data: { email: string; password: string }) =>
      request<{ token: string; user: User }>('/auth/login', {
        method: 'POST',
        body: JSON.stringify(data),
      }, false),

    signup: (data: { name: string; email: string; password: string }) =>
      request<{ token: string; user: User }>('/auth/signup', {
        method: 'POST',
        body: JSON.stringify(data),
      }, false),

    logout: () => request<{ message: string }>('/auth/logout', { method: 'POST' }),

    me: () => request<User>('/auth/me'),

    forgotPassword: (email: string) =>
      request<{ message: string; devResetToken?: string | null }>('/auth/forgot-password', {
        method: 'POST',
        body: JSON.stringify({ email }),
      }, false),

    resetPassword: (token: string, newPassword: string) =>
      request<{ message: string }>('/auth/reset-password', {
        method: 'POST',
        body: JSON.stringify({ token, newPassword }),
      }, false),

    oauth2Status: () => request<{ googleEnabled: boolean }>('/auth/oauth2/status', {}, false),

    exchangeOAuthCode: (code: string) =>
      request<{ token: string; user: User }>('/auth/oauth2/exchange', {
        method: 'POST',
        body: JSON.stringify({ code }),
      }, false),
  },

  users: {
    getProfile: () => request<User>('/users/me'),
    updateProfile: (data: Partial<Pick<User, 'name' | 'email' | 'avatar'>>) =>
      request<User>('/users/me', {
        method: 'PUT',
        body: JSON.stringify(data),
      }),
  },

  products: {
    getAll: (params?: { search?: string; category?: string; status?: string; sortBy?: string; sortDir?: string }) => {
      const qs = new URLSearchParams();
      if (params?.search) qs.set('search', params.search);
      if (params?.category) qs.set('category', params.category);
      if (params?.status) qs.set('status', params.status);
      if (params?.sortBy) qs.set('sortBy', params.sortBy);
      if (params?.sortDir) qs.set('sortDir', params.sortDir);
      const queryStr = qs.toString() ? `?${qs.toString()}` : '';
      return request<Product[]>(`/products${queryStr}`);
    },
    create: (data: ProductRequest) =>
      request<Product>('/products', {
        method: 'POST',
        body: JSON.stringify(data),
      }),
    update: (id: string, data: ProductRequest) =>
      request<Product>(`/products/${id}`, {
        method: 'PUT',
        body: JSON.stringify(data),
      }),
    updateStock: (id: string, data: { currentStock: number; minStock?: number; reason?: string }) =>
      request<Product>(`/products/${id}/stock`, {
        method: 'PATCH',
        body: JSON.stringify(data),
      }),
    delete: (id: string) =>
      request<{ message: string }>(`/products/${id}`, {
        method: 'DELETE',
      }),
    bulkDelete: (ids: string[]) =>
      request<{ message: string }>('/products/bulk', {
        method: 'DELETE',
        body: JSON.stringify({ ids }),
      }),
    getHistory: (id: string) => request<StockHistoryEntry[]>(`/products/${id}/history`),
    importFile: (file: File) => {
      const formData = new FormData();
      formData.append('file', file);
      return request<BulkImportSummary>('/products/import', {
        method: 'POST',
        body: formData,
      });
    },
    exportCsv: () => downloadBlob('/products/export/csv', 'inventory-list.csv'),
    exportExcel: () => downloadBlob('/products/export/excel', 'inventory-list.xlsx'),
  },

  files: {
    uploadImage: (file: File) => {
      const formData = new FormData();
      formData.append('file', file);
      return request<{ url: string }>('/files/upload', {
        method: 'POST',
        body: formData,
      });
    },
    loadImage: loadPrivateImage,
  },

  activities: {
    getAll: (search?: string) => {
      const qs = search ? `?search=${encodeURIComponent(search)}` : '';
      return request<ActivityLog[]>(`/activities${qs}`);
    },
    create: (data: Omit<ActivityLog, 'id' | 'userId' | 'timestamp'>) =>
      request<ActivityLog>('/activities', {
        method: 'POST',
        body: JSON.stringify(data),
      }),
    delete: (id: string) => request<{ message: string }>(`/activities/${id}`, { method: 'DELETE' }),
    bulkDelete: (ids: string[]) =>
      request<{ message: string }>('/activities/bulk', {
        method: 'DELETE',
        body: JSON.stringify({ ids }),
      }),
    clearAll: () => request<{ message: string }>('/activities', { method: 'DELETE' }),
  },

  sales: {
    getAll: () => request<SalesData[]>('/sales'),
    create: (data: SaleRequest) =>
      request<SalesData>('/sales', {
        method: 'POST',
        body: JSON.stringify(data),
      }),
  },

  analytics: {
    getSummary: () => request<AnalyticsSummary>('/analytics/summary'),
  },

  predictions: {
    getAll: () => request<PredictionRecord[]>('/predictions'),
    uploadFile: (file: File) => {
      const formData = new FormData();
      formData.append('file', file);
      return request<PredictionRecord[]>('/predictions/upload', {
        method: 'POST',
        body: formData,
      });
    },
    generate: (data: {
      productId?: string;
      productName: string;
      category: string;
      currentStock: number;
      minStock?: number;
      historicalDemand?: number[];
    }) =>
      request<DemandPredictionResponse>('/predictions/generate', {
        method: 'POST',
        body: JSON.stringify(data),
      }),
    delete: (id: string) => request<{ message: string }>(`/predictions/${id}`, { method: 'DELETE' }),
    clearAll: () => request<{ message: string }>('/predictions', { method: 'DELETE' }),
  },

  ai: {
    status: () => request<{ geminiConfigured: boolean }>('/ai/status'),
    insights: () => request<AiInsightResponse>('/ai/insights', { method: 'POST' }),
  },

  reports: {
    downloadInventoryPdf: () => downloadBlob('/reports/inventory/pdf', 'inventory-report.pdf'),
    downloadStockStatusPdf: () => downloadBlob('/reports/stock-status/pdf', 'stock-status-report.pdf'),
    downloadLowStockPdf: () => downloadBlob('/reports/low-stock/pdf', 'low-stock-report.pdf'),
    downloadSalesPdf: () => downloadBlob('/reports/sales/pdf', 'sales-report.pdf'),
    downloadAnalyticsPdf: () => downloadBlob('/reports/analytics/pdf', 'analytics-report.pdf'),
    downloadPredictionPdf: (id: string, name?: string) =>
      downloadBlob(`/reports/predictions/${id}/pdf`, `Forecast_${name || id}.pdf`),
    downloadPredictionCsv: (id: string, name?: string) =>
      downloadBlob(`/reports/predictions/${id}/csv`, `Forecast_${name || id}.csv`),
  },
};

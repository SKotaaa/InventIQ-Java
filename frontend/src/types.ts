export interface Product {
  id: string;
  userId: string;
  name: string;
  sku: string;
  category: string;
  currentStock: number;
  minStock: number;
  price: number;
  status: 'In Stock' | 'Low Stock' | 'Excess Stock' | 'No Stock';
  prediction: number;
  confidence: number;
  trend?: 'High' | 'Stable' | 'Declining' | 'Target Reached';
  history?: number[];
  lastUpdated: string;
  image: string;
  createdAt: string;
  analytics?: {
    percentFromAvg: number | null;
    probabilityScore: number | null;
    probability: number | null;
    trendLabel: string;
    trendValue: number | null;
    direction: string;
    health: 'No Stock' | 'Low Stock' | 'In Stock' | 'Excess Stock';
  };
}

export interface StockHistoryEntry {
  id: string;
  productId: string;
  previousStock: number;
  newStock: number;
  delta: number;
  reason: string;
  recordedAt: string;
}

export interface SalesData {
  id: string;
  date: string;
  actual: number;
  predicted: number;
  userId: string;
  productId?: string | null;
}

export interface ActivityLog {
  id: string;
  userId: string;
  type: 'stock_alert' | 'forecast_update' | 'market_report' | 'inventory_change';
  title: string;
  description: string;
  timestamp: string;
  severity: 'info' | 'warning' | 'error' | 'success';
}

export interface User {
  id: string;
  name: string;
  email: string;
  role: string;
  avatar: string;
  authProvider?: string;
  passwordResetRequired?: boolean;
  createdAt: string;
}

export interface PredictionRecord {
  id: string;
  userId: string;
  productId?: string | null;
  productName: string;
  historicalData: { month: string; value: number | null }[];
  predictedValue: number;
  confidence: number;
  suggestedStock: number;
  trend: 'Increasing' | 'Decreasing' | 'Stable' | 'Volatile' | 'Insufficient Data';
  dataSource: 'historical' | 'inventory' | 'generic';
  dataQuality: 'high' | 'medium' | 'low';
  aiPowered?: boolean;
  aiSummary?: string;
  createdAt: string;
}

export interface BulkImportSummary {
  importedCount: number;
  skippedCount: number;
  duplicateSkuCount: number;
  salesDataPoints: number;
  totalStockUploaded: number;
  duplicateSkus: string[];
  invalidRows: string[];
  products: Product[];
}

export interface AiInsightResponse {
  summary: string;
  opportunity: string;
  risk: string;
  aiPowered: boolean;
  source: string;
  warning?: string | null;
}

export interface DemandPredictionResponse {
  predictedDemand: number;
  confidence: number;
  suggestedStock: number;
  trend: string;
  rationale: string;
  aiPowered: boolean;
  source: string;
  warning?: string | null;
}

export interface ProductRequest {
  name: string;
  sku?: string | null;
  category: string;
  currentStock: number;
  minStock: number;
  price: number;
  prediction?: number | null;
  confidence?: number | null;
  trend?: 'High' | 'Stable' | 'Declining' | 'Target Reached' | null;
  history?: (number | null)[];
  image?: string | null;
}

export interface SaleRequest {
  productId?: string | null;
  date: string;
  actual: number;
  predicted: number;
}

export interface AnalyticsSummary {
  totalProducts: number;
  totalStockUnits: number;
  totalInventoryValue: number;
  inStockCount: number;
  lowStockCount: number;
  excessStockCount: number;
  outOfStockCount: number;
  stockLevelPct: number | null;
  optimizationScore: number;
  avgConfidence: number | null;
  demandForecastPct: number | null;
  categoryDistribution: Array<{
    category: string;
    totalStock: number;
    productCount: number;
    totalValue: number;
  }>;
  monthlyTrends: Array<{
    month: string;
    actual: number | null;
    predicted: number | null;
  }>;
  productPerformance: Array<{
    productId: string;
    name: string;
    sku: string;
    category: string;
    currentStock: number;
    minStock: number;
    status: string;
    trendValue: number | null;
    trendLabel: string;
    probabilityScore: number | null;
    percentFromAvg: number | null;
  }>;
}

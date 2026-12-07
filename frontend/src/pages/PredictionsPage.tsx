import React, { useState, useMemo } from 'react';
import { 
  TrendingUp, 
  Zap, 
  Upload,
  Cpu,
  ArrowUpRight,
  Settings2,
  Trash2,
  Download,
  FileText,
  Loader2,
  AlertCircle
} from 'lucide-react';
import { Card } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { Badge } from '../components/ui/Badge';
import { cn } from '../lib/utils';
import { AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';
import { useStore } from '../store/useStore';
import { toast } from 'react-hot-toast';
import { api } from '../lib/api';

export const PredictionsPage = () => {
  const { user, predictionRecords, refreshPredictions, refreshActivities } = useStore();
  const [loading, setLoading] = useState(false);
  const [selectedProductId, setSelectedProductId] = useState<string | null>(null);
  const [isClearModalOpen, setIsClearModalOpen] = useState(false);

  const selectedRecord = useMemo(() => {
    if (selectedProductId) {
      return predictionRecords.find(r => r.id === selectedProductId) || predictionRecords[0] || null;
    }
    return predictionRecords[0] || null;
  }, [predictionRecords, selectedProductId]);

  const chartData = useMemo(() => {
    if (!selectedRecord) return [];

    const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

    const actual: (number | null)[] = MONTHS.map(m => {
      const hist = selectedRecord.historicalData.find(d => d.month === m);
      return hist && hist.value !== null && hist.value !== undefined ? hist.value : null;
    });

    const lastIndex = (() => {
      for (let i = actual.length - 1; i >= 0; i--) {
        if (actual[i] !== null) return i;
      }
      return -1;
    })();

    if (lastIndex === -1) return [];

    const predicted: (number | null)[] = [...actual];
    for (let i = lastIndex + 1; i < 12; i++) {
      const prev = predicted[i - 1] as number;
      const prev2 = (predicted[i - 2] ?? prev) as number;
      const trend = prev - prev2;
      predicted[i] = Math.max(0, Math.round(prev + trend * 0.8));
    }

    return MONTHS.map((m, i) => ({
      date: m,
      actual: i <= lastIndex ? actual[i] : null,
      predicted: i >= lastIndex ? predicted[i] : null,
    }));
  }, [selectedRecord]);
  
  const CustomTooltip = ({ active, payload, label }: any) => {
    if (!active || !payload || !payload.length) return null;
    const hasValue = payload.some((p: any) => p.value !== null && p.value !== undefined);
    if (!hasValue) return null;

    return (
      <div style={{
        backgroundColor: 'var(--color-surface)',
        borderRadius: '14px',
        border: '1px solid var(--color-outline-variant)',
        boxShadow: '0 16px 48px rgba(0,0,0,0.14)',
        fontFamily: 'Inter',
        color: 'var(--color-on-surface)',
        padding: '14px 18px',
        minWidth: '170px'
      }}>
        <p style={{ fontWeight: 800, marginBottom: '10px', fontSize: '13px', letterSpacing: '0.03em' }}>{label}</p>
        {payload.map((p: any) => {
          if (p.value === null || p.value === undefined) return null;
          const isActual = p.dataKey === 'actual';
          return (
            <div key={p.dataKey} style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              gap: '20px',
              marginBottom: '6px'
            }}>
              <span style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '12px', fontWeight: 600, color: 'var(--color-on-surface-variant)' }}>
                <span style={{ width: 8, height: 8, borderRadius: '50%', backgroundColor: isActual ? 'var(--color-primary)' : 'var(--color-secondary)', display: 'inline-block', flexShrink: 0 }} />
                {isActual ? 'Actual' : 'Forecast'}
              </span>
              <span style={{ fontWeight: 800, fontSize: '13px', color: isActual ? 'var(--color-primary)' : 'var(--color-secondary)' }}>
                {p.value.toLocaleString()}
              </span>
            </div>
          );
        })}
      </div>
    );
  };

  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !user) return;

    setLoading(true);
    try {
      const created = await api.predictions.uploadFile(file);
      await Promise.all([refreshPredictions(), refreshActivities()]);
      if (created.length > 0) {
        setSelectedProductId(created[0].id);
      }
      toast.success(`Processed ${created.length} products`);
    } catch (err: any) {
      toast.error(err.message || 'Failed to process prediction file');
    } finally {
      setLoading(false);
      e.target.value = '';
    }
  };

  const handleClearData = async () => {
    if (!user) return;
    
    setLoading(true);
    try {
      await api.predictions.clearAll();
      await refreshPredictions();
      setSelectedProductId(null);
      setIsClearModalOpen(false);
      toast.success('Prediction data cleared');
    } catch (err: any) {
      toast.error(err.message || 'Failed to clear data');
    } finally {
      setLoading(false);
    }
  };

  const exportCSV = async () => {
    if (!selectedRecord) return;
    try {
      await api.reports.downloadPredictionCsv(selectedRecord.id, selectedRecord.productName);
    } catch (err: any) {
      toast.error(err.message || 'Failed to export CSV');
    }
  };

  const exportPDF = async () => {
    if (!selectedRecord) return;
    try {
      await api.reports.downloadPredictionPdf(selectedRecord.id, selectedRecord.productName);
      toast.success('Forecast PDF exported');
    } catch (err: any) {
      toast.error(err.message || 'Failed to export PDF');
    }
  };

  const getAIInsights = () => {
    if (!selectedRecord) return [];
    
    const insights = [];
    const { trend, predictedValue, historicalData } = selectedRecord;
    const validPoints = historicalData.filter(d => d.value !== null && d.value !== undefined);
    const lastActual = validPoints.length > 0 ? (validPoints[validPoints.length - 1].value as number) : 0;
    const change = ((predictedValue - lastActual) / (lastActual || 1) * 100).toFixed(1);

    if (trend === 'Increasing') {
      insights.push(`The trend estimate is ${change}% above the latest historical value. Compare it with lead times before changing stock.`);
    } else if (trend === 'Decreasing') {
      insights.push(`The trend estimate is ${Math.abs(parseFloat(change))}% below the latest historical value. Review it alongside current stock before acting.`);
    } else if (trend === 'Volatile') {
      insights.push(`High fluctuation detected in historical patterns — maintain safety stock of ${selectedRecord.suggestedStock} units.`);
    } else {
      insights.push('The available history shows no clear direction. This does not guarantee future demand will remain stable.');
    }

    insights.push(selectedRecord.aiPowered
      ? `Provider-reported confidence is ${selectedRecord.confidence}%; it has not been independently calibrated.`
      : `This local statistical estimate reports a score of ${selectedRecord.confidence}%; it is not calibrated confidence.`);

    return insights;
  };

  if (predictionRecords.length === 0) {
    return (
      <div className="flex flex-col items-center justify-center h-[70vh] gap-8 text-center">
        <div className="w-24 h-24 bg-surface-container rounded-full flex items-center justify-center text-outline/30 relative">
          <TrendingUp size={48} />
          <div className="absolute -top-1 -right-1 w-8 h-8 bg-primary rounded-full flex items-center justify-center text-white animate-pulse">
            <Upload size={16} />
          </div>
        </div>
        <div className="space-y-3 max-w-md">
          <h3 className="text-3xl font-headline font-bold text-on-surface">No Prediction Data</h3>
          <p className="text-outline leading-relaxed">
            Upload a CSV or Excel file containing historical sales data to generate demand forecasts.
          </p>
        </div>
        <div className="flex flex-col gap-4 w-full max-w-xs">
          <label className="cursor-pointer">
            <input type="file" className="hidden" accept=".csv,.xlsx,.xls" onChange={handleFileUpload} disabled={loading} />
            <div className="w-full bg-primary text-on-primary py-4 rounded-xl font-bold flex items-center justify-center gap-2 hover:bg-primary/90 transition-all shadow-lg shadow-primary/20">
              {loading ? <Loader2 className="animate-spin" size={20} /> : <><Upload size={20} /> Upload Historical Data</>}
            </div>
          </label>
          <p className="text-[10px] text-outline uppercase font-bold tracking-widest">Supports CSV, XLSX, XLS</p>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-10">
      {/* Header Section */}
      <section className="flex flex-col md:flex-row justify-between items-end gap-6">
        <div>
          <h2 className="text-4xl font-bold tracking-tight text-on-surface mb-2">Demand Forecasting</h2>
          <p className="text-outline max-w-lg">Demand forecasts derived from your historical sales patterns.</p>
        </div>
        <div className="flex gap-3">
          <Button variant="outline" size="sm" onClick={() => setIsClearModalOpen(true)} className="text-error hover:bg-error/10 border-error/20">
            <Trash2 size={16} />
            Clear Data
          </Button>
          <label className="cursor-pointer">
            <input type="file" className="hidden" accept=".csv,.xlsx,.xls" onChange={handleFileUpload} disabled={loading} />
            <Button variant="primary" size="sm" className="pointer-events-none">
              <Upload size={16} />
              Upload New
            </Button>
          </label>
        </div>
      </section>

      {/* Clear Data Confirmation Modal */}
      {isClearModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-sm">
          <Card className="w-full max-w-md p-8 space-y-6">
            <div className="flex items-center gap-4 text-error">
              <div className="p-3 bg-error/10 rounded-full">
                <AlertCircle size={24} />
              </div>
              <h3 className="text-xl font-bold">Clear All Data?</h3>
            </div>
            <p className="text-outline">This will permanently delete all uploaded prediction records. This action cannot be undone.</p>
            <div className="flex gap-3 pt-2">
              <Button variant="outline" className="flex-1" onClick={() => setIsClearModalOpen(false)}>Cancel</Button>
              <Button variant="primary" className="flex-1 bg-error hover:bg-error/90" onClick={handleClearData} disabled={loading}>
                {loading ? <Loader2 className="animate-spin" size={18} /> : 'Clear Data'}
              </Button>
            </div>
          </Card>
        </div>
      )}

      {/* Prediction Content Section */}
      <div className="grid grid-cols-12 gap-8">
        {/* Left Side: Controls & Insights */}
        <div className="col-span-12 lg:col-span-4 space-y-6">
          <Card className="p-8 space-y-6">
            <h3 className="text-lg font-bold flex items-center gap-2">
              <Settings2 className="text-primary" size={20} />
              Select Product
            </h3>
            <div className="space-y-4">
              <div className="space-y-2">
                <label className="text-xs font-bold text-outline uppercase tracking-wider">Active Forecast</label>
                <select 
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:bg-surface-container-lowest focus:ring-2 focus:ring-primary/20 transition-all text-sm outline-none"
                  value={selectedRecord?.id || ''}
                  onChange={(e) => setSelectedProductId(e.target.value)}
                >
                  {predictionRecords.map(rec => (
                    <option key={rec.id} value={rec.id}>{rec.productName}</option>
                  ))}
                </select>
              </div>
              
              <div className="grid grid-cols-2 gap-3 pt-4">
                <Button variant="outline" className="w-full" onClick={exportCSV}>
                  <Download size={16} />
                  CSV
                </Button>
                <Button variant="outline" className="w-full" onClick={exportPDF}>
                  <FileText size={16} />
                  PDF
                </Button>
              </div>
            </div>
          </Card>

          {/* AI Insights Section */}
          <Card variant="insight" className="p-8">
            <div className="absolute -right-4 -top-4 w-24 h-24 bg-secondary/10 rounded-full blur-3xl"></div>
            <h3 className="text-lg font-bold text-secondary mb-6 flex items-center gap-2">
              <Zap size={20} fill="currentColor" />
              Forecast Interpretation
            </h3>
            <ul className="space-y-5">
              {getAIInsights().map((insight, i) => (
                <li key={i} className="flex gap-4">
                  <div className="w-8 h-8 rounded-lg bg-secondary/10 flex items-center justify-center shrink-0">
                    {i === 0 ? <TrendingUp className="text-secondary" size={16} /> : <Cpu className="text-secondary" size={16} />}
                  </div>
                  <p className="text-sm font-medium leading-relaxed text-on-surface-variant">{insight}</p>
                </li>
              ))}
            </ul>
          </Card>
        </div>

        {/* Right Side: Outputs & Charts */}
        <div className="col-span-12 lg:col-span-8 space-y-8">
          {/* Metrics Bar */}
          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <Card className="flex items-center justify-between p-8">
              <div className="space-y-1">
                <p className="text-xs font-bold text-outline uppercase tracking-widest">Confidence estimate</p>
                <h4 className="text-4xl font-bold font-headline text-on-surface">{selectedRecord?.confidence}%</h4>
                <p className="text-xs text-outline">
                  {selectedRecord?.aiPowered ? 'Provider-reported; not independently calibrated.' : 'Local estimate; not independently calibrated.'}
                </p>
              </div>
              <div className="w-24 h-24 rounded-full bg-surface-container/30 flex items-center justify-center relative group">
                <svg className="w-full h-full transform -rotate-90 absolute inset-0 drop-shadow-sm">
                  <circle 
                    cx="48" 
                    cy="48" 
                    r="38" 
                    fill="transparent" 
                    stroke="currentColor" 
                    strokeWidth="8"
                    className="text-outline/10"
                  />
                  <circle 
                    cx="48" 
                    cy="48" 
                    r="38" 
                    fill="transparent" 
                    stroke="currentColor" 
                    strokeWidth="8"
                    strokeLinecap="round"
                    style={{
                      transition: 'stroke-dashoffset 0.6s ease',
                      strokeDasharray: 2 * Math.PI * 38,
                      strokeDashoffset: (2 * Math.PI * 38) * (1 - (selectedRecord?.confidence || 0) / 100)
                    }}
                    className={cn(
                      (selectedRecord?.confidence || 0) > 85 ? "text-emerald-500" : 
                      (selectedRecord?.confidence || 0) > 70 ? "text-amber-500" : "text-rose-500"
                    )}
                  />
                </svg>
                <div className="flex flex-col items-center justify-center z-10">
                  <span className={cn(
                    "text-lg font-black font-headline tracking-tighter",
                    (selectedRecord?.confidence || 0) > 85 ? "text-emerald-600 dark:text-emerald-400" : 
                    (selectedRecord?.confidence || 0) > 70 ? "text-amber-600 dark:text-amber-400" : "text-rose-600 dark:text-rose-400"
                  )}>
                    {selectedRecord?.confidence}%
                  </span>
                  <span className="text-[9px] font-black uppercase tracking-widest text-outline leading-none">
                    {(selectedRecord?.confidence || 0) > 85 ? 'HIGH' : (selectedRecord?.confidence || 0) > 70 ? 'MED' : 'LOW'}
                  </span>
                </div>
              </div>
            </Card>
            <Card className="p-8">
              <p className="text-xs font-bold text-outline uppercase tracking-widest mb-1">Suggested stock level</p>
              <div className="flex items-baseline gap-2">
                <h4 className="text-4xl font-bold font-headline text-on-surface">{selectedRecord?.suggestedStock.toLocaleString()}</h4>
                <span className="text-lg font-medium text-outline">Units</span>
              </div>
              <div className="mt-3 flex items-center gap-2 text-xs font-bold text-secondary">
                {selectedRecord?.trend === 'Increasing' ? <ArrowUpRight size={14} /> : <TrendingUp className="rotate-180" size={14} />}
                {selectedRecord?.trend} Trend Detected
              </div>
            </Card>
          </div>

          {/* Main Chart */}
          <Card className="p-8">
            <div className="flex justify-between items-center mb-10">
              <div>
                <div className="flex items-center gap-3">
                  <h3 className="text-xl font-bold">{selectedRecord?.productName} Forecast</h3>
                  <Badge variant={selectedRecord?.aiPowered ? 'success' : 'outline'}>
                    {selectedRecord?.aiPowered ? 'Gemini-generated' : 'Local statistical estimate'}
                  </Badge>
                  {selectedRecord?.dataSource !== 'historical' && (
                    <Badge variant="outline" className="bg-secondary/5 text-secondary border-secondary/20 text-[10px] py-0 px-2 font-medium">
                      {selectedRecord?.dataSource === 'inventory' ? 'Generated from inventory data' : 'Estimated from available dataset'}
                    </Badge>
                  )}
                </div>
                <p className="text-sm text-outline">Historical Data + Forecast through December</p>
              </div>
              <div className="flex gap-2">
                <Badge 
                  variant={selectedRecord?.dataQuality === 'high' ? 'success' : selectedRecord?.dataQuality === 'medium' ? 'primary' : 'error'}
                  className="px-3"
                >
                  {selectedRecord?.dataQuality.toUpperCase()} QUALITY
                </Badge>
                <Badge variant={selectedRecord?.trend === 'Increasing' ? 'success' : selectedRecord?.trend === 'Decreasing' ? 'error' : 'primary'}>
                  {selectedRecord?.trend.toUpperCase()}
                </Badge>
              </div>
            </div>
            
            {chartData.length === 0 ? (
              <div className="h-80 w-full flex flex-col items-center justify-center gap-3 rounded-xl border border-dashed border-outline-variant/30 bg-surface-container-low/20">
                <TrendingUp className="text-outline/30" size={36} />
                <p className="text-sm font-bold text-outline">Data unavailable for this product</p>
                <p className="text-[11px] text-outline/60 uppercase tracking-widest font-medium">Upload historical data to see forecast</p>
              </div>
            ) : (
              <>
                <div className="flex items-center gap-6 mb-6">
                  <div className="flex items-center gap-2">
                    <span className="w-8 h-[3px] rounded-full bg-primary inline-block" />
                    <span className="text-xs font-bold text-outline uppercase tracking-wider">Actual</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <svg width="32" height="3" viewBox="0 0 32 3">
                      <line x1="0" y1="1.5" x2="32" y2="1.5"
                        stroke="var(--color-secondary)" strokeWidth="2.5"
                        strokeDasharray="6 4" strokeLinecap="round" />
                    </svg>
                    <span className="text-xs font-bold text-outline uppercase tracking-wider">Forecast</span>
                  </div>
                </div>

                <div className="h-80 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <AreaChart data={chartData} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
                      <defs>
                        <linearGradient id="colorActualFc" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="5%" stopColor="var(--color-primary)" stopOpacity={0.28}/>
                          <stop offset="95%" stopColor="var(--color-primary)" stopOpacity={0}/>
                        </linearGradient>
                        <linearGradient id="colorPredFc" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="5%" stopColor="var(--color-secondary)" stopOpacity={0.22}/>
                          <stop offset="95%" stopColor="var(--color-secondary)" stopOpacity={0}/>
                        </linearGradient>
                      </defs>

                      <CartesianGrid
                        strokeDasharray="3 3"
                        vertical={false}
                        stroke="var(--color-outline-variant)"
                        strokeOpacity={0.5}
                      />
                      <XAxis
                        dataKey="date"
                        axisLine={false}
                        tickLine={false}
                        tick={{ fontSize: 10, fontWeight: 700, fill: 'var(--color-outline)' }}
                        dy={10}
                      />
                      <YAxis
                        axisLine={false}
                        tickLine={false}
                        tick={{ fontSize: 10, fontWeight: 700, fill: 'var(--color-outline)' }}
                        width={48}
                      />
                      <Tooltip
                        content={<CustomTooltip />}
                        cursor={{ stroke: 'var(--color-outline-variant)', strokeWidth: 1.5 }}
                      />

                      <Area
                        type="monotone"
                        dataKey="actual"
                        name="actual"
                        stroke="var(--color-primary)"
                        strokeWidth={3}
                        fillOpacity={1}
                        fill="url(#colorActualFc)"
                        connectNulls={false}
                        dot={false}
                        activeDot={{ r: 5, strokeWidth: 2, stroke: 'var(--color-surface)' }}
                      />

                      <Area
                        type="monotone"
                        dataKey="predicted"
                        name="predicted"
                        stroke="var(--color-secondary)"
                        strokeWidth={2.5}
                        strokeDasharray="8 5"
                        fillOpacity={1}
                        fill="url(#colorPredFc)"
                        connectNulls={false}
                        dot={false}
                        activeDot={{ r: 5, strokeWidth: 2, stroke: 'var(--color-surface)' }}
                      />
                    </AreaChart>
                  </ResponsiveContainer>
                </div>
              </>
            )}
          </Card>
        </div>
      </div>
    </div>
  );
};

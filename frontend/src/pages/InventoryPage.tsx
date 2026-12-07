import React, { useState, useMemo } from 'react';
import { 
  Search, 
  Edit3, 
  Trash2,
  Plus,
  Zap,
  TrendingUp,
  TrendingDown,
  Minus,
  Loader2,
  Download,
  FileText,
  Upload,
  CheckSquare,
  Square,
  Package,
  ArrowRight,
  Clock
} from 'lucide-react';
import { Card } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { Badge } from '../components/ui/Badge';
import { Modal } from '../components/ui/Modal';
import { formatCurrency, cn } from '../lib/utils';
import { useStore } from '../store/useStore';
import { generateDemandPrediction } from '../lib/gemini';
import { Product, StockHistoryEntry } from '../types';
import { getHealthStatus, getStatusVariant } from '../lib/stockAnalysis';
import { api } from '../lib/api';
import { toast } from 'react-hot-toast';
import { useInventoryAnalytics } from '../hooks/useInventoryAnalytics';
import { AuthenticatedImage } from '../components/AuthenticatedImage';

export const InventoryPage = () => {
  const [searchTerm, setSearchTerm] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [sortBy, setSortBy] = useState<'name' | 'stock_desc' | 'stock_asc' | 'price_desc'>('name');

  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [isEditModalOpen, setIsEditModalOpen] = useState(false);
  const [isHistoryModalOpen, setIsHistoryModalOpen] = useState(false);
  const [historyProduct, setHistoryProduct] = useState<Product | null>(null);
  const [stockHistory, setStockHistory] = useState<StockHistoryEntry[]>([]);
  const [loadingHistory, setLoadingHistory] = useState(false);

  const [editingProduct, setEditingProduct] = useState<Product | null>(null);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [currentPage, setCurrentPage] = useState(1);
  const [customCategory, setCustomCategory] = useState('');
  const [isCustomCategory, setIsCustomCategory] = useState(false);
  const itemsPerPage = 5;

  const { products, user, refreshAllData, refreshProducts, refreshActivities } = useStore();
  const [loading, setLoading] = useState(false);
  const [uploading, setUploading] = useState(false);

  const { enrichedProducts } = useInventoryAnalytics(products);

  const [newProduct, setNewProduct] = useState({
    name: '',
    sku: '',
    category: 'Electronics',
    currentStock: 0,
    minStock: 0,
    price: 0,
    image: ''
  });

  const handleImageUpload = async (e: React.ChangeEvent<HTMLInputElement>, isEdit = false) => {
    const file = e.target.files?.[0];
    if (!file || !user) return;

    setUploading(true);
    try {
      const { url } = await api.files.uploadImage(file);
      if (isEdit && editingProduct) {
        setEditingProduct(prev => prev ? { ...prev, image: url } : null);
      } else {
        setNewProduct(prev => ({ ...prev, image: url }));
      }
      toast.success('Image uploaded!');
    } catch (err: any) {
      toast.error(err.message || 'Upload failed');
    } finally {
      setUploading(false);
    }
  };

  const handleAddProduct = async () => {
    if (!user) return;
    setLoading(true);
    try {
      const category = isCustomCategory ? customCategory : newProduct.category;
      const aiData = await generateDemandPrediction(newProduct.name, newProduct.currentStock, category, newProduct.minStock);

      await api.products.create({
        ...newProduct,
        category,
        prediction: aiData.predictedDemand,
        confidence: aiData.confidence,
        trend: aiData.trend === 'Increasing' ? 'High' : aiData.trend === 'Decreasing' ? 'Declining' : 'Stable',
      });

      await Promise.all([refreshProducts(), refreshActivities()]);
      toast.success('Product added successfully');
      setIsAddModalOpen(false);
      setNewProduct({
        name: '',
        sku: '',
        category: 'Electronics',
        currentStock: 0,
        minStock: 0,
        price: 0,
        image: ''
      });
      setCustomCategory('');
      setIsCustomCategory(false);
    } catch (err: any) {
      toast.error(err.message || 'Failed to add product');
    } finally {
      setLoading(false);
    }
  };

  const handleEditProduct = async () => {
    if (!user || !editingProduct) return;
    setLoading(true);
    try {
      const category = isCustomCategory ? customCategory : editingProduct.category;
      await api.products.update(editingProduct.id, {
        name: editingProduct.name,
        sku: editingProduct.sku,
        category,
        currentStock: editingProduct.currentStock,
        minStock: editingProduct.minStock,
        price: editingProduct.price,
        prediction: editingProduct.prediction,
        confidence: editingProduct.confidence,
        trend: editingProduct.trend,
        image: editingProduct.image,
      });

      await Promise.all([refreshProducts(), refreshActivities()]);
      toast.success('Product updated successfully');
      setIsEditModalOpen(false);
      setEditingProduct(null);
      setCustomCategory('');
      setIsCustomCategory(false);
    } catch (err: any) {
      toast.error(err.message || 'Failed to update product');
    } finally {
      setLoading(false);
    }
  };

  const handleDeleteProduct = async (id: string) => {
    try {
      await api.products.delete(id);
      await Promise.all([refreshProducts(), refreshActivities()]);
      toast.success('Product deleted');
      setSelectedIds(prev => prev.filter(selectedId => selectedId !== id));
    } catch (err: any) {
      toast.error(err.message || 'Failed to delete product');
    }
  };

  const handleBulkDelete = async () => {
    if (selectedIds.length === 0) return;

    setLoading(true);
    try {
      await api.products.bulkDelete(selectedIds);
      await Promise.all([refreshProducts(), refreshActivities()]);
      toast.success(`${selectedIds.length} items deleted`);
      setSelectedIds([]);
    } catch (err: any) {
      toast.error(err.message || 'Failed to delete items');
    } finally {
      setLoading(false);
    }
  };

  const handleBulkUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !user) return;

    setLoading(true);
    try {
      const summary = await api.products.importFile(file);
      await refreshAllData();
      toast.success(`${summary.importedCount} products imported successfully!`);
      if (summary.duplicateSkuCount > 0) {
        toast(`${summary.duplicateSkuCount} duplicate SKU(s) skipped: ${summary.duplicateSkus.slice(0, 3).join(', ')}`);
      }
      if (summary.skippedCount > summary.duplicateSkuCount) {
        toast(`${summary.skippedCount - summary.duplicateSkuCount} invalid/empty row(s) skipped.`);
      }
    } catch (err: any) {
      toast.error(`Import failed: ${err.message || 'Check file format or data limits.'}`);
    } finally {
      setLoading(false);
      e.target.value = '';
    }
  };

  const openHistoryModal = async (product: Product) => {
    setHistoryProduct(product);
    setIsHistoryModalOpen(true);
    setLoadingHistory(true);
    try {
      const items = await api.products.getHistory(product.id);
      setStockHistory(items);
    } catch (err: any) {
      toast.error(err.message || 'Failed to load stock history');
    } finally {
      setLoadingHistory(false);
    }
  };

  const exportToPDF = async () => {
    if (enrichedProducts.length === 0) {
      toast.error('No data to export');
      return;
    }
    try {
      await api.reports.downloadInventoryPdf();
      toast.success('Inventory PDF downloaded');
    } catch (err: any) {
      toast.error(err.message || 'Failed to export PDF');
    }
  };

  const exportToCSV = async () => {
    if (enrichedProducts.length === 0) {
      toast.error('No data to export');
      return;
    }
    try {
      await api.products.exportCsv();
    } catch (err: any) {
      toast.error(err.message || 'Failed to export CSV');
    }
  };

  const exportToExcel = async () => {
    if (enrichedProducts.length === 0) {
      toast.error('No data to export');
      return;
    }
    try {
      await api.products.exportExcel();
    } catch (err: any) {
      toast.error(err.message || 'Failed to export Excel');
    }
  };

  const toggleSelectAll = () => {
    if (selectedIds.length === filteredProducts.length) {
      setSelectedIds([]);
    } else {
      setSelectedIds(filteredProducts.map(p => p.id));
    }
  };

  const toggleSelect = (id: string) => {
    setSelectedIds(prev => 
      prev.includes(id) ? prev.filter(i => i !== id) : [...prev, id]
    );
  };

  const openEditModal = (product: Product) => {
    setEditingProduct(product);
    setIsEditModalOpen(true);
  };

  const categories = useMemo(
    () => Array.from(new Set(enrichedProducts.map(p => p.category))).sort(),
    [enrichedProducts]
  );

  const filteredProducts = useMemo(() => {
    const filtered = enrichedProducts.filter(p => {
      const matchesSearch =
        (p.name || '').toLowerCase().includes(searchTerm.toLowerCase()) ||
        (p.sku || '').toLowerCase().includes(searchTerm.toLowerCase());
      const matchesCategory = categoryFilter === 'ALL' || p.category === categoryFilter;
      const health = getHealthStatus(p.currentStock, p.minStock);
      const matchesStatus = statusFilter === 'ALL' || health === statusFilter;
      return matchesSearch && matchesCategory && matchesStatus;
    });

    return [...filtered].sort((a, b) => {
      if (sortBy === 'stock_desc') return b.currentStock - a.currentStock;
      if (sortBy === 'stock_asc') return a.currentStock - b.currentStock;
      if (sortBy === 'price_desc') return b.price - a.price;
      return a.name.localeCompare(b.name);
    });
  }, [enrichedProducts, searchTerm, categoryFilter, statusFilter, sortBy]);

  const totalPages = Math.max(1, Math.ceil(filteredProducts.length / itemsPerPage));
  const paginatedProducts = filteredProducts.slice(
    (currentPage - 1) * itemsPerPage,
    currentPage * itemsPerPage
  );

  const lowStockCount = enrichedProducts.filter(p => {
    const health = getHealthStatus(p.currentStock, p.minStock);
    return health === 'Low Stock' || health === 'No Stock';
  }).length;
  const inStockCount = enrichedProducts.filter(p => getHealthStatus(p.currentStock, p.minStock) === 'In Stock').length;
  const excessStockCount = enrichedProducts.filter(p => getHealthStatus(p.currentStock, p.minStock) === 'Excess Stock').length;
  const totalInventoryValue = enrichedProducts.reduce((acc, p) => acc + (p.currentStock * p.price), 0);

  return (
    <div className="space-y-8">
      {/* Header Section */}
      <header className="flex flex-col lg:flex-row justify-between items-start lg:items-center gap-6">
        <div className="space-y-1">
          <h2 className="text-3xl font-bold font-headline tracking-tight text-on-surface">Inventory Management</h2>
          <p className="text-sm text-outline">Manage your product catalog and monitor stock health.</p>
        </div>
        <div className="flex items-center gap-4 w-full lg:w-auto">
          <div className="relative flex-1 lg:w-80">
            <Search className="absolute left-4 top-1/2 -translate-y-1/2 text-outline" size={18} />
            <input 
              type="text" 
              placeholder="Search products, SKUs..."
              className="pl-12 pr-6 py-2.5 bg-surface-container-low border-none rounded-xl w-full focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none"
              value={searchTerm}
              onChange={(e) => { setSearchTerm(e.target.value); setCurrentPage(1); }}
            />
          </div>
          <Button variant="gradient" onClick={() => setIsAddModalOpen(true)}>
            <Plus size={18} />
            Add Product
          </Button>
        </div>
      </header>

      {/* Summary Section */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
        <Card className="bg-surface-container-low border-rose-500/10">
          <div className="flex items-center gap-4">
            <div className="p-3 bg-rose-500/10 rounded-xl text-rose-500">
              <TrendingDown size={24} />
            </div>
            <div>
              <p className="text-sm font-medium text-outline">Low / No Stock</p>
              <h4 className="text-2xl font-bold text-on-surface">{lowStockCount}</h4>
            </div>
          </div>
        </Card>
        <Card className="bg-surface-container-low border-emerald-500/10">
          <div className="flex items-center gap-4">
            <div className="p-3 bg-emerald-500/10 rounded-xl text-emerald-500">
              <CheckSquare size={24} />
            </div>
            <div>
              <p className="text-sm font-medium text-outline">In Stock</p>
              <h4 className="text-2xl font-bold text-on-surface">{inStockCount}</h4>
            </div>
          </div>
        </Card>
        <Card className="bg-surface-container-low border-amber-500/10">
          <div className="flex items-center gap-4">
            <div className="p-3 bg-amber-500/10 rounded-xl text-amber-500">
              <TrendingUp size={24} />
            </div>
            <div>
              <p className="text-sm font-medium text-outline">Excess Stock</p>
              <h4 className="text-2xl font-bold text-on-surface">{excessStockCount}</h4>
            </div>
          </div>
        </Card>
      </div>

      {/* Insights Bento Row */}
      <div className="grid grid-cols-1 md:grid-cols-12 gap-6">
        <Card className="md:col-span-8 border-none shadow-[0_12px_40px_rgba(0,82,255,0.04)] relative overflow-hidden group">
          <div className="absolute top-0 right-0 p-8 opacity-10 group-hover:scale-110 transition-transform duration-700">
            <TrendingUp size={120} />
          </div>
          <div className="relative z-10">
            <Badge variant="secondary" className="mb-4">
              <Zap size={12} className="mr-1" fill="currentColor" /> STOCK INSIGHT
            </Badge>
            <h3 className="text-2xl font-headline font-bold text-on-surface mb-2">Replenishment Overview</h3>
            <p className="text-on-surface-variant max-w-lg leading-relaxed mb-4">
              {enrichedProducts.length > 0 ? (
                <>
                  <span className="font-semibold text-primary">{enrichedProducts[0].name}</span> has {enrichedProducts[0].currentStock} units in stock. Review its minimum stock level and history when planning replenishment.
                </>
              ) : (
                "Add products to review current stock and minimum levels."
              )}
            </p>
          </div>
        </Card>

        <Card className="md:col-span-4 flex flex-col justify-center py-8">
          <div className="text-center">
            <p className="text-sm font-medium text-on-surface-variant mb-2">Total Inventory Value</p>
            <h4 className="text-5xl font-headline font-bold text-primary">
              {formatCurrency(totalInventoryValue)}
            </h4>
            <p className="text-[10px] text-outline mt-4 uppercase tracking-widest font-bold">Live Valuation</p>
          </div>
        </Card>
      </div>

      {/* Inventory Table Section */}
      <Card className="p-0 overflow-hidden">
        <div className="px-8 py-5 flex flex-wrap items-center justify-between gap-4 bg-surface-container-low/30 border-b border-outline-variant/10">
          <div className="flex flex-wrap gap-3">
            <Button variant="outline" size="sm" onClick={exportToPDF} className="border-primary text-primary">
              <FileText size={16} /> Export PDF
            </Button>
            <Button variant="outline" size="sm" onClick={exportToCSV} className="border-primary text-primary">
              <Download size={16} /> Export CSV
            </Button>
            <Button variant="outline" size="sm" onClick={exportToExcel} className="border-primary text-primary">
              <Download size={16} /> Export Excel
            </Button>
            <div className="relative">
              <input 
                type="file" 
                id="bulk-upload" 
                className="hidden" 
                accept=".csv, .xlsx, .xls"
                onChange={handleBulkUpload}
              />
              <label 
                htmlFor="bulk-upload"
                className="inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold border-2 border-dashed border-primary/30 text-primary hover:bg-primary/5 cursor-pointer transition-all"
              >
                <Upload size={16} /> Import CSV/Excel
              </label>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <select
              value={categoryFilter}
              onChange={(e) => { setCategoryFilter(e.target.value); setCurrentPage(1); }}
              className="bg-surface-container-low rounded-xl px-3 py-2 text-xs font-semibold text-on-surface outline-none"
            >
              <option value="ALL">All Categories</option>
              {categories.map(c => <option key={c} value={c}>{c}</option>)}
            </select>

            <select
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setCurrentPage(1); }}
              className="bg-surface-container-low rounded-xl px-3 py-2 text-xs font-semibold text-on-surface outline-none"
            >
              <option value="ALL">All Statuses</option>
              <option value="In Stock">In Stock</option>
              <option value="Low Stock">Low Stock</option>
              <option value="Excess Stock">Excess Stock</option>
              <option value="No Stock">No Stock</option>
            </select>

            <select
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value as any)}
              className="bg-surface-container-low rounded-xl px-3 py-2 text-xs font-semibold text-on-surface outline-none"
            >
              <option value="name">Sort: Name (A-Z)</option>
              <option value="stock_desc">Sort: Stock (High-Low)</option>
              <option value="stock_asc">Sort: Stock (Low-High)</option>
              <option value="price_desc">Sort: Price (High-Low)</option>
            </select>
          </div>
          
          {selectedIds.length > 0 && (
            <Button variant="primary" size="sm" onClick={handleBulkDelete} className="bg-error hover:bg-error/90 text-white shadow-lg">
              <Trash2 size={16} /> Delete Selected ({selectedIds.length})
            </Button>
          )}
        </div>

        {loading ? (
          <div className="flex flex-col items-center justify-center py-20 gap-4">
            <Loader2 className="animate-spin text-primary" size={40} />
            <p className="text-sm text-outline font-medium">Loading your inventory...</p>
          </div>
        ) : filteredProducts.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-20 gap-4">
            <div className="p-4 bg-surface-container rounded-full">
              <Search className="text-outline" size={32} />
            </div>
            <div className="text-center">
              <p className="text-lg font-bold text-on-surface">No products found</p>
              <p className="text-sm text-outline">Try adjusting your search or add a new product.</p>
            </div>
            <div className="flex flex-wrap gap-3 mt-2">
              <Button onClick={() => setIsAddModalOpen(true)} variant="primary">
                <Plus size={18} />
                Add First Product
              </Button>
              <Button variant="outline" className="border-dashed border-2 border-primary/30 text-primary p-0">
                <label htmlFor="bulk-upload" className="flex items-center gap-2 px-4 py-2 cursor-pointer w-full h-full">
                  <Upload size={18} />
                  Import CSV/Excel
                </label>
              </Button>
            </div>
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="text-outline text-[11px] font-bold uppercase tracking-[0.1em] bg-surface-container-low/50">
                <th className="px-8 py-4 w-10">
                  <button onClick={toggleSelectAll} className="text-primary">
                    {selectedIds.length === filteredProducts.length ? <CheckSquare size={18} /> : <Square size={18} />}
                  </button>
                </th>
                <th className="px-4 py-4">Product Name</th>
                <th className="px-6 py-4">Current Stock</th>
                <th className="px-6 py-4">Health Status</th>
                <th className="px-6 py-4">Historical Trend</th>
                <th className="px-8 py-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-surface-container">
              {paginatedProducts.map((product) => (
                <tr key={product.id} className={cn(
                  "group hover:bg-surface-container-low/40 transition-colors",
                  selectedIds.includes(product.id) && "bg-primary/5"
                )}>
                  <td className="px-8 py-5">
                    <button onClick={() => toggleSelect(product.id)} className="text-outline hover:text-primary transition-colors">
                      {selectedIds.includes(product.id) ? <CheckSquare size={18} className="text-primary" /> : <Square size={18} />}
                    </button>
                  </td>
                  <td className="px-4 py-5">
                    <div className="flex items-center gap-4">
                      <div className="h-12 w-12 rounded-lg bg-surface-container flex items-center justify-center overflow-hidden border border-outline-variant/20">
                        {product.image ? (
                          <AuthenticatedImage src={product.image} alt={product.name} className="w-full h-full object-cover" />
                        ) : (
                          <Package size={24} className="text-outline/30" />
                        )}
                      </div>
                      <div>
                        <div className="text-sm font-bold text-on-surface">{product.name}</div>
                        <div className="text-[11px] text-outline">SKU: {product.sku} • {product.category}</div>
                      </div>
                    </div>
                  </td>
                  <td className="px-6 py-5">
                    <div className="text-sm font-semibold text-on-surface">{product.currentStock} units</div>
                    {(() => {
                      const percentFromAvg = product.analytics?.percentFromAvg ?? null;
                      
                      if (percentFromAvg === null) {
                        return <Badge variant="secondary" className="mt-1 opacity-50">Data unavailable</Badge>;
                      }
                      
                      return (
                        <Badge 
                          variant={percentFromAvg < 0 ? 'error' : percentFromAvg > 0 ? 'success' : 'secondary'}
                          className="mt-1"
                        >
                          {percentFromAvg > 0 ? '+' : ''}{percentFromAvg}% from avg
                        </Badge>
                      );
                    })()}
                  </td>
                  <td className="px-6 py-5">
                    {(() => {
                      const status = getHealthStatus(product.currentStock, product.minStock);
                      return (
                        <Badge 
                          variant={getStatusVariant(status)}
                          className="px-3 py-1"
                        >
                          {status}
                        </Badge>
                      );
                    })()}
                  </td>
                  <td className="px-6 py-5">
                    {(() => {
                      const { trendLabel: label, probabilityScore: trendScore, trendValue } = product.analytics || {};
                      const displayValue = trendValue !== null && trendValue !== undefined ? (trendValue > 0 ? `+${trendValue}` : trendValue) : 'No history';
                      const isTrendValid = trendValue !== null && trendValue !== undefined;
                      const isTrendScoreValid = trendScore !== null && trendScore !== undefined;

                      return (
                        <>
                          <div className="flex items-center gap-2">
                            <span className="text-sm font-bold text-on-surface">{displayValue}</span>
                            {isTrendValid && trendValue > 0 && <TrendingUp className="text-emerald-500" size={16} />}
                            {isTrendValid && trendValue === 0 && <ArrowRight className="text-primary" size={16} />}
                            {isTrendValid && trendValue < 0 && <TrendingDown className="text-rose-500" size={16} />}
                          </div>
                          <div className={cn(
                            "text-[11px] font-black uppercase tracking-tighter",
                            isTrendValid && trendValue > 0 ? "text-emerald-600 dark:text-emerald-400" :
                            isTrendValid && trendValue === 0 ? "text-primary" :
                            isTrendValid && trendValue < 0 ? "text-rose-600 dark:text-rose-400" :
                            "text-outline"
                          )}>
                            {isTrendValid ? label : 'No trend history'} {isTrendScoreValid ? `(${trendScore}% trend score)` : ''}
                          </div>
                        </>
                      );
                    })()}
                  </td>
                  <td className="px-8 py-5 text-right">
                    <div className="flex justify-end gap-2">
                      <Button 
                        variant="ghost" 
                        size="icon" 
                        className="text-outline hover:text-primary hover:bg-primary/10"
                        onClick={() => openHistoryModal(product)}
                        title="Stock History"
                      >
                        <Clock size={18} />
                      </Button>
                      <Button 
                        variant="ghost" 
                        size="icon" 
                        className="text-primary hover:bg-primary/10"
                        onClick={() => openEditModal(product)}
                        title="Edit Product"
                      >
                        <Edit3 size={18} />
                      </Button>
                      <Button 
                        variant="ghost" 
                        size="icon"
                        className="text-error hover:bg-error/10"
                        onClick={() => handleDeleteProduct(product.id)}
                        title="Delete Product"
                      >
                        <Trash2 size={18} />
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        <div className="px-8 py-6 bg-surface-container-low/20 flex items-center justify-between">
          <p className="text-xs text-outline">Showing <span className="text-on-surface font-semibold">{paginatedProducts.length}</span> of <span className="text-on-surface font-semibold">{filteredProducts.length}</span> products</p>
          <div className="flex items-center gap-1">
            <Button 
              variant="ghost" 
              size="icon" 
              className="w-8 h-8"
              disabled={currentPage === 1}
              onClick={() => setCurrentPage(prev => Math.max(1, prev - 1))}
            >
              <Minus size={14} className="rotate-90" />
            </Button>
            
            {Array.from({ length: totalPages }, (_, i) => i + 1).map(page => (
              <Button 
                key={page}
                size="icon" 
                className={cn(
                  "w-8 h-8 text-xs font-bold",
                  currentPage === page ? "bg-primary text-white" : "bg-transparent text-on-surface-variant hover:bg-surface-container"
                )}
                onClick={() => setCurrentPage(page)}
              >
                {page}
              </Button>
            ))}

            <Button 
              variant="ghost" 
              size="icon" 
              className="w-8 h-8"
              disabled={currentPage === totalPages}
              onClick={() => setCurrentPage(prev => Math.min(totalPages, prev + 1))}
            >
              <Plus size={14} className="rotate-90" />
            </Button>
          </div>
        </div>
      </>
    )}
  </Card>

      {/* Add Product Modal */}
      <Modal 
        isOpen={isAddModalOpen} 
        onClose={() => setIsAddModalOpen(false)}
        title="Add New Product"
      >
        <div className="space-y-6">
          <div className="grid grid-cols-2 gap-4">
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Product Name</label>
              <input 
                type="text" 
                value={newProduct.name}
                onChange={(e) => setNewProduct({...newProduct, name: e.target.value})}
                placeholder="e.g. iPhone 15 Pro"
                className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
              />
            </div>
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">SKU</label>
              <input 
                type="text" 
                value={newProduct.sku}
                onChange={(e) => setNewProduct({...newProduct, sku: e.target.value})}
                placeholder="e.g. APPL-IP15-BK"
                className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
              />
            </div>
          </div>
          
          <div className="space-y-1">
            <label className="text-xs font-bold text-outline uppercase tracking-widest">Category</label>
            <div className="flex gap-2">
              <select 
                value={isCustomCategory ? 'custom' : newProduct.category}
                onChange={(e) => {
                  if (e.target.value === 'custom') {
                    setIsCustomCategory(true);
                  } else {
                    setIsCustomCategory(false);
                    setNewProduct({...newProduct, category: e.target.value});
                  }
                }}
                className="flex-1 bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none appearance-none text-on-surface"
              >
                <option value="Electronics">Electronics</option>
                <option value="Audio">Audio</option>
                <option value="Home">Home</option>
                <option value="Photography">Photography</option>
                <option value="custom">Custom...</option>
              </select>
              {isCustomCategory && (
                <input 
                  type="text"
                  value={customCategory}
                  onChange={(e) => setCustomCategory(e.target.value)}
                  placeholder="Enter category"
                  className="flex-1 bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                />
              )}
            </div>
          </div>

          <div className="grid grid-cols-3 gap-4">
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Current Stock</label>
              <input 
                type="number" 
                value={newProduct.currentStock}
                onChange={(e) => setNewProduct({...newProduct, currentStock: parseInt(e.target.value, 10) || 0})}
                className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
              />
            </div>
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Min. Stock</label>
              <input 
                type="number" 
                value={newProduct.minStock}
                onChange={(e) => setNewProduct({...newProduct, minStock: parseInt(e.target.value, 10) || 0})}
                className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
              />
            </div>
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Price ($)</label>
              <input 
                type="number" 
                value={newProduct.price}
                onChange={(e) => setNewProduct({...newProduct, price: parseFloat(e.target.value) || 0})}
                className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
              />
            </div>
          </div>

          <div className="space-y-1">
            <label className="text-xs font-bold text-outline uppercase tracking-widest">Product Image</label>
            <div className="flex items-center gap-4">
              <div className="h-20 w-20 rounded-xl bg-surface-container overflow-hidden shrink-0 border border-outline-variant flex items-center justify-center">
                {uploading ? (
                  <div className="w-full h-full flex items-center justify-center">
                    <Loader2 className="animate-spin text-primary" size={24} />
                  </div>
                ) : newProduct.image ? (
                  <AuthenticatedImage src={newProduct.image} alt="Preview" className="w-full h-full object-cover" />
                ) : (
                  <Package size={32} className="text-outline/30" />
                )}
              </div>
              <div className="flex-1">
                <input 
                  type="file" 
                  id="image-upload"
                  className="hidden" 
                  accept="image/*"
                  onChange={(e) => handleImageUpload(e)}
                  disabled={uploading}
                />
                <label 
                  htmlFor="image-upload"
                  className={cn(
                    "inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer",
                    uploading ? "bg-surface-container text-outline cursor-not-allowed" : "bg-primary/10 text-primary hover:bg-primary/20"
                  )}
                >
                  {uploading ? 'Uploading...' : 'Upload Image'}
                </label>
                <p className="text-[10px] text-outline mt-2">Recommended: 400x400px • PNG, JPG, WEBP</p>
              </div>
            </div>
          </div>

          <div className="flex gap-3 pt-4">
            <Button variant="ghost" className="flex-1" onClick={() => setIsAddModalOpen(false)} disabled={loading || uploading}>Cancel</Button>
            <Button variant="primary" className="flex-1" onClick={handleAddProduct} disabled={loading || uploading}>
              {loading ? <Loader2 className="animate-spin" size={18} /> : 'Add Product'}
            </Button>
          </div>
        </div>
      </Modal>

      {/* Edit Product Modal */}
      <Modal 
        isOpen={isEditModalOpen} 
        onClose={() => setIsEditModalOpen(false)}
        title="Edit Product"
      >
        {editingProduct && (
          <div className="space-y-6">
            <div className="grid grid-cols-2 gap-4">
              <div className="space-y-1">
                <label className="text-xs font-bold text-outline uppercase tracking-widest">Product Name</label>
                <input 
                  type="text" 
                  value={editingProduct.name}
                  onChange={(e) => setEditingProduct({...editingProduct, name: e.target.value})}
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                />
              </div>
              <div className="space-y-1">
                <label className="text-xs font-bold text-outline uppercase tracking-widest">SKU</label>
                <input 
                  type="text" 
                  value={editingProduct.sku}
                  onChange={(e) => setEditingProduct({...editingProduct, sku: e.target.value})}
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                />
              </div>
            </div>
            
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Category</label>
              <div className="flex gap-2">
                <select 
                  value={isCustomCategory ? 'custom' : editingProduct.category}
                  onChange={(e) => {
                    if (e.target.value === 'custom') {
                      setIsCustomCategory(true);
                    } else {
                      setIsCustomCategory(false);
                      setEditingProduct({...editingProduct, category: e.target.value});
                    }
                  }}
                  className="flex-1 bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none appearance-none text-on-surface"
                >
                  <option value="Electronics">Electronics</option>
                  <option value="Audio">Audio</option>
                  <option value="Home">Home</option>
                  <option value="Photography">Photography</option>
                  <option value="Beverages">Beverages</option>
                  <option value="custom">Custom...</option>
                </select>
                {isCustomCategory && (
                  <input 
                    type="text"
                    value={customCategory}
                    onChange={(e) => setCustomCategory(e.target.value)}
                    placeholder="Enter category"
                    className="flex-1 bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                  />
                )}
              </div>
            </div>

            <div className="grid grid-cols-3 gap-4">
              <div className="space-y-1">
                <label className="text-xs font-bold text-outline uppercase tracking-widest">Current Stock</label>
                <input 
                  type="number" 
                  value={editingProduct.currentStock}
                  onChange={(e) => setEditingProduct({...editingProduct, currentStock: parseInt(e.target.value, 10) || 0})}
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                />
              </div>
              <div className="space-y-1">
                <label className="text-xs font-bold text-outline uppercase tracking-widest">Min. Stock</label>
                <input 
                  type="number" 
                  value={editingProduct.minStock}
                  onChange={(e) => setEditingProduct({...editingProduct, minStock: parseInt(e.target.value, 10) || 0})}
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                />
              </div>
              <div className="space-y-1">
                <label className="text-xs font-bold text-outline uppercase tracking-widest">Price ($)</label>
                <input 
                  type="number" 
                  value={editingProduct.price}
                  onChange={(e) => setEditingProduct({...editingProduct, price: parseFloat(e.target.value) || 0})}
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 px-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none text-on-surface"
                />
              </div>
            </div>

            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Product Image</label>
              <div className="flex items-center gap-4">
                <div className="h-20 w-20 rounded-xl bg-surface-container overflow-hidden shrink-0 border border-outline-variant flex items-center justify-center">
                  {uploading ? (
                    <div className="w-full h-full flex items-center justify-center">
                      <Loader2 className="animate-spin text-primary" size={24} />
                    </div>
                  ) : editingProduct.image ? (
                    <AuthenticatedImage src={editingProduct.image} alt="Preview" className="w-full h-full object-cover" />
                  ) : (
                    <Package size={32} className="text-outline/30" />
                  )}
                </div>
                <div className="flex-1">
                  <input 
                    type="file" 
                    id="edit-image-upload"
                    className="hidden" 
                    accept="image/*"
                    onChange={(e) => handleImageUpload(e, true)}
                    disabled={uploading}
                  />
                  <label 
                    htmlFor="edit-image-upload"
                    className={cn(
                      "inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer",
                      uploading ? "bg-surface-container text-outline cursor-not-allowed" : "bg-primary/10 text-primary hover:bg-primary/20"
                    )}
                  >
                    {uploading ? 'Uploading...' : 'Change Image'}
                  </label>
                </div>
              </div>
            </div>

            <div className="flex gap-3 pt-4">
              <Button variant="ghost" className="flex-1" onClick={() => setIsEditModalOpen(false)} disabled={loading || uploading}>Cancel</Button>
              <Button variant="primary" className="flex-1" onClick={handleEditProduct} disabled={loading || uploading}>
                {loading ? <Loader2 className="animate-spin" size={18} /> : 'Save Changes'}
              </Button>
            </div>
          </div>
        )}
      </Modal>

      {/* Stock History Modal */}
      <Modal
        isOpen={isHistoryModalOpen}
        onClose={() => setIsHistoryModalOpen(false)}
        title={historyProduct ? `Stock History: ${historyProduct.name}` : 'Stock History'}
      >
        {loadingHistory ? (
          <div className="flex justify-center py-8">
            <Loader2 className="animate-spin text-primary" size={28} />
          </div>
        ) : stockHistory.length === 0 ? (
          <p className="text-sm text-outline py-4 text-center">No stock changes recorded yet.</p>
        ) : (
          <div className="space-y-3">
            {stockHistory.map((item) => (
              <div key={item.id} className="p-3 rounded-xl bg-surface-container-low flex items-center justify-between text-xs">
                <div>
                  <p className="font-bold text-on-surface">{item.reason}</p>
                  <p className="text-outline">{new Date(item.recordedAt).toLocaleString()}</p>
                </div>
                <div className="text-right">
                  <p className="font-bold text-on-surface">{item.previousStock} → {item.newStock}</p>
                  <span className={cn("font-bold", item.delta >= 0 ? "text-emerald-500" : "text-rose-500")}>
                    {item.delta >= 0 ? `+${item.delta}` : item.delta}
                  </span>
                </div>
              </div>
            ))}
          </div>
        )}
      </Modal>
    </div>
  );
};

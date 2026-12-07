import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import { Product, ActivityLog, User, SalesData, PredictionRecord } from '../types';
import { api } from '../lib/api';

interface AppState {
  user: User | null;
  token: string | null;
  products: Product[];
  activities: ActivityLog[];
  salesData: SalesData[];
  predictionRecords: PredictionRecord[];
  isSidebarOpen: boolean;
  theme: 'light' | 'dark';
  authReady: boolean;
  authError: string | null;

  setAuth: (user: User | null, token: string | null) => void;
  setProducts: (products: Product[]) => void;
  setActivities: (activities: ActivityLog[]) => void;
  setSalesData: (sales: SalesData[]) => void;
  setPredictionRecords: (records: PredictionRecord[]) => void;
  refreshProducts: () => Promise<void>;
  refreshActivities: () => Promise<void>;
  refreshSales: () => Promise<void>;
  refreshPredictions: () => Promise<void>;
  refreshAllData: () => Promise<void>;
  addActivity: (activity: Omit<ActivityLog, 'id' | 'userId' | 'timestamp'>) => Promise<void>;
  toggleSidebar: () => void;
  setTheme: (theme: 'light' | 'dark') => void;
  updateUser: (data: Partial<User>) => Promise<void>;
  logout: () => Promise<string | null>;
  initializeAuth: () => Promise<void>;
}

export const useStore = create<AppState>()(
  persist(
    (set, get) => ({
      user: null,
      token: null,
      products: [],
      activities: [],
      salesData: [],
      predictionRecords: [],
      isSidebarOpen: true,
      theme: 'dark',
      authReady: false,
      authError: null,

      setAuth: (user, token) => set({ user, token, authReady: true, authError: null }),
      setProducts: (products) => set({ products }),
      setActivities: (activities) => set({ activities }),
      setSalesData: (salesData) => set({ salesData }),
      setPredictionRecords: (predictionRecords) => set({ predictionRecords }),

      refreshProducts: async () => {
        if (!get().token) return;
        const products = await api.products.getAll();
        set({ products });
      },

      refreshActivities: async () => {
        if (!get().token) return;
        const activities = await api.activities.getAll();
        set({ activities });
      },

      refreshSales: async () => {
        if (!get().token) return;
        const salesData = await api.sales.getAll();
        set({ salesData });
      },

      refreshPredictions: async () => {
        if (!get().token) return;
        const predictionRecords = await api.predictions.getAll();
        set({ predictionRecords });
      },

      refreshAllData: async () => {
        if (!get().token) return;
        try {
          const [products, activities, salesData, predictionRecords] = await Promise.all([
            api.products.getAll(),
            api.activities.getAll(),
            api.sales.getAll(),
            api.predictions.getAll(),
          ]);
          set({ products, activities, salesData, predictionRecords, authError: null });
        } catch (error) {
          if (!isUnauthorizedError(error)) {
            set({ authError: 'Could not load workspace data. Check your connection and retry.' });
          }
          throw error;
        }
      },

      addActivity: async (activity) => {
        if (!get().token) return;
        const created = await api.activities.create(activity);
        set((state) => ({ activities: [created, ...state.activities] }));
      },

      toggleSidebar: () => set((state) => ({ isSidebarOpen: !state.isSidebarOpen })),
      setTheme: (theme) => set({ theme }),

      updateUser: async (data) => {
        const updatedUser = await api.users.updateProfile(data);
        set({ user: updatedUser });
      },

      logout: async () => {
        let logoutError: string | null = null;
        try {
          if (get().token) {
            await api.auth.logout();
          }
        } catch (error) {
          if (!isUnauthorizedError(error)) {
            logoutError = error instanceof Error ? error.message : 'Server logout could not be confirmed';
          }
        }
        set({
          user: null,
          token: null,
          products: [],
          activities: [],
          salesData: [],
          predictionRecords: [],
          authError: null,
        });
        return logoutError;
      },

      initializeAuth: async () => {
        const token = get().token;
        if (!token) {
          set({ user: null, authReady: true, authError: null });
          return;
        }
        let user: User;
        try {
          user = await api.auth.me();
        } catch (error) {
          if (isUnauthorizedError(error)) {
            set({
              user: null,
              token: null,
              products: [],
              activities: [],
              salesData: [],
              predictionRecords: [],
              authReady: true,
              authError: null,
            });
          } else {
            set({ authReady: true, authError: 'Could not verify your session. Check your connection and retry.' });
          }
          return;
        }

        set({ user, authReady: true, authError: null });
        try {
          await get().refreshAllData();
        } catch (error) {
          if (isUnauthorizedError(error)) {
            set({
              user: null,
              token: null,
              products: [],
              activities: [],
              salesData: [],
              predictionRecords: [],
              authReady: true,
              authError: null,
            });
          }
        }
      },
    }),
    {
      name: 'app-storage',
      partialize: (state) => ({
        theme: state.theme,
        isSidebarOpen: state.isSidebarOpen,
        token: state.token,
      }),
    }
  )
);

function isUnauthorizedError(error: unknown): boolean {
  return typeof error === 'object'
    && error !== null
    && 'status' in error
    && error.status === 401;
}

import React from 'react';
import { Outlet } from 'react-router-dom';
import { Sidebar } from '../components/Sidebar';
import { Navbar } from '../components/Navbar';
import { useStore } from '../store/useStore';
import { cn } from '../lib/utils';
import { InventAI } from '../components/InventAI';

export const DashboardLayout = () => {
  const { isSidebarOpen, toggleSidebar, authError, initializeAuth } = useStore();

  return (
    <div className="min-h-screen bg-surface">
      <Sidebar />
      {isSidebarOpen && (
        <button
          type="button"
          aria-label="Close navigation"
          onClick={toggleSidebar}
          className="fixed inset-0 z-30 bg-black/30 lg:hidden"
        />
      )}
      <Navbar />
      <main 
        className={cn(
          "transition-all duration-300 pt-20 min-h-screen",
          isSidebarOpen ? "lg:pl-64" : "lg:pl-20"
        )}
      >
        <div className="max-w-[1400px] mx-auto p-4 sm:p-8 text-on-surface">
          {authError && (
            <div role="alert" className="mb-6 flex items-center justify-between gap-4 rounded-xl border border-error/20 bg-error-container p-4 text-sm text-on-error-container">
              <span>{authError}</span>
              <button type="button" className="font-bold underline" onClick={() => void initializeAuth()}>
                Retry
              </button>
            </div>
          )}
          <Outlet />
        </div>
      </main>
      <InventAI />
    </div>
  );
};

import React from 'react';
import { Outlet } from 'react-router-dom';
import { NavRail } from './NavRail';
import { TopBar } from './TopBar';

export const AppShell: React.FC = () => {
  return (
    <div className="app-container d-flex" style={{ minHeight: '100vh', backgroundColor: 'var(--px-canvas-oat, #F2EEE6)' }}>
      <NavRail />
      <div className="d-flex flex-column flex-grow-1" style={{ minWidth: 0 }}>
        <TopBar />
        <main className="flex-grow-1" role="main" style={{ overflowY: 'auto' }}>
          <Outlet />
        </main>
      </div>
    </div>
  );
};

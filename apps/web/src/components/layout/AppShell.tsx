import React, { useState } from 'react';
import { Outlet } from 'react-router-dom';
import { NavRail } from './NavRail';
import { TopBar } from './TopBar';

export const AppShell: React.FC = () => {
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  return (
    <div className="app-container d-flex" style={{ minHeight: '100vh', backgroundColor: 'var(--px-canvas-oat, #F2EEE6)' }}>
      <NavRail mobileOpen={mobileNavOpen} onClose={() => setMobileNavOpen(false)} />
      <div className="d-flex flex-column flex-grow-1" style={{ minWidth: 0 }}>
        <TopBar onToggleMobileNav={() => setMobileNavOpen((prev) => !prev)} isMobileNavOpen={mobileNavOpen} />
        <main className="flex-grow-1" role="main" style={{ overflowY: 'auto' }}>
          <Outlet />
        </main>
      </div>
    </div>
  );
};

import React, { createContext, useContext, useState, useEffect } from 'react';
import { User, Organization } from '../types';
import { authApi } from '../api/authApi';

interface AuthContextType {
  user: User | null;
  organizations: Organization[];
  currentOrg: Organization | null;
  loading: boolean;
  login: (email: string, pass: string) => Promise<{ mfaRequired: boolean; userId: string }>;
  verifyMfa: (userId: string, code: string) => Promise<void>;
  logout: () => Promise<void>;
  selectOrganization: (org: Organization) => void;
  hasRole: (role: string) => boolean;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [organizations, setOrganizations] = useState<Organization[]>([]);
  const [currentOrg, setCurrentOrg] = useState<Organization | null>(null);
  const [loading, setLoading] = useState<boolean>(true);

  const initAuth = async () => {
    try {
      const data = await authApi.getMe();
      setUser(data.user);
      setOrganizations(data.organizations || []);

      const savedOrgId = localStorage.getItem('px_tenant_id');
      const matchedOrg = (data.organizations || []).find((o) => o.id === savedOrgId);
      const activeOrg = matchedOrg || (data.organizations && data.organizations[0]) || null;

      if (activeOrg) {
        setCurrentOrg(activeOrg);
        localStorage.setItem('px_tenant_id', activeOrg.id);
      }
    } catch {
      setUser(null);
      setOrganizations([]);
      setCurrentOrg(null);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    initAuth();
  }, []);

  const login = async (email: string, pass: string) => {
    const res = await authApi.login(email, pass);
    if (res.mfaRequired) {
      return { mfaRequired: true, userId: res.userId };
    }
    await initAuth();
    return { mfaRequired: false, userId: res.userId };
  };

  const verifyMfa = async (userId: string, code: string) => {
    await authApi.verifyMfa(userId, code);
    await initAuth();
  };

  const logout = async () => {
    try {
      await authApi.logout();
    } finally {
      setUser(null);
      setOrganizations([]);
      setCurrentOrg(null);
      localStorage.removeItem('px_tenant_id');
    }
  };

  const selectOrganization = (org: Organization) => {
    setCurrentOrg(org);
    localStorage.setItem('px_tenant_id', org.id);
  };

  const hasRole = (role: string) => {
    if (!user || !user.roles) return false;
    return user.roles.includes(role) || user.roles.includes('ADMINISTRATOR') || user.roles.includes('ORG_ADMIN');
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        organizations,
        currentOrg,
        loading,
        login,
        verifyMfa,
        logout,
        selectOrganization,
        hasRole,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};

import React, { createContext, useContext, useState, useEffect } from 'react';
import { User, Organization } from '../types';
import { authApi } from '../api/authApi';
import { organizationApi } from '../api/organizationApi';

interface AuthContextType {
  user: User | null;
  organizations: Organization[];
  currentOrg: Organization | null;
  loading: boolean;
  login: (email: string, pass: string) => Promise<{ mfaRequired: boolean; userId: string; roles: string[] }>;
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
      const profile = await authApi.getMe();
      setUser(profile);
      localStorage.setItem('px_tenant_id', profile.organizationId);

      const organization = await organizationApi.getOrganization();
      setOrganizations([organization]);
      setCurrentOrg(organization);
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
      return { mfaRequired: true, userId: res.userId, roles: [] };
    }
    await initAuth();
    return { mfaRequired: false, userId: res.userId, roles: res.roles || [] };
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
    return user.roles.includes(role) || user.roles.includes('ADMINISTRATOR');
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

// eslint-disable-next-line react-refresh/only-export-components
export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};

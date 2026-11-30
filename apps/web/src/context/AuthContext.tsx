import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { User, Organization } from '../types';
import { authApi } from '../api/authApi';
import { organizationApi } from '../api/organizationApi';
import { ApiException, isServiceUnavailableError } from '../api/client';

interface AuthContextType {
  user: User | null;
  organizations: Organization[];
  currentOrg: Organization | null;
  loading: boolean;
  serviceUnavailable?: boolean;
  sessionExpired?: boolean;
  login: (email: string, pass: string) => Promise<{ mfaRequired: boolean; mfaEnrollmentRequired?: boolean; challengeToken?: string; userId?: string; roles: string[] }>;
  verifyMfa: (challengeToken: string, code: string) => Promise<void>;
  logout: () => Promise<void>;
  retryAuth?: () => Promise<void>;
  clearSessionExpired?: () => void;
  selectOrganization: (org: Organization) => void;
  hasRole: (role: string) => boolean;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [organizations, setOrganizations] = useState<Organization[]>([]);
  const [currentOrg, setCurrentOrg] = useState<Organization | null>(null);
  const [loading, setLoading] = useState<boolean>(true);
  const [serviceUnavailable, setServiceUnavailable] = useState<boolean>(false);
  const [sessionExpired, setSessionExpired] = useState<boolean>(false);

  const initAuth = useCallback(async (): Promise<boolean> => {
    setLoading(true);
    try {
      const profile = await authApi.getMe();
      setUser(profile);
      localStorage.setItem('px_tenant_id', profile.organizationId);

      try {
        const organization = await organizationApi.getOrganization();
        setOrganizations([organization]);
        setCurrentOrg(organization);
      } catch {
        setOrganizations([]);
        setCurrentOrg(null);
      }
      setServiceUnavailable(false);
      setSessionExpired(false);
      return true;
    } catch (err: unknown) {
      setUser(null);
      setOrganizations([]);
      setCurrentOrg(null);
      if (isServiceUnavailableError(err)) {
        setServiceUnavailable(true);
      } else {
        setServiceUnavailable(false);
        localStorage.removeItem('px_tenant_id');
      }
      return false;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    initAuth();
  }, [initAuth]);

  useEffect(() => {
    const handleSessionExpired = () => {
      setUser(null);
      setOrganizations([]);
      setCurrentOrg(null);
      setSessionExpired(true);
      localStorage.removeItem('px_tenant_id');
    };
    window.addEventListener('px:session-expired', handleSessionExpired);
    return () => window.removeEventListener('px:session-expired', handleSessionExpired);
  }, []);

  const login = async (email: string, pass: string) => {
    setServiceUnavailable(false);
    setSessionExpired(false);
    const res = await authApi.login(email, pass);
    if (res.mfaRequired) {
      return { mfaRequired: true, mfaEnrollmentRequired: res.mfaEnrollmentRequired, challengeToken: res.challengeToken, userId: res.userId, roles: [] };
    }
    const hydrated = await initAuth();
    if (!hydrated) {
      throw new ApiException(401, 'Session could not be established after sign-in.', 'SESSION_ERROR');
    }
    return { mfaRequired: false, userId: res.userId, roles: res.roles || [] };
  };

  const verifyMfa = async (challengeToken: string, code: string) => {
    setServiceUnavailable(false);
    setSessionExpired(false);
    await authApi.verifyMfa(challengeToken, code);
    const hydrated = await initAuth();
    if (!hydrated) {
      throw new ApiException(401, 'Session could not be established after MFA verification.', 'SESSION_ERROR');
    }
  };

  const logout = async () => {
    try {
      await authApi.logout();
    } finally {
      setUser(null);
      setOrganizations([]);
      setCurrentOrg(null);
      setSessionExpired(false);
      localStorage.removeItem('px_tenant_id');
    }
  };

  const clearSessionExpired = () => setSessionExpired(false);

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
        serviceUnavailable,
        sessionExpired,
        login,
        verifyMfa,
        logout,
        retryAuth: async () => {
          await initAuth();
        },
        clearSessionExpired,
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

// eslint-disable-next-line react-refresh/only-export-components
export const useOptionalAuth = () => useContext(AuthContext);

import { useEffect, useState } from 'react';
import { api } from '../services/api.js';
import { getUser as getStoredUser, saveUser as setStoredUser, logout as clearStoredUser } from '../services/auth.js';
import { AuthContext } from './AuthContextDefinition.js';

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    try {
      const stored = getStoredUser();
      if (stored && stored.token && stored.role) return stored;
      clearStoredUser();
      return null;
    } catch {
      clearStoredUser();
      return null;
    }
  });

  useEffect(() => {
    const handleUnauthorized = () => {
      clearStoredUser();
      setUser(null);
    };
    window.addEventListener('sp:unauthorized', handleUnauthorized);
    return () => window.removeEventListener('sp:unauthorized', handleUnauthorized);
  }, []);

  async function login(email, password) {
    const res = await api.login({
      email: email.trim(),
      password,
    });
    setStoredUser(res);
    setUser(res);
    return res;
  }

  function logout() {
    clearStoredUser();
    setUser(null);
  }

  function updateUser(updatedData) {
    const merged = { ...user, ...updatedData };
    setStoredUser(merged);
    setUser(merged);
    return merged;
  }

  const value = {
    user,
    isAuthenticated: !!user,
    role: user?.role,
    loading: false,
    login,
    logout,
    updateUser,
  };

  return (
    <AuthContext.Provider value={value}>
      {children}
    </AuthContext.Provider>
  );
}

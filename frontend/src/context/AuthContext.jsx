import { createContext, startTransition, useCallback, useContext, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import api, { sendWithCsrf } from '../api.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const navigate = useNavigate();
  const [user, setUser] = useState(null);
  const [status, setStatus] = useState('loading');

  const checkSession = useCallback(async (signal) => {
    try {
      const { data } = await api.get('/api/auth/me', { signal });
      if (!signal?.aborted) {
        setUser(data);
        setStatus('ready');
      }
    } catch (error) {
      if (!signal?.aborted) {
        setUser(null);
        setStatus(error.response?.status === 401 ? 'ready' : 'unavailable');
      }
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    checkSession(controller.signal);
    return () => controller.abort();
  }, [checkSession]);

  const refreshSession = useCallback(async () => {
    setStatus('loading');
    await checkSession();
  }, [checkSession]);

  async function signIn(email, password) {
    await sendWithCsrf('post', '/login', new URLSearchParams({ email, password }));
    const { data } = await api.get('/api/auth/me');
    setUser(data);
    setStatus('ready');
  }

  async function signOut() {
    try {
      await sendWithCsrf('post', '/logout');
    } catch (error) {
      if (error.response?.status !== 401) throw error;
    }
    startTransition(() => {
      navigate('/', { replace: true });
      setUser(null);
      setStatus('ready');
    });
  }

  async function updateProfile(profile) {
    try {
      const { data } = await sendWithCsrf('put', '/api/users/profile', profile);
      setUser(data);
    } catch (error) {
      if (error.response?.status === 401) {
        setUser(null);
      }
      throw error;
    }
  }

  return (
    <AuthContext.Provider value={{ user, status, refreshSession, signIn, signOut, updateProfile }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}

import axios from 'axios';

const api = axios.create({
  baseURL: '/',
  timeout: 5000,
});

export async function sendWithCsrf(method, url, data, headers = {}) {
  const { data: csrf } = await api.get('/api/auth/csrf');
  return api.request({ method, url, data, headers: { ...headers, [csrf.headerName]: csrf.token } });
}

export function errorMessage(error, fallback) {
  return error.response?.data?.message || fallback;
}

export default api;

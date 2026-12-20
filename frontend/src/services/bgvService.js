import axios from 'axios';

export const API_ORIGIN = import.meta.env.VITE_API_BASE || '';
export const API_BASE_URL = `${API_ORIGIN}/api/bgv-requests`;

const api = axios.create();

function clearSession() {
  sessionStorage.removeItem('bgv_token');
  sessionStorage.removeItem('bgv_session_user');
}

api.interceptors.request.use((config) => {
  const token = sessionStorage.getItem('bgv_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});
api.interceptors.response.use(
  (response) => response,
  (error) => {
    // An expired or rejected token must not leave the UI showing a signed-in session.
    if (error.response?.status === 401) {
      clearSession();
      window.location.hash = '#/login';
    }
    return Promise.reject(error);
  }
);

export async function login(email, password) {
  // Login uses plain axios so a rejected password does not trigger the session-expiry interceptor.
  const res = await axios.post(`${API_ORIGIN}/api/auth/login`, {
    email: email.trim(),
    password,
  });
  const data = res.data?.data;
  if (!data?.token || !data?.role) throw new Error('Invalid login response');
  sessionStorage.setItem('bgv_token', data.token);
  sessionStorage.setItem('bgv_session_user', JSON.stringify(data));
  return data;
}

async function getAllPages(url) {
  // Dashboards consume complete result sets even though the API limits each page.
  const data = [];
  let offset = 0;
  let response;
  do {
    response = await api.get(url, { params: { offset, limit: 200 } });
    const page = response.data;
    if (!Array.isArray(page?.data) || !Number.isInteger(page.total)) {
      throw new Error('Invalid paginated response');
    }
    data.push(...page.data);
    // Avoid an infinite loop if the server advertises rows but returns an empty page.
    if (!page.data.length && data.length < page.total) {
      throw new Error('Incomplete paginated response');
    }
    offset += page.data.length;
  } while (offset < response.data.total);
  return { ...response, data: { ...response.data, data, offset: 0 } };
}

export const bgvService = {
  login,
  getSessionUser: () => {
    try { return JSON.parse(sessionStorage.getItem('bgv_session_user') || 'null'); }
    catch { return null; }
  },
  clearSession,
  createUser: (data) => api.post(`${API_ORIGIN}/api/users`, data),
  getUsers: (offset = 0, limit = 200) => api.get(`${API_ORIGIN}/api/users`, { params: { offset, limit } }),
  getAllUsers: () => getAllPages(`${API_ORIGIN}/api/users`),
  bulkStatus: (data) => api.post(`${API_BASE_URL}/bulk-status`, data),

  createRequest: (data) => api.post(API_BASE_URL, data),

  updateRequest: (id, data) => api.put(`${API_BASE_URL}/${id}`, data),

  getRequest: (id) => api.get(`${API_BASE_URL}/${id}`),

  getAllRequests: () => getAllPages(API_BASE_URL),

  getRequestsByPsNumber: (psNumber) => getAllPages(`${API_BASE_URL}/ps/${encodeURIComponent(psNumber)}`),

  getHistoryByPsNumber: (psNumber) => getAllPages(`${API_BASE_URL}/history/ps/${encodeURIComponent(psNumber)}`),

  getHistoryByResourcePsNo: (resourcePsNo) => getAllPages(`${API_BASE_URL}/history/resource-ps/${encodeURIComponent(resourcePsNo)}`),

  getHistoryByCandidateId: (candidateId) => getAllPages(`${API_BASE_URL}/history/candidate/${encodeURIComponent(candidateId)}`),

  searchHistory: (searchTerm) => getAllPages(`${API_BASE_URL}/history/search/${encodeURIComponent(searchTerm)}`),

  getCountryGeoRegionMapping: () => api.get(`${API_BASE_URL}/config/country-georegion-mapping`),
};

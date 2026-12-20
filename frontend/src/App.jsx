import React, { useEffect, useState } from 'react';
import PmForm from './components/PmForm';
import PmDashboard from './components/PmDashboard';
import History from './components/History';
import AdminForm from './components/AdminForm';
import SuperAdmin from './components/SuperAdmin';
import UserManagement from './components/UserManagement';
import { bgvService } from './services/bgvService';

function Footer() {
  return <footer style={{ textAlign: 'center', padding: '24px 0', color: 'var(--muted)' }}>Developed by Anapana Karthik Reddy</footer>;
}

export default function App() {
  const [route, setRoute] = useState(window.location.hash || '');
  const [theme, setTheme] = useState('light');
  const [sessionRole, setSessionRole] = useState('');
  const [loginEmail, setLoginEmail] = useState('');
  const [loginPassword, setLoginPassword] = useState('');
  const [loginError, setLoginError] = useState('');

  useEffect(() => {
    const onHash = () => {
      setRoute(window.location.hash || '');
      const stored = bgvService.getSessionUser();
      const storedRole = stored?.role || '';
      // Remove credentials left in persistent storage by older versions.
      window.localStorage.removeItem('bgvUserRole');
      window.localStorage.removeItem('bgvUserPs');
      window.localStorage.removeItem('bgv_token');
      setSessionRole(storedRole);
    };
    window.addEventListener('hashchange', onHash);
    onHash();
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  useEffect(() => {
    const saved = window.localStorage.getItem('app-theme');
    if (saved === 'dark' || saved === 'light') setTheme(saved);
  }, []);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme === 'dark' ? 'dark' : 'light');
    window.localStorage.setItem('app-theme', theme);
  }, [theme]);

  const toggleTheme = () => setTheme(t => (t === 'dark' ? 'light' : 'dark'));

  const roleToRoute = (role) => {
    if (role === 'PM') return '#/pm-dashboard';
    if (role === 'PMO_ADMIN') return '#/admin';
    if (role === 'SUPER_ADMIN') return '#/super-admin';
    return '';
  };

  const handleLogin = async () => {
    const email = loginEmail.trim();
    if (!email || !loginPassword) {
      setLoginError('Email and password are required');
      return;
    }
    setLoginError('');
    try {
      const user = await bgvService.login(email, loginPassword);
      const role = user?.role;
      setSessionRole(role || '');
      window.location.hash = roleToRoute(role);
    } catch (error) {
      setLoginError(error.response?.data?.message || 'Could not reach the server. Start the backend (port 8080) and try again.');
    }
  };

  const renderLogin = () => (
    <div className="app-shell">
      <div className="container">
        <div className="page-header">
          <div className="brand">
            <div className="page-title">BGV Request Management System</div>
            <div className="muted" style={{ fontSize: '15px' }}>
              Sign in with your email and password
            </div>
          </div>

          <div style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
            <button className="theme-toggle" onClick={toggleTheme} aria-label="Toggle theme">
              {theme === 'dark' ? 'Light mode' : 'Dark mode'}
            </button>
          </div>
        </div>

        <div style={{
          background: 'var(--card-bg)',
          borderRadius: '16px',
          padding: '32px',
          marginTop: 24,
          border: '1px solid var(--border-color)',
          maxWidth: '520px',
          marginLeft: 'auto',
          marginRight: 'auto'
        }}>
          <h2 style={{ marginTop: 0, marginBottom: 16, color: 'var(--text-color)' }}>
            Login
          </h2>
          <div style={{ display: 'grid', gap: 16 }}>
            <label style={{ display: 'grid', gap: 6, fontWeight: 600, color: 'var(--text-color)' }}>
              <span>Email <span style={{ color: '#ef4444' }}>*</span></span>
              <input
                type="email"
                value={loginEmail}
                onChange={(e) => setLoginEmail(e.target.value)}
                placeholder="Enter email"
                style={{
                  padding: '10px 12px',
                  borderRadius: '8px',
                  border: '1px solid var(--input-border)',
                  background: 'var(--input-bg)',
                  color: 'var(--input-text)'
                }}
              />
            </label>

            <label style={{ display: 'grid', gap: 6, fontWeight: 600, color: 'var(--text-color)' }}>
              Password
              <input
                type="password"
                value={loginPassword}
                onChange={(e) => setLoginPassword(e.target.value)}
                placeholder="Enter password"
                style={{
                  padding: '10px 12px',
                  borderRadius: '8px',
                  border: '1px solid var(--input-border)',
                  background: 'var(--input-bg)',
                  color: 'var(--input-text)'
                }}
              />
            </label>

            {loginError && (
              <div style={{ color: '#c33', background: '#fee', padding: '10px 12px', borderRadius: '8px' }}>
                {loginError}
              </div>
            )}

            <button
              className="btn-primary"
              onClick={handleLogin}
              style={{ padding: '12px 20px', borderRadius: '8px', fontWeight: 700 }}
            >
              Continue
            </button>
          </div>
        </div>
        <Footer />
      </div>
    </div>
  );

  const isLoginRoute = route === '' || route === '#/login';
  // These checks control navigation only; the backend independently authorizes every API request.
  if (isLoginRoute || !sessionRole) {
    return renderLogin();
  }

  if (route.startsWith('#/pm-dashboard')) {
    if (sessionRole !== 'PM') return renderLogin();
    return <><PmDashboard /><Footer /></>;
  }
  if (route.startsWith('#/pm')) {
    if (sessionRole !== 'PM') return renderLogin();
    return <><PmForm /><Footer /></>;
  }
  if (route.startsWith('#/history')) return <><History /><Footer /></>;
  if (route.startsWith('#/admin')) {
    if (sessionRole !== 'PMO_ADMIN' && sessionRole !== 'SUPER_ADMIN') return renderLogin();
    return <><AdminForm /><Footer /></>;
  }
  if (route.startsWith('#/super-admin')) {
    if (sessionRole !== 'SUPER_ADMIN') return renderLogin();
    return <><SuperAdmin /><Footer /></>;
  }
  if (route.startsWith('#/users')) {
    if (sessionRole !== 'PMO_ADMIN' && sessionRole !== 'SUPER_ADMIN') return renderLogin();
    return <><UserManagement /><Footer /></>;
  }

  window.location.hash = roleToRoute(sessionRole);
  return null;
}

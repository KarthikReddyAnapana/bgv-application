import React, { useEffect, useState } from 'react';
import '../styles/form.css';
import { bgvService } from '../services/bgvService';
import ThemeToggleButton from './ThemeToggleButton';

export default function UserManagement() {
  const sessionUser = bgvService.getSessionUser();
  const [users, setUsers] = useState([]);
  const [message, setMessage] = useState('');
  const [form, setForm] = useState({
    email: '',
    password: '',
    firstName: '',
    lastName: '',
    role: 'PM',
    psNumber: ''
  });

  const loadUsers = async () => {
    try {
      const response = await bgvService.getAllUsers();
      setUsers(response.data?.data || []);
      return true;
    } catch (error) {
      setMessage(error.response?.data?.message || 'Could not load users');
      return false;
    }
  };

  useEffect(() => { loadUsers(); }, []);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setMessage('');
    try {
      // Only PM accounts have PS numbers; the server enforces the provisioning rules.
      await bgvService.createUser({ ...form, psNumber: form.role === 'PM' ? form.psNumber : null });
      setForm({ email: '', password: '', firstName: '', lastName: '', role: 'PM', psNumber: '' });
      if (await loadUsers()) setMessage('User created');
    } catch (error) {
      setMessage(error.response?.data?.message || 'Could not create user');
    }
  };

  const logout = () => {
    bgvService.clearSession();
    window.location.hash = '#/login';
  };

  return (
    <div style={{ minHeight: '100vh', background: 'var(--page-bg)', padding: '40px 20px' }}>
      <ThemeToggleButton />
      <div className="admin-wrapper">
        <div style={{ display: 'flex', gap: 10, marginBottom: 16 }}>
          <button className="btn-secondary" onClick={() => window.location.hash = sessionUser?.role === 'SUPER_ADMIN' ? '#/super-admin' : '#/admin'}>
            Back
          </button>
          <button className="btn-secondary" onClick={logout}>Logout</button>
        </div>
        <h2 className="form-title">User Management</h2>
        {message && <div className="message">{message}</div>}

        <form onSubmit={handleSubmit} style={{ display: 'grid', gap: 12, maxWidth: 520 }}>
          <input placeholder="Email" type="email" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} required />
          <input placeholder="Password (12–72 UTF-8 bytes)" type="password" value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} required />
          <input placeholder="First name" value={form.firstName} onChange={e => setForm({ ...form, firstName: e.target.value })} required />
          <input placeholder="Last name" value={form.lastName} onChange={e => setForm({ ...form, lastName: e.target.value })} required />
          <select value={form.role} onChange={e => setForm({ ...form, role: e.target.value })}>
            <option value="PM">PM</option>
            {sessionUser?.role === 'SUPER_ADMIN' && <option value="PMO_ADMIN">PMO Admin</option>}
            {sessionUser?.role === 'SUPER_ADMIN' && <option value="SUPER_ADMIN">Super Admin</option>}
          </select>
          {form.role === 'PM' && (
            <input placeholder="Numeric PS number" value={form.psNumber} onChange={e => setForm({ ...form, psNumber: e.target.value })} required />
          )}
          <button className="btn-primary" type="submit">Create account</button>
        </form>

        <table className="admin-table" style={{ marginTop: 24 }}>
          <thead><tr><th>Email</th><th>Name</th><th>Role</th><th>PS Number</th><th>Status</th></tr></thead>
          <tbody>
            {users.map(user => (
              <tr key={user.id}>
                <td>{user.email}</td><td>{user.fullName}</td><td>{user.role}</td>
                <td>{user.psNumber || '—'}</td><td>{user.enabled ? 'Enabled' : 'Disabled'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

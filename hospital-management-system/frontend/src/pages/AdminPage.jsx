import React, { useEffect, useState, useCallback } from 'react';
import { Edit2, Plus, ShieldCheck, Trash2 } from 'lucide-react';
import { api, getErrMsg } from '../api/client';
import { useToast } from '../context/ToastContext';
import { Modal, StatusBadge, formatDateTime } from '../components/ui';

export default function AdminPage() {
  const toast = useToast();
  const [tab, setTab] = useState('users');
  const [users, setUsers] = useState([]);
  const [roles, setRoles] = useState([]);
  const [permissions, setPermissions] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);

  const [roleFilter, setRoleFilter] = useState('');
  const [search, setSearch] = useState('');
  const [editUser, setEditUser] = useState(null);
  const [showCreate, setShowCreate] = useState(false);
  const [deptName, setDeptName] = useState('');

  const loadUsers = useCallback(async () => {
    try {
      const { data } = await api.get('/users', { params: { role: roleFilter, search, size: 100 } });
      setUsers(data.content || []);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, [roleFilter, search]);

  const loadMeta = useCallback(() => {
    api.get('/roles').then((r) => setRoles(r.data)).catch(() => {});
    api.get('/permissions').then((r) => setPermissions(r.data)).catch(() => {});
    api.get('/departments').then((r) => setDepartments(r.data)).catch(() => {});
    api.get('/audit-logs?size=50').then((r) => setAuditLogs(r.data.content || [])).catch(() => {});
  }, []);

  useEffect(() => { loadUsers(); }, [loadUsers]);
  useEffect(() => { loadMeta(); }, [loadMeta]);

  const deleteUser = async (u) => {
    if (!window.confirm(`Deactivate user ${u.fullName}?`)) return;
    try {
      await api.delete(`/users/${u.id}`);
      toast.success('User deactivated.');
      loadUsers();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  const toggleRolePerm = async (role, permName) => {
    const has = role.permissions.includes(permName);
    const next = has ? role.permissions.filter((p) => p !== permName) : [...role.permissions, permName];
    try {
      await api.put(`/roles/${role.id}/permissions`, { permissionNames: next });
      toast.success(`Updated ${role.name} permissions.`);
      loadMeta();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  const addDept = async () => {
    if (!deptName.trim()) return;
    try {
      await api.post('/departments', { name: deptName.trim(), description: 'Hospital department' });
      setDeptName('');
      toast.success('Department created.');
      loadMeta();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Users, Roles &amp; Access Control</h1>
          <p>Create, update, and deactivate doctors, nurses, patients, and staff with granular RBAC permissions.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setShowCreate(true)}>
          <Plus size={16} /> Create User
        </button>
      </div>

      <div className="tabs">
        <button className={`tab-btn ${tab === 'users' ? 'active' : ''}`} onClick={() => setTab('users')}>Users ({users.length})</button>
        <button className={`tab-btn ${tab === 'rbac' ? 'active' : ''}`} onClick={() => setTab('rbac')}><ShieldCheck size={14} style={{ verticalAlign: 'text-bottom', marginRight: 4 }} /> Role-Permission Matrix</button>
        <button className={`tab-btn ${tab === 'depts' ? 'active' : ''}`} onClick={() => setTab('depts')}>Departments ({departments.length})</button>
        <button className={`tab-btn ${tab === 'audit' ? 'active' : ''}`} onClick={() => setTab('audit')}>Audit Logs</button>
      </div>

      {tab === 'users' && (
        <div className="card">
          <div className="filter-bar">
            <input className="input" style={{ maxWidth: 280 }} placeholder="Search name or email..." value={search} onChange={(e) => setSearch(e.target.value)} />
            <select className="select" style={{ width: 180 }} value={roleFilter} onChange={(e) => setRoleFilter(e.target.value)}>
              <option value="">All Roles</option>
              {roles.map((r) => <option key={r.id} value={r.name}>{r.name}</option>)}
            </select>
          </div>
          <div className="table-wrap">
            <table>
              <thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Role(s)</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id}>
                    <td style={{ fontWeight: 600 }}>{u.fullName}</td>
                    <td>{u.email}</td>
                    <td>{u.phone || '—'}</td>
                    <td>{u.roles.map((r) => <span key={r} className="badge badge-info" style={{ marginRight: 4 }}>{r}</span>)}</td>
                    <td><StatusBadge value={u.active ? 'ACTIVE' : 'CANCELLED'} /></td>
                    <td>
                      <div className="row" style={{ gap: 6 }}>
                        <button className="btn btn-secondary btn-sm" onClick={() => setEditUser(u)}><Edit2 size={13} /> Edit</button>
                        <button className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => deleteUser(u)}><Trash2 size={13} /></button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'rbac' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Permission</th>
                  {roles.map((r) => <th key={r.id} style={{ textAlign: 'center' }}>{r.name}</th>)}
                </tr>
              </thead>
              <tbody>
                {permissions.map((p) => (
                  <tr key={p.id}>
                    <td>
                      <div className="mono" style={{ fontWeight: 700 }}>{p.name}</div>
                      <div className="muted" style={{ fontSize: '0.75rem' }}>{p.description}</div>
                    </td>
                    {roles.map((r) => (
                      <td key={r.id} style={{ textAlign: 'center' }}>
                        <input
                          type="checkbox"
                          checked={r.permissions.includes(p.name)}
                          disabled={r.name === 'ADMIN'}
                          onChange={() => toggleRolePerm(r, p.name)}
                          style={{ width: 16, height: 16, cursor: r.name === 'ADMIN' ? 'not-allowed' : 'pointer' }}
                        />
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'depts' && (
        <div className="card" style={{ maxWidth: 680 }}>
          <div className="row" style={{ marginBottom: 14 }}>
            <input className="input" placeholder="New department name (e.g. Dermatology)" value={deptName} onChange={(e) => setDeptName(e.target.value)} />
            <button className="btn btn-primary" onClick={addDept}>Add Department</button>
          </div>
          {departments.map((d) => (
            <div key={d.id} className="row-between" style={{ padding: '10px 0', borderBottom: '1px solid var(--border)' }}>
              <div><strong>{d.name}</strong><div className="muted">{d.description}</div></div>
              <StatusBadge value="ACTIVE" />
            </div>
          ))}
        </div>
      )}

      {tab === 'audit' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Entity</th><th>Details</th></tr></thead>
              <tbody>
                {auditLogs.map((a) => (
                  <tr key={a.id}>
                    <td>{formatDateTime(a.createdAt)}</td>
                    <td className="mono">{a.actorEmail}</td>
                    <td><span className="badge badge-teal">{a.action}</span></td>
                    <td>{a.entityType}</td>
                    <td className="muted">{a.details}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {(showCreate || editUser) && (
        <UserFormModal
          user={editUser}
          roles={roles}
          departments={departments}
          onClose={() => { setShowCreate(false); setEditUser(null); }}
          onSaved={() => { setShowCreate(false); setEditUser(null); loadUsers(); }}
        />
      )}
    </div>
  );
}

function UserFormModal({ user, roles, departments, onClose, onSaved }) {
  const toast = useToast();
  const isEdit = Boolean(user);
  const [f, setF] = useState({
    fullName: user?.fullName || '',
    email: user?.email || '',
    phone: user?.phone || '',
    password: '',
    role: user?.roles?.[0] || 'DOCTOR',
    active: user ? user.active : true,
    departmentId: departments[0]?.id || '',
    specialization: 'Specialist',
    consultationFee: '600',
  });

  const submit = async () => {
    try {
      if (isEdit) {
        await api.put(`/users/${user.id}`, {
          fullName: f.fullName,
          phone: f.phone,
          active: f.active,
          newPassword: f.password || null,
          roles: [f.role],
        });
        toast.success('User updated.');
      } else {
        await api.post('/users', {
          fullName: f.fullName,
          email: f.email,
          phone: f.phone,
          password: f.password,
          roles: [f.role],
          departmentId: f.role === 'DOCTOR' ? f.departmentId : null,
          specialization: f.role === 'DOCTOR' ? f.specialization : null,
          consultationFee: f.role === 'DOCTOR' ? Number(f.consultationFee) : null,
        });
        toast.success('User created.');
      }
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <Modal title={isEdit ? `Edit ${user.fullName}` : 'Create New User'} onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>{isEdit ? 'Save Changes' : 'Create User'}</button></>}>
      <div className="form-grid">
        <div className="field"><label>Full Name *</label><input className="input" value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} /></div>
        <div className="field"><label>Role *</label><select className="select" value={f.role} onChange={(e) => setF({ ...f, role: e.target.value })}>{roles.map((r) => <option key={r.id} value={r.name}>{r.name}</option>)}</select></div>
        {!isEdit && <div className="field"><label>Email *</label><input className="input" type="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></div>}
        <div className="field"><label>Phone</label><input className="input" value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} /></div>
        <div className="field"><label>{isEdit ? 'Reset Password (optional)' : 'Password * (min 6)'}</label><input className="input" type="password" value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} /></div>
        {isEdit && (
          <div className="field" style={{ justifyContent: 'center' }}>
            <label className="row" style={{ cursor: 'pointer', marginTop: 18 }}>
              <input type="checkbox" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} /> Active Account
            </label>
          </div>
        )}
        {!isEdit && f.role === 'DOCTOR' && (
          <>
            <div className="field"><label>Department</label><select className="select" value={f.departmentId} onChange={(e) => setF({ ...f, departmentId: e.target.value })}>{departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</select></div>
            <div className="field"><label>Specialization</label><input className="input" value={f.specialization} onChange={(e) => setF({ ...f, specialization: e.target.value })} /></div>
            <div className="field"><label>Consultation Fee (INR)</label><input className="input" type="number" value={f.consultationFee} onChange={(e) => setF({ ...f, consultationFee: e.target.value })} /></div>
          </>
        )}
      </div>
    </Modal>
  );
}

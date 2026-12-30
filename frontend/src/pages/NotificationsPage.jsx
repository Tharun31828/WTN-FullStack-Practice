import React, { useEffect, useState, useCallback } from 'react';
import { useOutletContext } from 'react-router-dom';
import { Bell, CheckCheck, Send } from 'lucide-react';
import { api, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { StatusBadge, formatDateTime } from '../components/ui';

export default function NotificationsPage() {
  const { hasRole } = useAuth();
  const toast = useToast();
  const outletCtx = useOutletContext();
  const isAdmin = hasRole('ADMIN');

  const [tab, setTab] = useState('inbox');
  const [items, setItems] = useState([]);
  const [logs, setLogs] = useState([]);
  const [testForm, setTestForm] = useState({ email: 'patient.arjun@hms.local', phone: '+91-9876501001', category: 'HEALTH', title: 'Health Checkup Reminder', message: 'Please schedule your annual health screening.' });

  const loadAll = useCallback(async () => {
    try {
      const { data } = await api.get('/notifications');
      setItems(data);
      if (isAdmin) {
        api.get('/notifications/logs').then((r) => setLogs(r.data)).catch(() => {});
      }
      outletCtx?.refreshUnread?.();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, [isAdmin]);

  useEffect(() => { loadAll(); }, [loadAll]);

  const markRead = async (id) => {
    await api.patch(`/notifications/${id}/read`);
    loadAll();
  };

  const markAllRead = async () => {
    await api.patch('/notifications/read-all');
    toast.success('All notifications marked read.');
    loadAll();
  };

  const sendTest = async (e) => {
    e.preventDefault();
    try {
      await api.post('/notifications/send-test', testForm);
      toast.success('Notification dispatched via Spring Async Event!');
      setTimeout(loadAll, 600);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Notifications &amp; Delivery Logs</h1>
          <p>Appointment, billing, lab, pharmacy, and health alerts dispatched via Spring Events (SMTP / Twilio ready).</p>
        </div>
        <button className="btn btn-secondary" onClick={markAllRead}>
          <CheckCheck size={16} /> Mark All Read
        </button>
      </div>

      <div className="tabs">
        <button className={`tab-btn ${tab === 'inbox' ? 'active' : ''}`} onClick={() => setTab('inbox')}>In-App Inbox ({items.length})</button>
        {isAdmin && <button className={`tab-btn ${tab === 'logs' ? 'active' : ''}`} onClick={() => setTab('logs')}>Email / SMS Outbox Logs ({logs.length})</button>}
        {isAdmin && <button className={`tab-btn ${tab === 'send' ? 'active' : ''}`} onClick={() => setTab('send')}>Send Alert</button>}
      </div>

      {tab === 'inbox' && (
        <div className="card">
          {items.length === 0 ? (
            <div className="empty">You're all caught up!</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {items.map((n) => (
                <div
                  key={n.id}
                  style={{
                    padding: 14,
                    borderRadius: 10,
                    border: '1px solid var(--border)',
                    background: n.read ? '#fff' : '#f0fdfa',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'flex-start',
                    gap: 12,
                  }}
                >
                  <div className="row" style={{ alignItems: 'flex-start', gap: 10 }}>
                    <Bell size={17} color={n.read ? '#94a3b8' : '#0d9488'} style={{ marginTop: 3 }} />
                    <div>
                      <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>
                        {n.title} <span className="badge badge-neutral" style={{ marginLeft: 6 }}>{n.category}</span>
                      </div>
                      <div className="muted" style={{ color: '#334155', marginTop: 2 }}>{n.message}</div>
                      <div className="muted" style={{ fontSize: '0.73rem', marginTop: 4 }}>{formatDateTime(n.createdAt)}</div>
                    </div>
                  </div>
                  {!n.read && (
                    <button className="btn btn-secondary btn-sm" onClick={() => markRead(n.id)}>Mark read</button>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'logs' && isAdmin && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Time</th><th>Channel</th><th>Recipient</th><th>Category</th><th>Subject</th><th>Status</th></tr></thead>
              <tbody>
                {logs.map((l) => (
                  <tr key={l.id}>
                    <td>{formatDateTime(l.createdAt)}</td>
                    <td><span className="badge badge-info">{l.channel}</span></td>
                    <td className="mono">{l.recipientAddress}</td>
                    <td>{l.category}</td>
                    <td>{l.subject}</td>
                    <td><StatusBadge value={l.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'send' && isAdmin && (
        <form onSubmit={sendTest} className="card" style={{ maxWidth: 640 }}>
          <h3 className="card-title" style={{ marginBottom: 14 }}>Dispatch Email / SMS Health Update</h3>
          <div className="form-grid">
            <div className="field"><label>Recipient Email</label><input className="input" value={testForm.email} onChange={(e) => setTestForm({ ...testForm, email: e.target.value })} /></div>
            <div className="field"><label>Recipient Phone</label><input className="input" value={testForm.phone} onChange={(e) => setTestForm({ ...testForm, phone: e.target.value })} /></div>
            <div className="field"><label>Category</label><select className="select" value={testForm.category} onChange={(e) => setTestForm({ ...testForm, category: e.target.value })}><option>HEALTH</option><option>APPOINTMENT</option><option>BILLING</option><option>LAB</option></select></div>
            <div className="field"><label>Subject / Title *</label><input className="input" required value={testForm.title} onChange={(e) => setTestForm({ ...testForm, title: e.target.value })} /></div>
            <div className="field full"><label>Message *</label><textarea className="textarea" required value={testForm.message} onChange={(e) => setTestForm({ ...testForm, message: e.target.value })} /></div>
          </div>
          <button className="btn btn-primary" type="submit" style={{ marginTop: 14 }}><Send size={15} /> Dispatch Notification</button>
        </form>
      )}
    </div>
  );
}

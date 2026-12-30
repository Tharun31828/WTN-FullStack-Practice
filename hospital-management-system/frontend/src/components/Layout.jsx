import React, { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate, useLocation } from 'react-router-dom';
import { Client } from '@stomp/stompjs';
import {
  Activity, Bell, CalendarDays, CreditCard, FileText, FlaskConical,
  LayoutDashboard, LogOut, Menu, MessageSquare, Pill, ShieldCheck, Users, X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { api } from '../api/client';
import { initials } from './ui';
import { useToast } from '../context/ToastContext';

export default function Layout() {
  const { user, logout, hasRole, isPatientOnly } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);

  useEffect(() => {
    setSidebarOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    if (!user) return;
    api.get('/notifications/unread-count')
      .then((r) => setUnreadCount(r.data.count || 0))
      .catch(() => {});

    // Live STOMP WebSocket subscription for instant in-app alerts
    const token = localStorage.getItem('hms_access_token');
    const wsProtocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const wsUrl = `${wsProtocol}://${window.location.host}/ws`;

    const client = new Client({
      brokerURL: wsUrl,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      onConnect: () => {
        client.subscribe(`/topic/notifications/${user.id}`, (msg) => {
          try {
            const payload = JSON.parse(msg.body);
            setUnreadCount((c) => c + 1);
            toast.info(`${payload.title}: ${payload.message}`);
          } catch {
            /* ignore malformed */
          }
        });
      },
    });
    client.activate();
    return () => {
      client.deactivate();
    };
  }, [user?.id]);

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  const navItems = isPatientOnly
    ? [
        { section: 'Patient Portal' },
        { to: '/', label: 'Overview', icon: LayoutDashboard },
        { to: '/appointments', label: 'Appointments', icon: CalendarDays },
        { to: '/my-records', label: 'Medical Records', icon: FileText },
        { to: '/laboratory', label: 'Lab Reports', icon: FlaskConical },
        { to: '/billing', label: 'Bills & Payments', icon: CreditCard },
        { section: 'Communication' },
        { to: '/chat', label: 'Live Chat', icon: MessageSquare },
        { to: '/notifications', label: 'Notifications', icon: Bell, badge: unreadCount },
      ]
    : [
        { section: 'Operations' },
        { to: '/', label: 'Dashboard & Reports', icon: LayoutDashboard },
        { to: '/appointments', label: 'Appointments', icon: CalendarDays },
        { to: '/patients', label: 'Patients & EHR', icon: Users },
        { section: 'Clinical & Fulfillment' },
        ...(hasRole('ADMIN', 'PHARMACIST', 'DOCTOR', 'NURSE')
          ? [{ to: '/pharmacy', label: 'Pharmacy', icon: Pill }]
          : []),
        { to: '/laboratory', label: 'Laboratory', icon: FlaskConical },
        { to: '/billing', label: 'Billing & Invoicing', icon: CreditCard },
        { section: 'Communication' },
        { to: '/chat', label: 'Real-Time Chat', icon: MessageSquare },
        { to: '/notifications', label: 'Notifications', icon: Bell, badge: unreadCount },
        ...(hasRole('ADMIN')
          ? [{ section: 'Administration' }, { to: '/admin', label: 'Users & RBAC', icon: ShieldCheck }]
          : []),
      ];

  const primaryRole = user?.roles?.[0] || 'USER';

  return (
    <div className="app-shell">
      <aside className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="sidebar-brand">
          <div className="brand-mark">
            <Activity size={21} strokeWidth={2.5} />
          </div>
          <div>
            <div className="brand-title">MedCore HMS</div>
            <div className="brand-sub">Hospital Care Suite</div>
          </div>
          <button
            className="mobile-menu-btn"
            style={{ marginLeft: 'auto', color: '#fff', borderColor: 'rgba(255,255,255,0.2)' }}
            onClick={() => setSidebarOpen(false)}
          >
            <X size={16} />
          </button>
        </div>

        <nav className="sidebar-nav">
          {navItems.map((item, idx) =>
            item.section ? (
              <div key={idx} className="nav-section-label">{item.section}</div>
            ) : (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.to === '/'}
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <item.icon size={18} />
                <span>{item.label}</span>
                {item.badge > 0 && <span className="nav-badge">{item.badge}</span>}
              </NavLink>
            )
          )}
        </nav>

        <div className="sidebar-footer">
          <div className="user-chip">
            <div className="avatar">{initials(user?.fullName)}</div>
            <div style={{ minWidth: 0, flex: 1 }}>
              <div style={{ color: '#fff', fontSize: '0.82rem', fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {user?.fullName}
              </div>
              <div style={{ fontSize: '0.7rem', color: '#94a3b8' }}>{primaryRole}</div>
            </div>
            <button
              onClick={handleLogout}
              title="Sign out"
              style={{ background: 'transparent', border: 'none', color: '#94a3b8', cursor: 'pointer', padding: 4 }}
            >
              <LogOut size={16} />
            </button>
          </div>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="row">
            <button className="mobile-menu-btn" onClick={() => setSidebarOpen(true)}>
              <Menu size={18} />
            </button>
            <span className="topbar-title">MedCore Hospital Management System</span>
          </div>
          <div className="topbar-actions">
            <span className="badge badge-teal">{primaryRole}</span>
            <button
              className="btn btn-secondary btn-sm"
              onClick={() => navigate('/notifications')}
              style={{ position: 'relative' }}
            >
              <Bell size={15} />
              <span>{unreadCount}</span>
            </button>
          </div>
        </header>

        <main className="content">
          <Outlet context={{ refreshUnread: () => api.get('/notifications/unread-count').then((r) => setUnreadCount(r.data.count || 0)).catch(() => {}) }} />
        </main>
      </div>
    </div>
  );
}

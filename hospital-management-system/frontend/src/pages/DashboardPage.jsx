import React, { useEffect, useState, useCallback } from 'react';
import { Link } from 'react-router-dom';
import {
  ResponsiveContainer, AreaChart, Area, XAxis, YAxis, Tooltip, CartesianGrid,
  BarChart, Bar, PieChart, Pie, Cell,
} from 'recharts';
import {
  AlertTriangle, CalendarCheck, CreditCard, Download, FlaskConical,
  IndianRupee, Printer, Users, FileText, MessageSquare,
} from 'lucide-react';
import { api, downloadAuthenticated, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { formatCurrency, formatDate, StatusBadge } from '../components/ui';

const PIE_COLORS = ['#0d9488', '#2563eb', '#f59e0b', '#ef4444', '#6366f1'];

export default function DashboardPage() {
  const { user, isPatientOnly } = useAuth();
  if (isPatientOnly) return <PatientHome user={user} />;
  return <StaffAnalyticsDashboard />;
}

function PatientHome({ user }) {
  const [appts, setAppts] = useState([]);
  const [invoices, setInvoices] = useState([]);
  const [labs, setLabs] = useState([]);

  useEffect(() => {
    Promise.all([
      api.get('/appointments').then((r) => setAppts(r.data)).catch(() => {}),
      api.get('/billing/invoices').then((r) => setInvoices(r.data)).catch(() => {}),
      api.get('/lab/orders').then((r) => setLabs(r.data)).catch(() => {}),
    ]);
  }, []);

  const upcoming = appts.filter((a) => a.status === 'SCHEDULED');
  const totalDue = invoices.reduce((s, i) => s + Number(i.dueAmount || 0), 0);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Welcome, {user?.fullName}</h1>
          <p>Your appointments, medical records, lab results, and invoices at a glance.</p>
        </div>
        <Link to="/appointments" className="btn btn-primary">Book Appointment</Link>
      </div>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Upcoming Visits</div>
            <div className="kpi-value">{upcoming.length}</div>
            <div className="kpi-sub">{appts.length} total appointments</div>
          </div>
          <div className="kpi-icon" style={{ background: '#dbeafe', color: '#2563eb' }}><CalendarCheck size={20} /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Pending Dues</div>
            <div className="kpi-value">{formatCurrency(totalDue)}</div>
            <div className="kpi-sub">{invoices.filter((i) => i.status !== 'PAID').length} open invoice(s)</div>
          </div>
          <div className="kpi-icon" style={{ background: '#fef3c7', color: '#d97706' }}><CreditCard size={20} /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Lab Tests</div>
            <div className="kpi-value">{labs.length}</div>
            <div className="kpi-sub">{labs.filter((l) => l.status === 'VERIFIED').length} verified reports</div>
          </div>
          <div className="kpi-icon" style={{ background: '#ccfbf1', color: '#0d9488' }}><FlaskConical size={20} /></div>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Upcoming Appointments</h3>
            <Link to="/appointments" className="btn btn-ghost btn-sm">View all</Link>
          </div>
          {upcoming.length === 0 ? (
            <div className="empty">No upcoming appointments scheduled.</div>
          ) : (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Date</th><th>Doctor</th><th>Department</th><th>Status</th></tr></thead>
                <tbody>
                  {upcoming.slice(0, 5).map((a) => (
                    <tr key={a.id}>
                      <td>{formatDate(a.appointmentDate)} • {String(a.startTime).slice(0, 5)}</td>
                      <td style={{ fontWeight: 600 }}>{a.doctorName}</td>
                      <td>{a.departmentName || '—'}</td>
                      <td><StatusBadge value={a.status} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <div className="card">
          <h3 className="card-title" style={{ marginBottom: 14 }}>Quick Actions</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            {[
              { to: '/appointments', icon: CalendarCheck, label: 'Book / Reschedule', color: '#2563eb', bg: '#eff6ff' },
              { to: '/my-records', icon: FileText, label: 'View Medical Records', color: '#0d9488', bg: '#f0fdfa' },
              { to: '/billing', icon: CreditCard, label: 'Pay Bills Online', color: '#d97706', bg: '#fffbeb' },
              { to: '/chat', icon: MessageSquare, label: 'Chat With Staff', color: '#4f46e5', bg: '#eef2ff' },
            ].map((q) => (
              <Link key={q.to} to={q.to} style={{ background: q.bg, padding: 16, borderRadius: 10, display: 'flex', flexDirection: 'column', gap: 8, border: '1px solid var(--border)' }}>
                <q.icon size={20} color={q.color} />
                <span style={{ fontWeight: 700, fontSize: '0.86rem' }}>{q.label}</span>
              </Link>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

function StaffAnalyticsDashboard() {
  const toast = useToast();
  const today = new Date().toISOString().slice(0, 10);
  const thirtyAgo = new Date(Date.now() - 30 * 86400000).toISOString().slice(0, 10);

  const [filters, setFilters] = useState({ start: thirtyAgo, end: today, departmentId: '', doctorId: '' });
  const [departments, setDepartments] = useState([]);
  const [doctors, setDoctors] = useState([]);
  const [overview, setOverview] = useState(null);
  const [reportType, setReportType] = useState('STAFF_PERFORMANCE');
  const [report, setReport] = useState(null);

  useEffect(() => {
    api.get('/departments').then((r) => setDepartments(r.data)).catch(() => {});
    api.get('/doctors').then((r) => setDoctors(r.data)).catch(() => {});
  }, []);

  const loadData = useCallback(async () => {
    const params = Object.fromEntries(Object.entries(filters).filter(([, v]) => v));
    try {
      const [ov, rp] = await Promise.all([
        api.get('/analytics/overview', { params }),
        api.get(`/analytics/reports/${reportType}`, { params }),
      ]);
      setOverview(ov.data);
      setReport(rp.data);
    } catch (err) {
      toast.error(getErrMsg(err, 'Could not load analytics.'));
    }
  }, [filters, reportType]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleExport = async () => {
    const qs = new URLSearchParams(Object.entries(filters).filter(([, v]) => v)).toString();
    try {
      await downloadAuthenticated(`/analytics/reports/${reportType}/export?${qs}`, `${reportType.toLowerCase()}.csv`);
      toast.success('CSV report downloaded.');
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Hospital Operations &amp; Analytics</h1>
          <p>Live revenue, appointment utilization, clinical outcomes, and exportable custom reports.</p>
        </div>
        <div className="row no-print">
          <button className="btn btn-secondary" onClick={() => window.print()}>
            <Printer size={15} /> Print View
          </button>
          <button className="btn btn-primary" onClick={handleExport}>
            <Download size={15} /> Export CSV
          </button>
        </div>
      </div>

      {/* Filters (HMS-5.2) */}
      <div className="card no-print" style={{ marginBottom: 18, padding: 14 }}>
        <div className="filter-bar" style={{ marginBottom: 0 }}>
          <div className="field" style={{ minWidth: 145 }}>
            <label>From</label>
            <input className="input" type="date" value={filters.start} onChange={(e) => setFilters({ ...filters, start: e.target.value })} />
          </div>
          <div className="field" style={{ minWidth: 145 }}>
            <label>To</label>
            <input className="input" type="date" value={filters.end} onChange={(e) => setFilters({ ...filters, end: e.target.value })} />
          </div>
          <div className="field" style={{ minWidth: 170 }}>
            <label>Department</label>
            <select className="select" value={filters.departmentId} onChange={(e) => setFilters({ ...filters, departmentId: e.target.value })}>
              <option value="">All Departments</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </div>
          <div className="field" style={{ minWidth: 190 }}>
            <label>Doctor</label>
            <select className="select" value={filters.doctorId} onChange={(e) => setFilters({ ...filters, doctorId: e.target.value })}>
              <option value="">All Doctors</option>
              {doctors.map((d) => <option key={d.id} value={d.id}>{d.fullName}</option>)}
            </select>
          </div>
          <div style={{ alignSelf: 'flex-end' }}>
            <button className="btn btn-secondary" onClick={() => setFilters({ start: thirtyAgo, end: today, departmentId: '', doctorId: '' })}>
              Reset 30d
            </button>
          </div>
        </div>
      </div>

      {/* KPIs (HMS-5.1) */}
      <div className="kpi-grid">
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Revenue Collected</div>
            <div className="kpi-value">{formatCurrency(overview?.totalCollected)}</div>
            <div className="kpi-sub">Billed: {formatCurrency(overview?.totalBilled)}</div>
          </div>
          <div className="kpi-icon" style={{ background: '#d1fae5', color: '#059669' }}><IndianRupee size={20} /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Pending Dues</div>
            <div className="kpi-value">{formatCurrency(overview?.pendingDues)}</div>
            <div className="kpi-sub">Across filtered period</div>
          </div>
          <div className="kpi-icon" style={{ background: '#fef3c7', color: '#d97706' }}><CreditCard size={20} /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Appointments</div>
            <div className="kpi-value">{overview?.totalAppointments ?? 0}</div>
            <div className="kpi-sub">{overview?.completedAppointments ?? 0} completed • {overview?.scheduledAppointments ?? 0} scheduled</div>
          </div>
          <div className="kpi-icon" style={{ background: '#dbeafe', color: '#2563eb' }}><CalendarCheck size={20} /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Patients / Alerts</div>
            <div className="kpi-value">{overview?.totalPatients ?? 0}</div>
            <div className="kpi-sub">{overview?.activeDoctors ?? 0} doctors • {overview?.pendingLabOrders ?? 0} pending labs</div>
          </div>
          <div className="kpi-icon" style={{ background: '#ccfbf1', color: '#0d9488' }}><Users size={20} /></div>
        </div>
      </div>

      {overview?.pharmacyAlerts > 0 && (
        <div className="alert-banner alert-warning no-print">
          <AlertTriangle size={18} style={{ flexShrink: 0, marginTop: 1 }} />
          <div>
            <strong>{overview.pharmacyAlerts} Pharmacy Stock/Expiry Alert(s)</strong> require review.{' '}
            <Link to="/pharmacy" style={{ fontWeight: 700, textDecoration: 'underline' }}>Open Pharmacy Alerts →</Link>
          </div>
        </div>
      )}

      {/* Charts */}
      <div className="chart-grid">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Daily Revenue &amp; Appointment Trend</h3>
          </div>
          <div style={{ width: '100%', height: 270 }}>
            <ResponsiveContainer>
              <AreaChart data={overview?.dailyTrend || []}>
                <defs>
                  <linearGradient id="revGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#0d9488" stopOpacity={0.35} />
                    <stop offset="95%" stopColor="#0d9488" stopOpacity={0.02} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="date" tick={{ fontSize: 11 }} />
                <YAxis tick={{ fontSize: 11 }} />
                <Tooltip />
                <Area type="monotone" dataKey="revenue" name="Revenue (INR)" stroke="#0d9488" fill="url(#revGrad)" strokeWidth={2.5} />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Appointments by Status</h3>
          </div>
          <div style={{ width: '100%', height: 270 }}>
            <ResponsiveContainer>
              <PieChart>
                <Pie data={overview?.appointmentsByStatus || []} dataKey="value" nameKey="name" innerRadius={56} outerRadius={90} paddingAngle={4} label>
                  {(overview?.appointmentsByStatus || []).map((_, i) => (
                    <Cell key={i} fill={PIE_COLORS[i % PIE_COLORS.length]} />
                  ))}
                </Pie>
                <Tooltip />
              </PieChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>

      <div className="grid-2" style={{ marginBottom: 18 }}>
        <div className="card">
          <h3 className="card-title" style={{ marginBottom: 12 }}>Appointments by Department</h3>
          <div style={{ width: '100%', height: 220 }}>
            <ResponsiveContainer>
              <BarChart data={overview?.appointmentsByDepartment || []}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="name" tick={{ fontSize: 11 }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                <Tooltip />
                <Bar dataKey="value" name="Visits" fill="#2563eb" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="card">
          <h3 className="card-title" style={{ marginBottom: 12 }}>Patient Clinical Outcomes</h3>
          <div style={{ width: '100%', height: 220 }}>
            <ResponsiveContainer>
              <BarChart data={overview?.patientOutcomes || []} layout="vertical">
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11 }} />
                <YAxis type="category" dataKey="name" width={100} tick={{ fontSize: 11 }} />
                <Tooltip />
                <Bar dataKey="value" name="Cases" fill="#0d9488" radius={[0, 6, 6, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>

      {/* Custom Reports (HMS-5.3) */}
      <div className="card">
        <div className="row-between" style={{ flexWrap: 'wrap', marginBottom: 14 }}>
          <div>
            <h3 className="card-title">{report?.title || 'Custom Report'}</h3>
            <p className="muted">Filtered from {formatDate(filters.start)} to {formatDate(filters.end)}</p>
          </div>
          <div className="tabs no-print" style={{ marginBottom: 0 }}>
            {[
              { id: 'STAFF_PERFORMANCE', label: 'Staff Performance' },
              { id: 'RESOURCE_UTILIZATION', label: 'Resource Utilization' },
              { id: 'PATIENT_OUTCOMES', label: 'Patient Outcomes' },
            ].map((t) => (
              <button key={t.id} className={`tab-btn ${reportType === t.id ? 'active' : ''}`} onClick={() => setReportType(t.id)}>
                {t.label}
              </button>
            ))}
          </div>
        </div>

        {!report || report.rows.length === 0 ? (
          <div className="empty">No data matching the selected filters.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>{report.columns.map((c) => <th key={c}>{c}</th>)}</tr>
              </thead>
              <tbody>
                {report.rows.map((r, i) => (
                  <tr key={i}>
                    {report.columns.map((c) => <td key={c}>{r[c]}</td>)}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}

import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Activity, ShieldCheck, CalendarDays, MessageSquare, BarChart3 } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { getErrMsg } from '../api/client';

const DEMO_ACCOUNTS = [
  { label: 'Admin', email: 'admin@hms.local' },
  { label: 'Doctor (Cardio)', email: 'dr.sharma@hms.local' },
  { label: 'Patient (Arjun)', email: 'patient.arjun@hms.local' },
  { label: 'Pharmacist', email: 'pharmacist@hms.local' },
  { label: 'Lab Technician', email: 'labtech@hms.local' },
  { label: 'Receptionist', email: 'reception@hms.local' },
];

export default function LoginPage() {
  const { login, register } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const [mode, setMode] = useState('login');
  const [busy, setBusy] = useState(false);

  const [email, setEmail] = useState('admin@hms.local');
  const [password, setPassword] = useState('Password@123');
  const [reg, setReg] = useState({
    fullName: '',
    email: '',
    password: '',
    phone: '',
    dateOfBirth: '',
    gender: 'MALE',
    bloodGroup: 'O+',
    address: '',
    emergencyContactName: '',
    emergencyContactPhone: '',
  });

  const handleLogin = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await login(email, password);
      toast.success('Welcome back to MedCore HMS!');
      navigate('/');
    } catch (err) {
      toast.error(getErrMsg(err, 'Invalid credentials.'));
    } finally {
      setBusy(false);
    }
  };

  const handleRegister = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await register({ ...reg, dateOfBirth: reg.dateOfBirth || null });
      toast.success('Account created! Welcome to MedCore HMS.');
      navigate('/');
    } catch (err) {
      toast.error(getErrMsg(err, 'Could not complete registration.'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth-page">
      <section className="auth-hero">
        <div>
          <div className="row" style={{ gap: 12, marginBottom: 42 }}>
            <div className="brand-mark" style={{ width: 44, height: 44 }}>
              <Activity size={24} strokeWidth={2.5} />
            </div>
            <div>
              <div style={{ fontSize: '1.25rem', fontWeight: 800, fontFamily: 'Plus Jakarta Sans, sans-serif' }}>MedCore HMS</div>
              <div style={{ fontSize: '0.8rem', color: '#99f6e4' }}>Hospital Management System</div>
            </div>
          </div>

          <h1 style={{ fontSize: '2.35rem', fontWeight: 800, color: '#fff', lineHeight: 1.15, maxWidth: 480 }}>
            Unified care operations, built clean &amp; fast.
          </h1>
          <p style={{ marginTop: 16, fontSize: '1rem', color: '#cbd5e1', maxWidth: 460 }}>
            All 8 hospital modules — RBAC, EHR, Scheduling, Billing &amp; Gateway, Analytics, FEFO Pharmacy, Lab Integration, and Real-Time Chat — powered by React, Spring Boot, and MySQL.
          </p>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 14, marginTop: 38, maxWidth: 480 }}>
            {[
              { icon: ShieldCheck, title: 'Role-Based Security', sub: 'JWT + granular RBAC matrix' },
              { icon: CalendarDays, title: 'Zero Double-Booking', sub: 'Transactional slot locking' },
              { icon: BarChart3, title: 'Live BI & Reports', sub: 'Revenue, staff & outcomes' },
              { icon: MessageSquare, title: 'Real-Time Chat', sub: 'Direct WebSocket messaging' },
            ].map((f) => (
              <div key={f.title} style={{ background: 'rgba(255,255,255,0.08)', border: '1px solid rgba(255,255,255,0.12)', borderRadius: 12, padding: 14 }}>
                <f.icon size={19} color="#5eead4" />
                <div style={{ fontWeight: 700, fontSize: '0.88rem', marginTop: 8 }}>{f.title}</div>
                <div style={{ fontSize: '0.76rem', color: '#cbd5e1', marginTop: 2 }}>{f.sub}</div>
              </div>
            ))}
          </div>
        </div>

        <div style={{ fontSize: '0.78rem', color: '#94a3b8', zIndex: 1 }}>
          Modular Monolith • React JS + Spring Boot + MySQL • No Kafka Required
        </div>
      </section>

      <section className="auth-panel">
        <div className="auth-card">
          <div className="tabs" style={{ width: '100%', display: 'grid', gridTemplateColumns: '1fr 1fr' }}>
            <button className={`tab-btn ${mode === 'login' ? 'active' : ''}`} onClick={() => setMode('login')}>
              Sign In
            </button>
            <button className={`tab-btn ${mode === 'register' ? 'active' : ''}`} onClick={() => setMode('register')}>
              Patient Sign Up
            </button>
          </div>

          {mode === 'login' ? (
            <>
              <h2 style={{ fontSize: '1.35rem', fontWeight: 800, marginBottom: 4 }}>Sign in to your portal</h2>
              <p className="muted" style={{ marginBottom: 18 }}>Enter your hospital credentials to continue.</p>

              <form onSubmit={handleLogin} style={{ display: 'flex', flexDirection: 'column', gap: 13 }}>
                <div className="field">
                  <label>Email address</label>
                  <input className="input" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
                </div>
                <div className="field">
                  <label>Password</label>
                  <input className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required />
                </div>
                <button className="btn btn-primary" type="submit" disabled={busy} style={{ marginTop: 4, padding: '11px 16px' }}>
                  {busy ? 'Signing in...' : 'Sign In'}
                </button>
              </form>

              <div style={{ marginTop: 22, paddingTop: 16, borderTop: '1px solid var(--border)' }}>
                <div style={{ fontSize: '0.74rem', fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.05em', color: 'var(--text-muted)' }}>
                  Quick Demo Accounts (password: <span className="mono">Password@123</span>)
                </div>
                <div className="demo-grid">
                  {DEMO_ACCOUNTS.map((acc) => (
                    <button
                      key={acc.email}
                      type="button"
                      className="demo-pill"
                      onClick={() => { setEmail(acc.email); setPassword('Password@123'); }}
                    >
                      {acc.label}
                    </button>
                  ))}
                </div>
              </div>
            </>
          ) : (
            <form onSubmit={handleRegister} style={{ display: 'flex', flexDirection: 'column', gap: 11 }}>
              <h2 style={{ fontSize: '1.3rem', fontWeight: 800 }}>Create Patient Account</h2>
              <p className="muted" style={{ marginBottom: 4 }}>An MRN will be generated automatically.</p>
              <div className="form-grid">
                <div className="field full">
                  <label>Full Name *</label>
                  <input className="input" value={reg.fullName} onChange={(e) => setReg({ ...reg, fullName: e.target.value })} required />
                </div>
                <div className="field">
                  <label>Email *</label>
                  <input className="input" type="email" value={reg.email} onChange={(e) => setReg({ ...reg, email: e.target.value })} required />
                </div>
                <div className="field">
                  <label>Phone</label>
                  <input className="input" value={reg.phone} onChange={(e) => setReg({ ...reg, phone: e.target.value })} />
                </div>
                <div className="field">
                  <label>Password * (min 6)</label>
                  <input className="input" type="password" value={reg.password} onChange={(e) => setReg({ ...reg, password: e.target.value })} required minLength={6} />
                </div>
                <div className="field">
                  <label>Date of Birth</label>
                  <input className="input" type="date" value={reg.dateOfBirth} onChange={(e) => setReg({ ...reg, dateOfBirth: e.target.value })} />
                </div>
                <div className="field">
                  <label>Gender</label>
                  <select className="select" value={reg.gender} onChange={(e) => setReg({ ...reg, gender: e.target.value })}>
                    <option value="MALE">Male</option>
                    <option value="FEMALE">Female</option>
                    <option value="OTHER">Other</option>
                  </select>
                </div>
                <div className="field">
                  <label>Blood Group</label>
                  <select className="select" value={reg.bloodGroup} onChange={(e) => setReg({ ...reg, bloodGroup: e.target.value })}>
                    {['A+','A-','B+','B-','AB+','AB-','O+','O-'].map((g) => <option key={g}>{g}</option>)}
                  </select>
                </div>
                <div className="field">
                  <label>Emergency Contact</label>
                  <input className="input" value={reg.emergencyContactName} onChange={(e) => setReg({ ...reg, emergencyContactName: e.target.value })} />
                </div>
                <div className="field">
                  <label>Emergency Phone</label>
                  <input className="input" value={reg.emergencyContactPhone} onChange={(e) => setReg({ ...reg, emergencyContactPhone: e.target.value })} />
                </div>
              </div>
              <button className="btn btn-primary" type="submit" disabled={busy} style={{ marginTop: 6, padding: '11px 16px' }}>
                {busy ? 'Creating Account...' : 'Register as Patient'}
              </button>
            </form>
          )}
        </div>
      </section>
    </div>
  );
}

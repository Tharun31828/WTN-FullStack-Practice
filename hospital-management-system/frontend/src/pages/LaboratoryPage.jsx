import React, { useEffect, useState, useCallback } from 'react';
import { Download, Plus, Upload } from 'lucide-react';
import { api, downloadAuthenticated, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { Modal, StatusBadge, formatCurrency, formatDateTime } from '../components/ui';

export default function LaboratoryPage() {
  const { hasRole, isPatientOnly } = useAuth();
  const toast = useToast();
  const canProcess = hasRole('ADMIN', 'LAB_TECH', 'DOCTOR');
  const canOrder = hasRole('ADMIN', 'DOCTOR', 'NURSE', 'LAB_TECH', 'RECEPTIONIST');

  const [tab, setTab] = useState('orders');
  const [tests, setTests] = useState([]);
  const [orders, setOrders] = useState([]);
  const [patients, setPatients] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');

  const [showOrderModal, setShowOrderModal] = useState(false);
  const [uploadTarget, setUploadTarget] = useState(null);

  const loadAll = useCallback(async () => {
    try {
      const [tRes, oRes] = await Promise.all([
        api.get('/lab/tests'),
        api.get('/lab/orders', { params: statusFilter ? { status: statusFilter } : {} }),
      ]);
      setTests(tRes.data);
      setOrders(oRes.data);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, [statusFilter]);

  useEffect(() => {
    loadAll();
    if (canOrder) {
      api.get('/patients?size=100').then((r) => setPatients(r.data.content || [])).catch(() => {});
    }
  }, [loadAll, canOrder]);

  const advanceStatus = async (order, nextStatus) => {
    try {
      await api.patch(`/lab/orders/${order.id}`, { status: nextStatus });
      toast.success(`${order.orderNo} updated to ${nextStatus}.`);
      loadAll();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{isPatientOnly ? 'My Lab Tests & Reports' : 'Laboratory Management'}</h1>
          <p>Track diagnostic requests, payments, results, and upload verified PDF reports directly to patient EHR.</p>
        </div>
        {canOrder && (
          <button className="btn btn-primary" onClick={() => setShowOrderModal(true)}>
            <Plus size={16} /> Request Lab Test
          </button>
        )}
      </div>

      <div className="row-between" style={{ flexWrap: 'wrap', marginBottom: 8 }}>
        <div className="tabs">
          <button className={`tab-btn ${tab === 'orders' ? 'active' : ''}`} onClick={() => setTab('orders')}>Lab Orders ({orders.length})</button>
          <button className={`tab-btn ${tab === 'catalog' ? 'active' : ''}`} onClick={() => setTab('catalog')}>Test Catalog ({tests.length})</button>
        </div>
        {tab === 'orders' && (
          <select className="select" style={{ width: 190 }} value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">All Statuses</option>
            {['REQUESTED', 'SAMPLE_COLLECTED', 'PROCESSING', 'COMPLETED', 'VERIFIED'].map((s) => (
              <option key={s} value={s}>{s.replaceAll('_', ' ')}</option>
            ))}
          </select>
        )}
      </div>

      {tab === 'orders' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Order #</th><th>Patient</th><th>Test</th><th>Fee / Pay</th><th>Result</th><th>Status</th><th>Actions</th></tr>
              </thead>
              <tbody>
                {orders.map((o) => (
                  <tr key={o.id}>
                    <td className="mono" style={{ fontWeight: 700 }}>{o.orderNo}<div className="muted">{formatDateTime(o.requestedAt)}</div></td>
                    <td><strong>{o.patientName}</strong><div className="muted mono">{o.patientMrn}</div></td>
                    <td><strong>{o.testName}</strong><div className="muted">{o.testCode} • {o.referenceRange}</div></td>
                    <td>{formatCurrency(o.fee)}<div style={{ marginTop: 3 }}><StatusBadge value={o.paymentStatus} /></div></td>
                    <td>
                      {o.resultValue ? (
                        <div>
                          <span style={{ fontWeight: 600, color: o.abnormalFlag ? 'var(--danger)' : 'inherit' }}>
                            {o.resultValue} {o.abnormalFlag && <span className="badge badge-danger">ABNORMAL</span>}
                          </span>
                          {o.resultNotes && <div className="muted">{o.resultNotes}</div>}
                        </div>
                      ) : <span className="muted">Pending</span>}
                    </td>
                    <td><StatusBadge value={o.status} /></td>
                    <td>
                      <div className="row" style={{ flexWrap: 'wrap', gap: 6 }}>
                        {o.resultDocumentId && (
                          <button className="btn btn-secondary btn-sm" onClick={() => downloadAuthenticated(`/documents/${o.resultDocumentId}/download`, `${o.orderNo}-report.pdf`).catch((err) => toast.error(getErrMsg(err)))}>
                            <Download size={13} /> Report
                          </button>
                        )}
                        {canProcess && o.status === 'REQUESTED' && (
                          <button className="btn btn-secondary btn-sm" onClick={() => advanceStatus(o, 'SAMPLE_COLLECTED')}>Collect Sample</button>
                        )}
                        {canProcess && o.status === 'SAMPLE_COLLECTED' && (
                          <button className="btn btn-secondary btn-sm" onClick={() => advanceStatus(o, 'PROCESSING')}>Start Processing</button>
                        )}
                        {canProcess && o.status !== 'VERIFIED' && (
                          <button className="btn btn-primary btn-sm" onClick={() => setUploadTarget(o)}>
                            <Upload size={13} /> Upload Result
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
                {orders.length === 0 && <tr><td colSpan={7} className="empty">No lab orders found.</td></tr>}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'catalog' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Code</th><th>Test Name</th><th>Category</th><th>Sample</th><th>Reference Range</th><th>TAT (hrs)</th><th>Price</th></tr></thead>
              <tbody>
                {tests.map((t) => (
                  <tr key={t.id}>
                    <td className="mono" style={{ fontWeight: 700 }}>{t.code}</td>
                    <td style={{ fontWeight: 600 }}>{t.name}</td>
                    <td><span className="badge badge-info">{t.category}</span></td>
                    <td>{t.sampleType}</td>
                    <td className="muted">{t.referenceRange}</td>
                    <td>{t.turnaroundHours}h</td>
                    <td style={{ fontWeight: 700 }}>{formatCurrency(t.price)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {showOrderModal && (
        <NewLabOrderModal patients={patients} tests={tests} onClose={() => setShowOrderModal(false)} onSaved={() => { setShowOrderModal(false); loadAll(); }} />
      )}
      {uploadTarget && (
        <UploadLabReportModal order={uploadTarget} onClose={() => setUploadTarget(null)} onSaved={() => { setUploadTarget(null); loadAll(); }} />
      )}
    </div>
  );
}

function NewLabOrderModal({ patients, tests, onClose, onSaved }) {
  const toast = useToast();
  const [patientId, setPatientId] = useState(patients[0]?.id || '');
  const [testId, setTestId] = useState(tests[0]?.id || '');
  const submit = async () => {
    try {
      await api.post('/lab/orders', { patientId, testId });
      toast.success('Lab test ordered & auto-billed to patient invoice.');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };
  return (
    <Modal title="Request Diagnostic Lab Test" onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>Create Lab Order</button></>}>
      <div className="field" style={{ marginBottom: 14 }}>
        <label>Patient *</label>
        <select className="select" value={patientId} onChange={(e) => setPatientId(e.target.value)}>
          {patients.map((p) => <option key={p.id} value={p.id}>{p.fullName} ({p.mrn})</option>)}
        </select>
      </div>
      <div className="field">
        <label>Diagnostic Test *</label>
        <select className="select" value={testId} onChange={(e) => setTestId(e.target.value)}>
          {tests.map((t) => <option key={t.id} value={t.id}>{t.name} ({t.code}) — {formatCurrency(t.price)}</option>)}
        </select>
      </div>
    </Modal>
  );
}

function UploadLabReportModal({ order, onClose, onSaved }) {
  const toast = useToast();
  const [file, setFile] = useState(null);
  const [resultValue, setResultValue] = useState(order.resultValue || '');
  const [resultNotes, setResultNotes] = useState(order.resultNotes || '');
  const [abnormalFlag, setAbnormalFlag] = useState(order.abnormalFlag || false);
  const [markVerified, setMarkVerified] = useState(true);

  const submit = async () => {
    if (!file) return toast.error('Please choose a PDF or image report file.');
    const fd = new FormData();
    fd.append('file', file);
    fd.append('resultValue', resultValue);
    fd.append('resultNotes', resultNotes);
    fd.append('abnormalFlag', String(abnormalFlag));
    fd.append('markVerified', String(markVerified));
    try {
      await api.post(`/lab/orders/${order.id}/report`, fd, { headers: { 'Content-Type': 'multipart/form-data' } });
      toast.success('Report uploaded directly to patient EHR & patient notified!');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <Modal title={`Upload Result — ${order.orderNo}`} onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>Upload &amp; Attach to EHR</button></>}>
      <div className="alert-banner alert-info">
        This file is stored securely and attached directly to <strong>{order.patientName}'s</strong> medical records ({order.patientMrn}).
      </div>
      <div className="field" style={{ marginBottom: 12 }}>
        <label>Result Value (ref: {order.referenceRange})</label>
        <input className="input" value={resultValue} onChange={(e) => setResultValue(e.target.value)} placeholder="e.g. 5.2 %" />
      </div>
      <div className="field" style={{ marginBottom: 12 }}>
        <label>Interpretation Notes</label>
        <textarea className="textarea" value={resultNotes} onChange={(e) => setResultNotes(e.target.value)} />
      </div>
      <div className="field" style={{ marginBottom: 12 }}>
        <label>Report File (PDF / Image) *</label>
        <input className="input" type="file" accept=".pdf,.png,.jpg,.jpeg,.webp,.txt" onChange={(e) => setFile(e.target.files?.[0] || null)} />
      </div>
      <div className="row" style={{ gap: 20 }}>
        <label className="row" style={{ fontSize: '0.85rem', cursor: 'pointer' }}>
          <input type="checkbox" checked={abnormalFlag} onChange={(e) => setAbnormalFlag(e.target.checked)} /> Flag as Abnormal
        </label>
        <label className="row" style={{ fontSize: '0.85rem', cursor: 'pointer' }}>
          <input type="checkbox" checked={markVerified} onChange={(e) => setMarkVerified(e.target.checked)} /> Verify &amp; Notify Patient
        </label>
      </div>
    </Modal>
  );
}

import React, { useEffect, useState, useCallback } from 'react';
import { CreditCard, Plus, Printer, ShieldCheck, Trash2 } from 'lucide-react';
import { api, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { Modal, StatusBadge, formatCurrency, formatDate, formatDateTime } from '../components/ui';

export default function BillingPage() {
  const { hasRole, isPatientOnly } = useAuth();
  const toast = useToast();
  const canCreate = hasRole('ADMIN', 'RECEPTIONIST', 'DOCTOR');
  const canManualPay = hasRole('ADMIN', 'RECEPTIONIST');

  const [tab, setTab] = useState('invoices');
  const [invoices, setInvoices] = useState([]);
  const [payments, setPayments] = useState([]);
  const [patients, setPatients] = useState([]);
  const [gatewayMode, setGatewayMode] = useState('SIMULATED');

  const [selectedInv, setSelectedInv] = useState(null);
  const [payTarget, setPayTarget] = useState(null);
  const [showCreate, setShowCreate] = useState(false);

  const loadAll = useCallback(async () => {
    try {
      const [inv, pay, cfg] = await Promise.all([
        api.get('/billing/invoices'),
        api.get('/billing/payments'),
        api.get('/billing/config'),
      ]);
      setInvoices(inv.data);
      setPayments(pay.data);
      setGatewayMode(cfg.data.gatewayMode || 'SIMULATED');
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, []);

  useEffect(() => {
    loadAll();
    if (canCreate) {
      api.get('/patients?size=100').then((r) => setPatients(r.data.content || [])).catch(() => {});
    }
  }, [loadAll, canCreate]);

  const totalDues = invoices.reduce((s, i) => s + Number(i.dueAmount || 0), 0);
  const totalPaid = invoices.reduce((s, i) => s + Number(i.paidAmount || 0), 0);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{isPatientOnly ? 'Bills & Online Payments' : 'Billing, Invoicing & Payments'}</h1>
          <p>Itemized bills, third-party payment gateway integration ({gatewayMode} mode), dues &amp; payment history.</p>
        </div>
        {canCreate && (
          <button className="btn btn-primary" onClick={() => setShowCreate(true)}>
            <Plus size={16} /> Generate Invoice
          </button>
        )}
      </div>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div><div className="kpi-label">Total Collected</div><div className="kpi-value" style={{ color: 'var(--success)' }}>{formatCurrency(totalPaid)}</div></div>
        </div>
        <div className="kpi-card">
          <div><div className="kpi-label">Outstanding Dues</div><div className="kpi-value" style={{ color: 'var(--danger)' }}>{formatCurrency(totalDues)}</div></div>
        </div>
        <div className="kpi-card">
          <div><div className="kpi-label">Gateway Mode</div><div className="kpi-value" style={{ fontSize: '1.2rem' }}>{gatewayMode}</div><div className="kpi-sub">HMAC-SHA256 verified</div></div>
        </div>
      </div>

      <div className="tabs">
        <button className={`tab-btn ${tab === 'invoices' ? 'active' : ''}`} onClick={() => setTab('invoices')}>Invoices ({invoices.length})</button>
        <button className={`tab-btn ${tab === 'payments' ? 'active' : ''}`} onClick={() => setTab('payments')}>Payment History ({payments.length})</button>
      </div>

      {tab === 'invoices' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Invoice #</th><th>Patient</th><th>Issued</th><th>Total</th><th>Paid</th><th>Due</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {invoices.map((inv) => (
                  <tr key={inv.id}>
                    <td className="mono" style={{ fontWeight: 700 }}>{inv.invoiceNo}</td>
                    <td><strong>{inv.patientName}</strong><div className="muted mono">{inv.patientMrn}</div></td>
                    <td>{formatDate(inv.issueDate)}</td>
                    <td style={{ fontWeight: 700 }}>{formatCurrency(inv.totalAmount)}</td>
                    <td style={{ color: 'var(--success)' }}>{formatCurrency(inv.paidAmount)}</td>
                    <td style={{ fontWeight: 700, color: Number(inv.dueAmount) > 0 ? 'var(--danger)' : 'var(--text-muted)' }}>{formatCurrency(inv.dueAmount)}</td>
                    <td><StatusBadge value={inv.status} /></td>
                    <td>
                      <div className="row" style={{ gap: 6 }}>
                        <button className="btn btn-secondary btn-sm" onClick={() => setSelectedInv(inv)}>View / Print</button>
                        {Number(inv.dueAmount) > 0 && (
                          <button className="btn btn-primary btn-sm" onClick={() => setPayTarget(inv)}>
                            <CreditCard size={13} /> Pay
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
                {invoices.length === 0 && <tr><td colSpan={8} className="empty">No invoices found.</td></tr>}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'payments' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Date</th><th>Invoice #</th><th>Patient</th><th>Method</th><th>Provider</th><th>Reference</th><th>Amount</th><th>Status</th></tr></thead>
              <tbody>
                {payments.map((p) => (
                  <tr key={p.id}>
                    <td>{formatDateTime(p.paidAt)}</td>
                    <td className="mono" style={{ fontWeight: 700 }}>{p.invoiceNo}</td>
                    <td>{p.patientName}</td>
                    <td><span className="badge badge-info">{p.method}</span></td>
                    <td>{p.gatewayProvider || 'MANUAL'}</td>
                    <td className="mono">{p.gatewayRef}</td>
                    <td style={{ fontWeight: 700 }}>{formatCurrency(p.amount)}</td>
                    <td><StatusBadge value={p.status} /></td>
                  </tr>
                ))}
                {payments.length === 0 && <tr><td colSpan={8} className="empty">No payments recorded yet.</td></tr>}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {selectedInv && (
        <Modal
          title={`Invoice ${selectedInv.invoiceNo}`}
          size="lg"
          onClose={() => setSelectedInv(null)}
          footer={
            <>
              <button className="btn btn-secondary no-print" onClick={() => window.print()}><Printer size={14} /> Print Invoice</button>
              <button className="btn btn-primary no-print" onClick={() => setSelectedInv(null)}>Close</button>
            </>
          }
        >
          <div className="row-between" style={{ marginBottom: 18 }}>
            <div>
              <h2 style={{ fontSize: '1.25rem' }}>MedCore Hospital</h2>
              <div className="muted">Invoice Date: {formatDate(selectedInv.issueDate)} • Due: {formatDate(selectedInv.dueDate)}</div>
            </div>
            <div style={{ textAlign: 'right' }}>
              <div style={{ fontWeight: 700 }}>{selectedInv.patientName}</div>
              <div className="muted mono">{selectedInv.patientMrn}</div>
              <div style={{ marginTop: 4 }}><StatusBadge value={selectedInv.status} /></div>
            </div>
          </div>
          <table>
            <thead><tr><th>Type</th><th>Description</th><th>Qty</th><th>Unit Price</th><th>Amount</th></tr></thead>
            <tbody>
              {selectedInv.items.map((it) => (
                <tr key={it.id}>
                  <td><span className="badge badge-neutral">{it.itemType}</span></td>
                  <td>{it.description}</td>
                  <td>{it.quantity}</td>
                  <td>{formatCurrency(it.unitPrice)}</td>
                  <td style={{ fontWeight: 600 }}>{formatCurrency(it.amount)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div style={{ marginTop: 16, marginLeft: 'auto', maxWidth: 300, display: 'flex', flexDirection: 'column', gap: 5, fontSize: '0.9rem' }}>
            <div className="row-between"><span className="muted">Subtotal</span><span>{formatCurrency(selectedInv.subtotal)}</span></div>
            <div className="row-between"><span className="muted">Discount</span><span>− {formatCurrency(selectedInv.discountAmount)}</span></div>
            <div className="row-between"><span className="muted">Tax / GST ({selectedInv.taxRatePercent}%)</span><span>{formatCurrency(selectedInv.taxAmount)}</span></div>
            <div className="row-between" style={{ borderTop: '1px solid var(--border)', paddingTop: 6, fontWeight: 800, fontSize: '1rem' }}>
              <span>Total</span><span>{formatCurrency(selectedInv.totalAmount)}</span>
            </div>
            <div className="row-between"><span className="muted">Paid</span><span style={{ color: 'var(--success)' }}>{formatCurrency(selectedInv.paidAmount)}</span></div>
            <div className="row-between" style={{ fontWeight: 700, color: 'var(--danger)' }}><span>Balance Due</span><span>{formatCurrency(selectedInv.dueAmount)}</span></div>
          </div>
        </Modal>
      )}

      {payTarget && (
        <PaymentModal
          invoice={payTarget}
          canManualPay={canManualPay}
          gatewayMode={gatewayMode}
          onClose={() => setPayTarget(null)}
          onPaid={() => { setPayTarget(null); loadAll(); }}
        />
      )}

      {showCreate && (
        <CreateInvoiceModal
          patients={patients}
          onClose={() => setShowCreate(false)}
          onSaved={() => { setShowCreate(false); loadAll(); }}
        />
      )}
    </div>
  );
}

function PaymentModal({ invoice, canManualPay, gatewayMode, onClose, onPaid }) {
  const toast = useToast();
  const [mode, setMode] = useState('gateway');
  const [amount, setAmount] = useState(String(invoice.dueAmount));
  const [method, setMethod] = useState('UPI');
  const [busy, setBusy] = useState(false);

  const payGateway = async () => {
    setBusy(true);
    try {
      const amt = Number(amount);
      const { data: order } = await api.post(`/billing/invoices/${invoice.id}/gateway-order`, { amount: amt });
      if (order.gatewayProvider === 'SIMULATED') {
        await api.post(`/billing/invoices/${invoice.id}/gateway-sandbox-pay`, {
          gatewayOrderId: order.gatewayOrderId,
          amount: amt,
        });
        toast.success(`Payment of ${formatCurrency(amt)} verified via Sandbox Gateway!`);
        onPaid();
      } else {
        toast.info(`Razorpay order ${order.gatewayOrderId} created. Complete via Checkout SDK.`);
      }
    } catch (err) {
      toast.error(getErrMsg(err));
    } finally {
      setBusy(false);
    }
  };

  const payManual = async () => {
    setBusy(true);
    try {
      await api.post(`/billing/invoices/${invoice.id}/payments`, {
        amount: Number(amount), method, notes: 'Front desk collection',
      });
      toast.success('Manual payment recorded.');
      onPaid();
    } catch (err) {
      toast.error(getErrMsg(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      title={`Pay ${invoice.invoiceNo} — Due ${formatCurrency(invoice.dueAmount)}`}
      size="sm"
      onClose={onClose}
      footer={
        <>
          <button className="btn btn-secondary" onClick={onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={busy} onClick={mode === 'gateway' ? payGateway : payManual}>
            {busy ? 'Processing...' : mode === 'gateway' ? `Pay ${formatCurrency(amount)} Online` : 'Record Payment'}
          </button>
        </>
      }
    >
      {canManualPay && (
        <div className="tabs" style={{ width: '100%', display: 'grid', gridTemplateColumns: '1fr 1fr' }}>
          <button className={`tab-btn ${mode === 'gateway' ? 'active' : ''}`} onClick={() => setMode('gateway')}>Payment Gateway</button>
          <button className={`tab-btn ${mode === 'manual' ? 'active' : ''}`} onClick={() => setMode('manual')}>Front Desk</button>
        </div>
      )}

      <div className="field" style={{ marginBottom: 12 }}>
        <label>Amount to Pay (INR)</label>
        <input className="input" type="number" step="0.01" min="1" max={invoice.dueAmount} value={amount} onChange={(e) => setAmount(e.target.value)} />
      </div>

      {mode === 'gateway' ? (
        <div className="alert-banner alert-success" style={{ marginBottom: 0 }}>
          <ShieldCheck size={18} style={{ flexShrink: 0 }} />
          <div>
            <strong>{gatewayMode} Gateway Checkout</strong> — Creates a gateway order and verifies the transaction with HMAC-SHA256 signature verification &amp; idempotent webhook protection.
          </div>
        </div>
      ) : (
        <div className="field">
          <label>Payment Method</label>
          <select className="select" value={method} onChange={(e) => setMethod(e.target.value)}>
            <option>UPI</option>
            <option>CASH</option>
            <option>CARD</option>
            <option>INSURANCE</option>
          </select>
        </div>
      )}
    </Modal>
  );
}

function CreateInvoiceModal({ patients, onClose, onSaved }) {
  const toast = useToast();
  const [patientId, setPatientId] = useState(patients[0]?.id || '');
  const [discountAmount, setDiscountAmount] = useState('0');
  const [items, setItems] = useState([{ itemType: 'CONSULTATION', description: 'Specialist Consultation', quantity: 1, unitPrice: '700' }]);

  const submit = async () => {
    try {
      await api.post('/billing/invoices', {
        patientId,
        discountAmount: Number(discountAmount || 0),
        items: items.map((i) => ({ ...i, quantity: Number(i.quantity), unitPrice: Number(i.unitPrice) })),
      });
      toast.success('Invoice generated & patient notified!');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <Modal title="Generate Itemized Invoice" size="lg" onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>Create Invoice</button></>}>
      <div className="form-grid" style={{ marginBottom: 14 }}>
        <div className="field">
          <label>Patient *</label>
          <select className="select" value={patientId} onChange={(e) => setPatientId(e.target.value)}>
            {patients.map((p) => <option key={p.id} value={p.id}>{p.fullName} ({p.mrn})</option>)}
          </select>
        </div>
        <div className="field">
          <label>Discount (INR)</label>
          <input className="input" type="number" min="0" value={discountAmount} onChange={(e) => setDiscountAmount(e.target.value)} />
        </div>
      </div>

      {items.map((it, idx) => (
        <div key={idx} className="row" style={{ gap: 8, marginBottom: 8 }}>
          <select className="select" style={{ width: 150 }} value={it.itemType} onChange={(e) => setItems((p) => p.map((x, i) => i === idx ? { ...x, itemType: e.target.value } : x))}>
            <option>CONSULTATION</option><option>TREATMENT</option><option>LAB_TEST</option><option>PRESCRIPTION</option><option>ROOM</option>
          </select>
          <input className="input" style={{ flex: 2 }} placeholder="Description" value={it.description} onChange={(e) => setItems((p) => p.map((x, i) => i === idx ? { ...x, description: e.target.value } : x))} />
          <input className="input" style={{ width: 70 }} type="number" min={1} value={it.quantity} onChange={(e) => setItems((p) => p.map((x, i) => i === idx ? { ...x, quantity: e.target.value } : x))} />
          <input className="input" style={{ width: 110 }} type="number" min={0} value={it.unitPrice} onChange={(e) => setItems((p) => p.map((x, i) => i === idx ? { ...x, unitPrice: e.target.value } : x))} />
          {items.length > 1 && (
            <button className="btn btn-ghost btn-sm" onClick={() => setItems((p) => p.filter((_, i) => i !== idx))}><Trash2 size={14} /></button>
          )}
        </div>
      ))}
      <button className="btn btn-secondary btn-sm" onClick={() => setItems([...items, { itemType: 'TREATMENT', description: '', quantity: 1, unitPrice: '500' }])}>
        + Add Line Item
      </button>
    </Modal>
  );
}

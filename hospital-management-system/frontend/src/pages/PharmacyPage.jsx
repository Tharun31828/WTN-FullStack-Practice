import React, { useEffect, useState, useCallback } from 'react';
import { AlertTriangle, PackagePlus, Pill, Plus } from 'lucide-react';
import { api, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { Modal, StatusBadge, formatCurrency, formatDate, formatDateTime } from '../components/ui';

export default function PharmacyPage() {
  const { hasRole } = useAuth();
  const toast = useToast();
  const canWrite = hasRole('ADMIN', 'PHARMACIST');

  const [tab, setTab] = useState('inventory');
  const [items, setItems] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [prescriptions, setPrescriptions] = useState([]);
  const [orders, setOrders] = useState([]);
  const [movements, setMovements] = useState([]);

  const [showNewItem, setShowNewItem] = useState(false);
  const [batchTarget, setBatchTarget] = useState(null);

  const loadAll = useCallback(async () => {
    try {
      const [it, al, rx, or] = await Promise.all([
        api.get('/pharmacy/items'),
        api.get('/pharmacy/alerts'),
        api.get('/prescriptions'),
        api.get('/pharmacy/orders'),
      ]);
      setItems(it.data);
      setAlerts(al.data);
      setPrescriptions(rx.data);
      setOrders(or.data);
      if (canWrite) {
        api.get('/pharmacy/movements').then((r) => setMovements(r.data)).catch(() => {});
      }
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, [canWrite]);

  useEffect(() => { loadAll(); }, [loadAll]);

  const dispenseRx = async (rxId) => {
    try {
      const { data } = await api.post(`/pharmacy/prescriptions/${rxId}/dispense`);
      toast.success(`Dispensed ${data.orderNo} using FEFO batches & posted to billing!`);
      loadAll();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Pharmacy &amp; Inventory Management</h1>
          <p>FEFO batch tracking, low-stock &amp; expiry alerts, prescription dispensing, and stock ledger.</p>
        </div>
        {canWrite && (
          <button className="btn btn-primary" onClick={() => setShowNewItem(true)}>
            <Plus size={16} /> Add Medicine / Equipment
          </button>
        )}
      </div>

      {alerts.length > 0 && (
        <div className="alert-banner alert-warning" style={{ flexDirection: 'column', gap: 6 }}>
          <div className="row">
            <AlertTriangle size={17} />
            <strong>{alerts.length} Active Stock &amp; Expiry Alert(s)</strong>
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 2 }}>
            {alerts.slice(0, 6).map((a, i) => (
              <span key={i} className={`badge ${a.severity === 'CRITICAL' ? 'badge-danger' : 'badge-warning'}`}>
                {a.type}: {a.itemName} {a.batchNumber ? `(${a.batchNumber})` : `(${a.quantity})`}
              </span>
            ))}
          </div>
        </div>
      )}

      <div className="tabs">
        <button className={`tab-btn ${tab === 'inventory' ? 'active' : ''}`} onClick={() => setTab('inventory')}>Inventory ({items.length})</button>
        <button className={`tab-btn ${tab === 'rx' ? 'active' : ''}`} onClick={() => setTab('rx')}>Prescriptions Queue ({prescriptions.filter((p) => p.status === 'ACTIVE').length})</button>
        <button className={`tab-btn ${tab === 'orders' ? 'active' : ''}`} onClick={() => setTab('orders')}>Dispensed Orders ({orders.length})</button>
        {canWrite && <button className={`tab-btn ${tab === 'ledger' ? 'active' : ''}`} onClick={() => setTab('ledger')}>Stock Ledger</button>}
      </div>

      {tab === 'inventory' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>SKU</th><th>Item</th><th>Category</th><th>Usable Stock</th><th>Reorder</th><th>Unit Price</th><th>Nearest Expiry</th><th>Status</th><th>Action</th></tr>
              </thead>
              <tbody>
                {items.map((it) => (
                  <tr key={it.id}>
                    <td className="mono">{it.sku}</td>
                    <td><strong>{it.name}</strong><div className="muted">{it.batches.length} batch(es)</div></td>
                    <td><span className="badge badge-neutral">{it.category}</span></td>
                    <td style={{ fontWeight: 700 }}>{it.usableStock} <span className="muted">{it.unit}</span></td>
                    <td>{it.reorderLevel}</td>
                    <td>{formatCurrency(it.unitPrice)}</td>
                    <td>{formatDate(it.nearestExpiryDate)}</td>
                    <td>
                      {it.lowStock ? <StatusBadge value="LOW_STOCK" /> : it.hasExpiringBatch ? <StatusBadge value="EXPIRING_SOON" /> : <StatusBadge value="ACTIVE" />}
                    </td>
                    <td>
                      {canWrite && (
                        <button className="btn btn-secondary btn-sm" onClick={() => setBatchTarget(it)}>
                          <PackagePlus size={13} /> Add Batch
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'rx' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Patient</th><th>Doctor</th><th>Medications</th><th>Date</th><th>Status</th><th>Action</th></tr></thead>
              <tbody>
                {prescriptions.map((rx) => (
                  <tr key={rx.id}>
                    <td><strong>{rx.patientName}</strong><div className="muted mono">{rx.patientMrn}</div></td>
                    <td>{rx.doctorName}</td>
                    <td>
                      {rx.items.map((i) => (
                        <div key={i.id} style={{ fontSize: '0.82rem' }}>• {i.medicationName} × <strong>{i.quantity}</strong></div>
                      ))}
                    </td>
                    <td>{formatDateTime(rx.createdAt)}</td>
                    <td><StatusBadge value={rx.status} /></td>
                    <td>
                      {canWrite && rx.status === 'ACTIVE' ? (
                        <button className="btn btn-primary btn-sm" onClick={() => dispenseRx(rx.id)}>
                          <Pill size={13} /> Dispense (FEFO)
                        </button>
                      ) : <span className="muted">—</span>}
                    </td>
                  </tr>
                ))}
                {prescriptions.length === 0 && <tr><td colSpan={6} className="empty">No prescriptions found.</td></tr>}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'orders' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Order #</th><th>Patient</th><th>Items &amp; Batch Allocation (FEFO)</th><th>Total</th><th>Dispensed By</th><th>Date</th></tr></thead>
              <tbody>
                {orders.map((o) => (
                  <tr key={o.id}>
                    <td className="mono" style={{ fontWeight: 700 }}>{o.orderNo}</td>
                    <td>{o.patientName}<div className="muted mono">{o.patientMrn}</div></td>
                    <td>
                      {o.items.map((i) => (
                        <div key={i.id} style={{ fontSize: '0.82rem' }}>
                          {i.itemName} × {i.quantity} <span className="mono muted">[{i.batchAllocations}]</span>
                        </div>
                      ))}
                    </td>
                    <td style={{ fontWeight: 700 }}>{formatCurrency(o.totalAmount)}</td>
                    <td>{o.dispensedBy}</td>
                    <td>{formatDateTime(o.dispensedAt)}</td>
                  </tr>
                ))}
                {orders.length === 0 && <tr><td colSpan={6} className="empty">No pharmacy orders dispensed yet.</td></tr>}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'ledger' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Timestamp</th><th>Item</th><th>Batch</th><th>Type</th><th>Qty Delta</th><th>Ref</th><th>Reason</th><th>Actor</th></tr></thead>
              <tbody>
                {movements.map((m) => (
                  <tr key={m.id}>
                    <td>{formatDateTime(m.createdAt)}</td>
                    <td style={{ fontWeight: 600 }}>{m.itemName}</td>
                    <td className="mono">{m.batchNumber}</td>
                    <td><span className={`badge ${m.quantityDelta > 0 ? 'badge-success' : 'badge-warning'}`}>{m.movementType}</span></td>
                    <td style={{ fontWeight: 700, color: m.quantityDelta > 0 ? 'var(--success)' : 'var(--danger)' }}>
                      {m.quantityDelta > 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                    </td>
                    <td className="mono">{m.referenceId?.slice(0, 12) || '—'}</td>
                    <td>{m.reason}</td>
                    <td className="muted">{m.actorEmail}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {showNewItem && <NewItemModal onClose={() => setShowNewItem(false)} onSaved={() => { setShowNewItem(false); loadAll(); }} />}
      {batchTarget && <AddBatchModal item={batchTarget} onClose={() => setBatchTarget(null)} onSaved={() => { setBatchTarget(null); loadAll(); }} />}
    </div>
  );
}

function NewItemModal({ onClose, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({ sku: '', name: '', category: 'MEDICINE', unit: 'STRIP', reorderLevel: 20, unitPrice: '50.00', description: '' });
  const submit = async () => {
    try {
      await api.post('/pharmacy/items', { ...f, reorderLevel: Number(f.reorderLevel), unitPrice: Number(f.unitPrice) });
      toast.success('Inventory item created.');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };
  return (
    <Modal title="Add Medicine or Equipment" onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>Save Item</button></>}>
      <div className="form-grid">
        <div className="field"><label>SKU *</label><input className="input" value={f.sku} onChange={(e) => setF({ ...f, sku: e.target.value })} placeholder="MED-IBU-400" /></div>
        <div className="field"><label>Name *</label><input className="input" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} placeholder="Ibuprofen 400mg" /></div>
        <div className="field"><label>Category</label><select className="select" value={f.category} onChange={(e) => setF({ ...f, category: e.target.value })}><option>MEDICINE</option><option>EQUIPMENT</option><option>CONSUMABLE</option></select></div>
        <div className="field"><label>Unit</label><input className="input" value={f.unit} onChange={(e) => setF({ ...f, unit: e.target.value })} /></div>
        <div className="field"><label>Reorder Level</label><input className="input" type="number" value={f.reorderLevel} onChange={(e) => setF({ ...f, reorderLevel: e.target.value })} /></div>
        <div className="field"><label>Unit Price (INR)</label><input className="input" type="number" step="0.01" value={f.unitPrice} onChange={(e) => setF({ ...f, unitPrice: e.target.value })} /></div>
        <div className="field full"><label>Description</label><input className="input" value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
      </div>
    </Modal>
  );
}

function AddBatchModal({ item, onClose, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({ batchNumber: '', expiryDate: '', quantity: 50, purchaseCost: '', manufacturer: '' });
  const submit = async () => {
    try {
      await api.post(`/pharmacy/items/${item.id}/batches`, { ...f, quantity: Number(f.quantity), purchaseCost: f.purchaseCost ? Number(f.purchaseCost) : null });
      toast.success('Batch stock received.');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };
  return (
    <Modal title={`Receive Batch — ${item.name}`} onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>Add Stock</button></>}>
      <div className="form-grid">
        <div className="field"><label>Batch Number *</label><input className="input" value={f.batchNumber} onChange={(e) => setF({ ...f, batchNumber: e.target.value })} /></div>
        <div className="field"><label>Expiry Date *</label><input className="input" type="date" value={f.expiryDate} onChange={(e) => setF({ ...f, expiryDate: e.target.value })} /></div>
        <div className="field"><label>Quantity *</label><input className="input" type="number" min={1} value={f.quantity} onChange={(e) => setF({ ...f, quantity: e.target.value })} /></div>
        <div className="field"><label>Manufacturer</label><input className="input" value={f.manufacturer} onChange={(e) => setF({ ...f, manufacturer: e.target.value })} /></div>
      </div>
    </Modal>
  );
}

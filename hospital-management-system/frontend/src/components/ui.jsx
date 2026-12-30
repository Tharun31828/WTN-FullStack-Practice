import React from 'react';
import { X } from 'lucide-react';

export function Modal({ title, onClose, children, footer, size = '' }) {
  return (
    <div className="modal-backdrop" onClick={(e) => e.target === e.currentTarget && onClose()}>
      <div className={`modal ${size ? `modal-${size}` : ''}`}>
        <div className="modal-header">
          <h3 style={{ fontSize: '1.08rem', fontWeight: 700 }}>{title}</h3>
          <button className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {footer && <div className="modal-footer">{footer}</div>}
      </div>
    </div>
  );
}

const STATUS_STYLE = {
  COMPLETED: 'badge-success',
  VERIFIED: 'badge-success',
  PAID: 'badge-success',
  DISPENSED: 'badge-success',
  SUCCESS: 'badge-success',
  SENT: 'badge-success',
  ACTIVE: 'badge-teal',
  AVAILABLE: 'badge-success',
  SCHEDULED: 'badge-info',
  REQUESTED: 'badge-warning',
  SAMPLE_COLLECTED: 'badge-info',
  PROCESSING: 'badge-info',
  PARTIAL: 'badge-warning',
  BILLED: 'badge-info',
  WARNING: 'badge-warning',
  EXPIRING_SOON: 'badge-warning',
  LOW_STOCK: 'badge-warning',
  LOGGED: 'badge-teal',
  PENDING: 'badge-warning',
  UNPAID: 'badge-danger',
  CANCELLED: 'badge-danger',
  CRITICAL: 'badge-danger',
  EXPIRED: 'badge-danger',
  FAILED: 'badge-danger',
};

export function StatusBadge({ value }) {
  const cls = STATUS_STYLE[String(value || '').toUpperCase()] || 'badge-neutral';
  return <span className={`badge ${cls}`}>{String(value || '—').replaceAll('_', ' ')}</span>;
}

export function formatCurrency(amount) {
  const n = Number(amount || 0);
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(n);
}

export function formatDate(value) {
  if (!value) return '—';
  const d = new Date(value.length === 10 ? `${value}T00:00:00` : value);
  if (Number.isNaN(d.getTime())) return value;
  return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
}

export function formatDateTime(value) {
  if (!value) return '—';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return value;
  return d.toLocaleString('en-IN', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
}

export function initials(name = '') {
  return name
    .replace(/^Dr\.\s*/i, '')
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0].toUpperCase())
    .join('') || 'U';
}

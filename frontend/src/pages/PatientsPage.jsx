import React, { useEffect, useState, useCallback } from 'react';
import { Download, FilePlus2, FileText, Pill, Plus, Search, Trash2, Upload, UserPlus } from 'lucide-react';
import { api, downloadAuthenticated, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { Modal, StatusBadge, formatDate, formatDateTime } from '../components/ui';

export default function PatientsPage({ selfOnly = false }) {
  const { hasRole } = useAuth();
  const toast = useToast();

  const [patients, setPatients] = useState([]);
  const [search, setSearch] = useState('');
  const [selected, setSelected] = useState(null);
  const [showRegister, setShowRegister] = useState(false);

  const loadPatients = useCallback(async () => {
    if (selfOnly) {
      try {
        const { data } = await api.get('/patients/me');
        setSelected(data);
        setPatients([data]);
      } catch (err) {
        toast.error(getErrMsg(err));
      }
      return;
    }
    try {
      const { data } = await api.get('/patients', { params: { search, size: 50 } });
      setPatients(data.content || []);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, [selfOnly, search]);

  useEffect(() => {
    loadPatients();
  }, [loadPatients]);

  if (selfOnly) {
    return (
      <div>
        <div className="page-header">
          <div>
            <h1>My Medical Records &amp; Prescriptions</h1>
            <p>Personal health profile, visit diagnoses, treatment plans, prescriptions, and uploaded reports.</p>
          </div>
        </div>
        {selected ? <PatientChart patient={selected} readOnly /> : <div className="card empty">Loading your chart...</div>}
      </div>
    );
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Patients &amp; Electronic Health Records</h1>
          <p>Register patients, manage demographics/insurance, maintain EHR visits, prescriptions, and reports.</p>
        </div>
        {hasRole('ADMIN', 'RECEPTIONIST', 'DOCTOR', 'NURSE') && (
          <button className="btn btn-primary" onClick={() => setShowRegister(true)}>
            <UserPlus size={16} /> Register Patient
          </button>
        )}
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <div className="filter-bar" style={{ marginBottom: 12 }}>
          <div style={{ position: 'relative', flex: 1, maxWidth: 380 }}>
            <Search size={16} style={{ position: 'absolute', left: 11, top: 11, color: '#94a3b8' }} />
            <input
              className="input"
              style={{ paddingLeft: 34 }}
              placeholder="Search by name, MRN, email, or phone..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>MRN</th>
                <th>Patient</th>
                <th>Gender / Blood</th>
                <th>Phone</th>
                <th>Insurance</th>
                <th>Emergency Contact</th>
                <th>Chart</th>
              </tr>
            </thead>
            <tbody>
              {patients.map((p) => (
                <tr key={p.id}>
                  <td className="mono" style={{ fontWeight: 700, color: 'var(--primary-ink)' }}>{p.mrn}</td>
                  <td>
                    <div style={{ fontWeight: 600 }}>{p.fullName}</div>
                    <div className="muted">{p.email || '—'}</div>
                  </td>
                  <td>{p.gender || '—'} • <span className="badge badge-neutral">{p.bloodGroup || '?'}</span></td>
                  <td>{p.phone || '—'}</td>
                  <td>{p.insuranceProvider || 'Self-Pay'}<div className="muted">{p.insurancePolicyNo || ''}</div></td>
                  <td>{p.emergencyContactName || '—'}<div className="muted">{p.emergencyContactPhone || ''}</div></td>
                  <td>
                    <button className="btn btn-secondary btn-sm" onClick={() => setSelected(p)}>
                      <FileText size={14} /> Open Chart
                    </button>
                  </td>
                </tr>
              ))}
              {patients.length === 0 && (
                <tr><td colSpan={7} className="empty">No patients found.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {selected && (
        <Modal title={`${selected.fullName} — ${selected.mrn}`} size="lg" onClose={() => setSelected(null)}>
          <PatientChart patient={selected} readOnly={!hasRole('ADMIN', 'DOCTOR', 'NURSE')} />
        </Modal>
      )}

      {showRegister && (
        <RegisterPatientModal
          onClose={() => setShowRegister(false)}
          onSaved={() => { setShowRegister(false); loadPatients(); }}
        />
      )}
    </div>
  );
}

function PatientChart({ patient, readOnly }) {
  const { hasRole } = useAuth();
  const toast = useToast();
  const [tab, setTab] = useState('records');
  const [records, setRecords] = useState([]);
  const [documents, setDocuments] = useState([]);
  const [prescriptions, setPrescriptions] = useState([]);
  const [invItems, setInvItems] = useState([]);

  const [showAddRec, setShowAddRec] = useState(false);
  const [showAddRx, setShowAddRx] = useState(false);
  const [docForm, setDocForm] = useState({ category: 'TEST_REPORT', title: '', file: null });

  const loadAll = useCallback(() => {
    api.get(`/patients/${patient.id}/records`).then((r) => setRecords(r.data)).catch(() => {});
    api.get(`/patients/${patient.id}/documents`).then((r) => setDocuments(r.data)).catch(() => {});
    api.get('/prescriptions', { params: { patientId: patient.id } }).then((r) => setPrescriptions(r.data)).catch(() => {});
    if (hasRole('ADMIN', 'DOCTOR')) {
      api.get('/pharmacy/items').then((r) => setInvItems(r.data)).catch(() => {});
    }
  }, [patient.id]);

  useEffect(() => { loadAll(); }, [loadAll]);

  const uploadDoc = async (e) => {
    e.preventDefault();
    if (!docForm.file) return toast.error('Choose a file first.');
    const fd = new FormData();
    fd.append('file', docForm.file);
    fd.append('category', docForm.category);
    fd.append('title', docForm.title || docForm.file.name);
    try {
      await api.post(`/patients/${patient.id}/documents`, fd, { headers: { 'Content-Type': 'multipart/form-data' } });
      toast.success('Document uploaded to patient record.');
      setDocForm({ category: 'TEST_REPORT', title: '', file: null });
      loadAll();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  const deleteDoc = async (id) => {
    try {
      await api.delete(`/documents/${id}`);
      toast.success('Document removed.');
      loadAll();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      {/* Demographics & Safety Banner */}
      <div className="card" style={{ background: 'var(--surface-alt)', marginBottom: 14, padding: 14 }}>
        <div className="form-grid-3" style={{ fontSize: '0.84rem' }}>
          <div><span className="muted">MRN:</span> <strong className="mono">{patient.mrn}</strong></div>
          <div><span className="muted">DOB / Gender:</span> <strong>{formatDate(patient.dateOfBirth)} ({patient.gender || '—'})</strong></div>
          <div><span className="muted">Blood Group:</span> <span className="badge badge-danger">{patient.bloodGroup || 'Unknown'}</span></div>
          <div><span className="muted">Allergies:</span> <strong>{patient.allergies || 'None recorded'}</strong></div>
          <div><span className="muted">Insurance:</span> <strong>{patient.insuranceProvider || 'Self-Pay'} {patient.insurancePolicyNo ? `(${patient.insurancePolicyNo})` : ''}</strong></div>
          <div><span className="muted">Emergency:</span> <strong>{patient.emergencyContactName || '—'} {patient.emergencyContactPhone || ''}</strong></div>
        </div>
      </div>

      <div className="tabs">
        <button className={`tab-btn ${tab === 'records' ? 'active' : ''}`} onClick={() => setTab('records')}>
          Visit Records ({records.length})
        </button>
        <button className={`tab-btn ${tab === 'rx' ? 'active' : ''}`} onClick={() => setTab('rx')}>
          Prescriptions ({prescriptions.length})
        </button>
        <button className={`tab-btn ${tab === 'docs' ? 'active' : ''}`} onClick={() => setTab('docs')}>
          Reports &amp; Files ({documents.length})
        </button>
      </div>

      {tab === 'records' && (
        <div>
          {!readOnly && (
            <div style={{ marginBottom: 12 }}>
              <button className="btn btn-primary btn-sm" onClick={() => setShowAddRec(!showAddRec)}>
                <FilePlus2 size={14} /> {showAddRec ? 'Close Form' : 'Add Consultation Record'}
              </button>
            </div>
          )}
          {showAddRec && (
            <AddRecordForm patientId={patient.id} onSaved={() => { setShowAddRec(false); loadAll(); }} />
          )}
          {records.length === 0 ? <div className="empty">No medical records yet.</div> : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              {records.map((r) => (
                <div key={r.id} className="card" style={{ padding: 15 }}>
                  <div className="row-between">
                    <div>
                      <strong style={{ fontSize: '0.96rem' }}>{r.diagnosis}</strong>
                      <div className="muted">{formatDate(r.visitDate)} • {r.doctorName} ({r.departmentName || 'General'}) • v{r.version}</div>
                    </div>
                    <StatusBadge value={r.outcome || 'FOLLOW_UP'} />
                  </div>
                  {(r.bloodPressure || r.heartRate || r.temperature) && (
                    <div className="row" style={{ gap: 14, marginTop: 8, fontSize: '0.8rem', color: '#334155' }}>
                      {r.bloodPressure && <span><strong>BP:</strong> {r.bloodPressure}</span>}
                      {r.heartRate && <span><strong>HR:</strong> {r.heartRate}</span>}
                      {r.temperature && <span><strong>Temp:</strong> {r.temperature}</span>}
                    </div>
                  )}
                  {r.chiefComplaint && <div style={{ fontSize: '0.84rem', marginTop: 8 }}><strong>Complaint:</strong> {r.chiefComplaint}</div>}
                  {r.treatmentPlan && <div style={{ fontSize: '0.84rem', marginTop: 4 }}><strong>Plan:</strong> {r.treatmentPlan}</div>}
                  {r.notes && <div className="muted" style={{ marginTop: 4 }}>{r.notes}</div>}
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'rx' && (
        <div>
          {hasRole('ADMIN', 'DOCTOR') && !readOnly && (
            <div style={{ marginBottom: 12 }}>
              <button className="btn btn-primary btn-sm" onClick={() => setShowAddRx(!showAddRx)}>
                <Pill size={14} /> {showAddRx ? 'Close' : 'Issue Prescription'}
              </button>
            </div>
          )}
          {showAddRx && (
            <AddPrescriptionForm patientId={patient.id} invItems={invItems} records={records} onSaved={() => { setShowAddRx(false); loadAll(); }} />
          )}
          {prescriptions.length === 0 ? <div className="empty">No prescriptions issued yet.</div> : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              {prescriptions.map((rx) => (
                <div key={rx.id} className="card" style={{ padding: 15 }}>
                  <div className="row-between" style={{ marginBottom: 8 }}>
                    <div>
                      <strong>Prescription by {rx.doctorName}</strong>
                      <div className="muted">{formatDateTime(rx.createdAt)}</div>
                    </div>
                    <StatusBadge value={rx.status} />
                  </div>
                  <table>
                    <thead><tr><th>Medication</th><th>Dosage</th><th>Frequency</th><th>Days</th><th>Qty</th></tr></thead>
                    <tbody>
                      {rx.items.map((it) => (
                        <tr key={it.id}>
                          <td style={{ fontWeight: 600 }}>{it.medicationName}</td>
                          <td>{it.dosage || '—'}</td>
                          <td>{it.frequency || '—'}</td>
                          <td>{it.durationDays || '—'}</td>
                          <td>{it.quantity}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                  {rx.notes && <div className="muted" style={{ marginTop: 8 }}>Note: {rx.notes}</div>}
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'docs' && (
        <div>
          <form onSubmit={uploadDoc} className="card" style={{ background: 'var(--surface-alt)', padding: 14, marginBottom: 14 }}>
            <div className="form-grid-3" style={{ alignItems: 'end' }}>
              <div className="field">
                <label>Category</label>
                <select className="select" value={docForm.category} onChange={(e) => setDocForm({ ...docForm, category: e.target.value })}>
                  <option value="TEST_REPORT">Test Report</option>
                  <option value="PRESCRIPTION">Prescription</option>
                  <option value="SCAN">Scan / Imaging</option>
                  <option value="DISCHARGE_SUMMARY">Discharge Summary</option>
                  <option value="OTHER">Other</option>
                </select>
              </div>
              <div className="field">
                <label>Document Title</label>
                <input className="input" placeholder="e.g. ECG Report Dec 2026" value={docForm.title} onChange={(e) => setDocForm({ ...docForm, title: e.target.value })} />
              </div>
              <div className="field">
                <label>File (PDF/JPG/PNG/TXT, max 10MB)</label>
                <input className="input" type="file" accept=".pdf,.png,.jpg,.jpeg,.webp,.txt" onChange={(e) => setDocForm({ ...docForm, file: e.target.files?.[0] || null })} />
              </div>
            </div>
            <button className="btn btn-primary btn-sm" type="submit" style={{ marginTop: 10 }}>
              <Upload size={14} /> Upload Document
            </button>
          </form>

          {documents.length === 0 ? <div className="empty">No documents uploaded yet.</div> : (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Title</th><th>Category</th><th>File</th><th>Uploaded By</th><th>Date</th><th>Actions</th></tr></thead>
                <tbody>
                  {documents.map((d) => (
                    <tr key={d.id}>
                      <td style={{ fontWeight: 600 }}>{d.title}</td>
                      <td><StatusBadge value={d.category} /></td>
                      <td className="mono">{d.originalFilename}</td>
                      <td>{d.uploadedByName || '—'}</td>
                      <td>{formatDateTime(d.uploadedAt)}</td>
                      <td>
                        <div className="row" style={{ gap: 6 }}>
                          <button className="btn btn-secondary btn-sm" onClick={() => downloadAuthenticated(`/documents/${d.id}/download`, d.originalFilename).catch((err) => toast.error(getErrMsg(err)))}>
                            <Download size={13} /> Download
                          </button>
                          {hasRole('ADMIN', 'DOCTOR', 'LAB_TECH') && (
                            <button className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => deleteDoc(d.id)}>
                              <Trash2 size={13} />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function AddRecordForm({ patientId, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({
    visitDate: new Date().toISOString().slice(0, 10),
    chiefComplaint: '', diagnosis: '', treatmentPlan: '', notes: '',
    bloodPressure: '', heartRate: '', temperature: '', outcome: 'FOLLOW_UP',
  });
  const submit = async (e) => {
    e.preventDefault();
    try {
      await api.post(`/patients/${patientId}/records`, f);
      toast.success('Medical record added.');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };
  return (
    <form onSubmit={submit} className="card" style={{ background: '#f0fdfa', marginBottom: 14, padding: 15 }}>
      <div className="form-grid-3">
        <div className="field"><label>Visit Date</label><input className="input" type="date" value={f.visitDate} onChange={(e) => setF({ ...f, visitDate: e.target.value })} /></div>
        <div className="field"><label>Diagnosis *</label><input className="input" required value={f.diagnosis} onChange={(e) => setF({ ...f, diagnosis: e.target.value })} /></div>
        <div className="field"><label>Outcome</label>
          <select className="select" value={f.outcome} onChange={(e) => setF({ ...f, outcome: e.target.value })}>
            <option value="RECOVERED">Recovered</option>
            <option value="IMPROVING">Improving</option>
            <option value="FOLLOW_UP">Follow-up</option>
            <option value="REFERRED">Referred</option>
          </select>
        </div>
        <div className="field"><label>Blood Pressure</label><input className="input" placeholder="120/80 mmHg" value={f.bloodPressure} onChange={(e) => setF({ ...f, bloodPressure: e.target.value })} /></div>
        <div className="field"><label>Heart Rate</label><input className="input" placeholder="72 bpm" value={f.heartRate} onChange={(e) => setF({ ...f, heartRate: e.target.value })} /></div>
        <div className="field"><label>Temperature</label><input className="input" placeholder="98.4 F" value={f.temperature} onChange={(e) => setF({ ...f, temperature: e.target.value })} /></div>
        <div className="field full"><label>Chief Complaint</label><input className="input" value={f.chiefComplaint} onChange={(e) => setF({ ...f, chiefComplaint: e.target.value })} /></div>
        <div className="field full"><label>Treatment Plan</label><textarea className="textarea" value={f.treatmentPlan} onChange={(e) => setF({ ...f, treatmentPlan: e.target.value })} /></div>
        <div className="field full"><label>Clinical Notes</label><input className="input" value={f.notes} onChange={(e) => setF({ ...f, notes: e.target.value })} /></div>
      </div>
      <button className="btn btn-primary btn-sm" style={{ marginTop: 10 }} type="submit">Save Record</button>
    </form>
  );
}

function AddPrescriptionForm({ patientId, invItems, records, onSaved }) {
  const toast = useToast();
  const [notes, setNotes] = useState('');
  const [medicalRecordId, setMedicalRecordId] = useState(records[0]?.id || '');
  const [items, setItems] = useState([{ inventoryItemId: invItems[0]?.id || '', medicationName: invItems[0]?.name || '', dosage: '1 tablet', frequency: 'Once daily', durationDays: 7, quantity: 1 }]);

  const selectMed = (idx, itemId) => {
    const found = invItems.find((i) => i.id === itemId);
    setItems((prev) => prev.map((it, i) => i === idx ? { ...it, inventoryItemId: itemId, medicationName: found ? found.name : it.medicationName } : it));
  };

  const submit = async (e) => {
    e.preventDefault();
    try {
      await api.post(`/patients/${patientId}/prescriptions`, {
        medicalRecordId: medicalRecordId || null,
        notes,
        items: items.map((i) => ({ ...i, quantity: Number(i.quantity), durationDays: Number(i.durationDays) })),
      });
      toast.success('Prescription issued & linked to Pharmacy queue!');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <form onSubmit={submit} className="card" style={{ background: '#f0fdfa', marginBottom: 14, padding: 15 }}>
      <div className="form-grid" style={{ marginBottom: 10 }}>
        <div className="field"><label>Link Medical Record</label>
          <select className="select" value={medicalRecordId} onChange={(e) => setMedicalRecordId(e.target.value)}>
            <option value="">None</option>
            {records.map((r) => <option key={r.id} value={r.id}>{formatDate(r.visitDate)} — {r.diagnosis}</option>)}
          </select>
        </div>
        <div className="field"><label>Instructions / Notes</label><input className="input" value={notes} onChange={(e) => setNotes(e.target.value)} /></div>
      </div>
      {items.map((it, idx) => (
        <div key={idx} className="form-grid-3" style={{ marginBottom: 8 }}>
          <div className="field"><label>Medication (Inventory)</label>
            <select className="select" value={it.inventoryItemId} onChange={(e) => selectMed(idx, e.target.value)}>
              <option value="">Custom name</option>
              {invItems.filter((x) => x.category === 'MEDICINE').map((x) => <option key={x.id} value={x.id}>{x.name} ({x.usableStock} left)</option>)}
            </select>
          </div>
          <div className="field"><label>Dosage / Freq</label><input className="input" value={it.frequency} onChange={(e) => setItems((p) => p.map((x, i) => i === idx ? { ...x, frequency: e.target.value } : x))} /></div>
          <div className="field"><label>Qty</label><input className="input" type="number" min={1} value={it.quantity} onChange={(e) => setItems((p) => p.map((x, i) => i === idx ? { ...x, quantity: e.target.value } : x))} /></div>
        </div>
      ))}
      <div className="row" style={{ marginTop: 10 }}>
        <button className="btn btn-secondary btn-sm" type="button" onClick={() => setItems([...items, { inventoryItemId: '', medicationName: '', dosage: '1 tablet', frequency: 'Once daily', durationDays: 5, quantity: 1 }])}>
          <Plus size={13} /> Add Medication
        </button>
        <button className="btn btn-primary btn-sm" type="submit">Issue Prescription</button>
      </div>
    </form>
  );
}

function RegisterPatientModal({ onClose, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({
    firstName: '', lastName: '', dateOfBirth: '', gender: 'MALE', bloodGroup: 'O+',
    email: '', phone: '', address: '', allergies: '',
    insuranceProvider: '', insurancePolicyNo: '',
    emergencyContactName: '', emergencyContactPhone: '', emergencyContactRelation: '',
  });
  const submit = async (e) => {
    e.preventDefault();
    try {
      const { data } = await api.post('/patients', { ...f, dateOfBirth: f.dateOfBirth || null });
      toast.success(`Patient registered with MRN ${data.mrn}`);
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };
  return (
    <Modal title="Register New Patient" onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" onClick={submit}>Register Patient</button></>}>
      <div className="form-grid">
        <div className="field"><label>First Name *</label><input className="input" required value={f.firstName} onChange={(e) => setF({ ...f, firstName: e.target.value })} /></div>
        <div className="field"><label>Last Name *</label><input className="input" required value={f.lastName} onChange={(e) => setF({ ...f, lastName: e.target.value })} /></div>
        <div className="field"><label>Date of Birth</label><input className="input" type="date" value={f.dateOfBirth} onChange={(e) => setF({ ...f, dateOfBirth: e.target.value })} /></div>
        <div className="field"><label>Gender</label><select className="select" value={f.gender} onChange={(e) => setF({ ...f, gender: e.target.value })}><option>MALE</option><option>FEMALE</option><option>OTHER</option></select></div>
        <div className="field"><label>Blood Group</label><select className="select" value={f.bloodGroup} onChange={(e) => setF({ ...f, bloodGroup: e.target.value })}>{['A+','A-','B+','B-','AB+','AB-','O+','O-'].map((g) => <option key={g}>{g}</option>)}</select></div>
        <div className="field"><label>Phone</label><input className="input" value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} /></div>
        <div className="field full"><label>Email</label><input className="input" type="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></div>
        <div className="field full"><label>Address</label><input className="input" value={f.address} onChange={(e) => setF({ ...f, address: e.target.value })} /></div>
        <div className="field full"><label>Allergies</label><input className="input" placeholder="e.g. Penicillin, Dust..." value={f.allergies} onChange={(e) => setF({ ...f, allergies: e.target.value })} /></div>
        <div className="field"><label>Insurance Provider</label><input className="input" value={f.insuranceProvider} onChange={(e) => setF({ ...f, insuranceProvider: e.target.value })} /></div>
        <div className="field"><label>Policy Number</label><input className="input" value={f.insurancePolicyNo} onChange={(e) => setF({ ...f, insurancePolicyNo: e.target.value })} /></div>
        <div className="field"><label>Emergency Contact Name</label><input className="input" value={f.emergencyContactName} onChange={(e) => setF({ ...f, emergencyContactName: e.target.value })} /></div>
        <div className="field"><label>Emergency Contact Phone</label><input className="input" value={f.emergencyContactPhone} onChange={(e) => setF({ ...f, emergencyContactPhone: e.target.value })} /></div>
      </div>
    </Modal>
  );
}

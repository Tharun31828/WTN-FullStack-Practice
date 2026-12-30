import React, { useEffect, useState, useMemo, useCallback } from 'react';
import { CalendarDays, ChevronLeft, ChevronRight, Clock, Plus, RefreshCw, Trash2 } from 'lucide-react';
import { api, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { Modal, StatusBadge, formatDate } from '../components/ui';

const DAYS_ORDER = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

export default function AppointmentsPage() {
  const { user, hasRole, isPatientOnly } = useAuth();
  const toast = useToast();
  const [tab, setTab] = useState('calendar');

  const [appointments, setAppointments] = useState([]);
  const [doctors, setDoctors] = useState([]);
  const [patients, setPatients] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [doctorFilter, setDoctorFilter] = useState('');

  const [monthCursor, setMonthCursor] = useState(() => {
    const now = new Date();
    return new Date(now.getFullYear(), now.getMonth(), 1);
  });
  const [selectedDate, setSelectedDate] = useState(new Date().toISOString().slice(0, 10));

  const [showBook, setShowBook] = useState(false);
  const [rescheduleTarget, setRescheduleTarget] = useState(null);

  const loadAppointments = useCallback(async () => {
    try {
      const params = {};
      if (statusFilter) params.status = statusFilter;
      if (doctorFilter) params.doctorId = doctorFilter;
      const { data } = await api.get('/appointments', { params });
      setAppointments(data);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, [statusFilter, doctorFilter]);

  useEffect(() => {
    api.get('/doctors').then((r) => setDoctors(r.data)).catch(() => {});
    if (!isPatientOnly) {
      api.get('/patients?size=100').then((r) => setPatients(r.data.content || [])).catch(() => {});
    }
  }, [isPatientOnly]);

  useEffect(() => {
    loadAppointments();
  }, [loadAppointments]);

  const calCells = useMemo(() => {
    const year = monthCursor.getFullYear();
    const month = monthCursor.getMonth();
    const firstDay = new Date(year, month, 1).getDay();
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const cells = [];
    for (let i = 0; i < firstDay; i++) cells.push(null);
    for (let d = 1; d <= daysInMonth; d++) {
      const iso = `${year}-${String(month + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
      cells.push(iso);
    }
    return cells;
  }, [monthCursor]);

  const apptsByDate = useMemo(() => {
    const map = {};
    for (const a of appointments) {
      (map[a.appointmentDate] ||= []).push(a);
    }
    return map;
  }, [appointments]);

  const handleStatus = async (appt, status) => {
    try {
      await api.patch(`/appointments/${appt.id}/status`, { status });
      toast.success(`Appointment marked ${status}.`);
      loadAppointments();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  const dayAppts = apptsByDate[selectedDate] || [];

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Appointment Scheduling</h1>
          <p>Integrated calendar with real-time slot availability and concurrency-safe booking.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setShowBook(true)}>
          <Plus size={16} /> Book Appointment
        </button>
      </div>

      <div className="row-between" style={{ flexWrap: 'wrap', marginBottom: 8 }}>
        <div className="tabs">
          <button className={`tab-btn ${tab === 'calendar' ? 'active' : ''}`} onClick={() => setTab('calendar')}>
            <CalendarDays size={14} style={{ verticalAlign: 'text-bottom', marginRight: 5 }} /> Calendar View
          </button>
          <button className={`tab-btn ${tab === 'list' ? 'active' : ''}`} onClick={() => setTab('list')}>
            All Appointments ({appointments.length})
          </button>
          {hasRole('ADMIN', 'DOCTOR', 'RECEPTIONIST') && (
            <button className={`tab-btn ${tab === 'schedules' ? 'active' : ''}`} onClick={() => setTab('schedules')}>
              <Clock size={14} style={{ verticalAlign: 'text-bottom', marginRight: 5 }} /> Doctor Availability
            </button>
          )}
        </div>

        <div className="row">
          <select className="select" style={{ width: 170 }} value={doctorFilter} onChange={(e) => setDoctorFilter(e.target.value)}>
            <option value="">All Doctors</option>
            {doctors.map((d) => <option key={d.id} value={d.id}>{d.fullName}</option>)}
          </select>
          <select className="select" style={{ width: 150 }} value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">All Statuses</option>
            <option value="SCHEDULED">Scheduled</option>
            <option value="COMPLETED">Completed</option>
            <option value="CANCELLED">Cancelled</option>
          </select>
        </div>
      </div>

      {tab === 'calendar' && (
        <div className="chart-grid" style={{ gridTemplateColumns: '1.45fr 1fr' }}>
          <div className="card">
            <div className="row-between" style={{ marginBottom: 14 }}>
              <button className="btn btn-secondary btn-sm" onClick={() => setMonthCursor(new Date(monthCursor.getFullYear(), monthCursor.getMonth() - 1, 1))}>
                <ChevronLeft size={16} />
              </button>
              <h3 className="card-title">
                {monthCursor.toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })}
              </h3>
              <button className="btn btn-secondary btn-sm" onClick={() => setMonthCursor(new Date(monthCursor.getFullYear(), monthCursor.getMonth() + 1, 1))}>
                <ChevronRight size={16} />
              </button>
            </div>
            <div className="cal-grid">
              {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((d) => <div key={d} className="cal-head">{d}</div>)}
              {calCells.map((iso, i) =>
                iso ? (
                  <div
                    key={iso}
                    className={`cal-cell ${iso === selectedDate ? 'selected' : ''}`}
                    onClick={() => setSelectedDate(iso)}
                  >
                    <div className="cal-day-num">{Number(iso.slice(8))}</div>
                    {(apptsByDate[iso] || []).slice(0, 2).map((a) => (
                      <div
                        key={a.id}
                        className="cal-dot-pill"
                        style={{
                          background: a.status === 'COMPLETED' ? '#d1fae5' : a.status === 'CANCELLED' ? '#fee2e2' : '#dbeafe',
                          color: a.status === 'COMPLETED' ? '#065f46' : a.status === 'CANCELLED' ? '#991b1b' : '#1e40af',
                        }}
                      >
                        {String(a.startTime).slice(0, 5)} {isPatientOnly ? a.doctorName.replace('Dr. ', '') : a.patientName.split(' ')[0]}
                      </div>
                    ))}
                    {(apptsByDate[iso] || []).length > 2 && (
                      <div style={{ fontSize: '0.66rem', color: 'var(--text-muted)' }}>+{(apptsByDate[iso] || []).length - 2} more</div>
                    )}
                  </div>
                ) : (
                  <div key={`empty-${i}`} className="cal-cell muted" />
                )
              )}
            </div>
          </div>

          <div className="card">
            <div className="row-between" style={{ marginBottom: 14 }}>
              <div>
                <h3 className="card-title">{formatDate(selectedDate)}</h3>
                <p className="muted">{dayAppts.length} appointment(s)</p>
              </div>
              <button className="btn btn-primary btn-sm" onClick={() => setShowBook(true)}>+ Book</button>
            </div>
            {dayAppts.length === 0 ? (
              <div className="empty">No appointments on this day.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                {dayAppts.map((a) => (
                  <div key={a.id} style={{ border: '1px solid var(--border)', borderRadius: 10, padding: 13 }}>
                    <div className="row-between">
                      <span style={{ fontWeight: 700, fontSize: '0.9rem' }}>
                        {String(a.startTime).slice(0, 5)} – {String(a.endTime).slice(0, 5)}
                      </span>
                      <StatusBadge value={a.status} />
                    </div>
                    <div style={{ fontWeight: 600, marginTop: 4 }}>{a.doctorName}</div>
                    <div className="muted">{a.patientName} ({a.patientMrn}) • {a.departmentName || 'General'}</div>
                    {a.reason && <div style={{ fontSize: '0.8rem', marginTop: 5, color: '#334155' }}>Reason: {a.reason}</div>}
                    {a.status === 'SCHEDULED' && (
                      <div className="row" style={{ marginTop: 10, flexWrap: 'wrap' }}>
                        <button className="btn btn-secondary btn-sm" onClick={() => setRescheduleTarget(a)}>
                          <RefreshCw size={13} /> Reschedule
                        </button>
                        {!isPatientOnly && (
                          <button className="btn btn-primary btn-sm" onClick={() => handleStatus(a, 'COMPLETED')}>
                            Complete
                          </button>
                        )}
                        <button className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => handleStatus(a, 'CANCELLED')}>
                          Cancel
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {tab === 'list' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Date &amp; Time</th>
                  <th>Patient</th>
                  <th>Doctor</th>
                  <th>Department</th>
                  <th>Reason</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {appointments.map((a) => (
                  <tr key={a.id}>
                    <td style={{ fontWeight: 600 }}>{formatDate(a.appointmentDate)} • {String(a.startTime).slice(0, 5)}</td>
                    <td>{a.patientName}<div className="muted mono">{a.patientMrn}</div></td>
                    <td>{a.doctorName}</td>
                    <td>{a.departmentName || '—'}</td>
                    <td>{a.reason || '—'}</td>
                    <td><StatusBadge value={a.status} /></td>
                    <td>
                      {a.status === 'SCHEDULED' ? (
                        <div className="row" style={{ gap: 6 }}>
                          <button className="btn btn-secondary btn-sm" onClick={() => setRescheduleTarget(a)}>Reschedule</button>
                          {!isPatientOnly && (
                            <button className="btn btn-primary btn-sm" onClick={() => handleStatus(a, 'COMPLETED')}>Complete</button>
                          )}
                          <button className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => handleStatus(a, 'CANCELLED')}>Cancel</button>
                        </div>
                      ) : (
                        <span className="muted">—</span>
                      )}
                    </td>
                  </tr>
                ))}
                {appointments.length === 0 && (
                  <tr><td colSpan={7} className="empty">No appointments found.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'schedules' && <DoctorScheduleManager doctors={doctors} currentUser={user} />}

      {showBook && (
        <BookAppointmentModal
          doctors={doctors}
          patients={patients}
          isPatientOnly={isPatientOnly}
          defaultDate={selectedDate}
          onClose={() => setShowBook(false)}
          onSaved={() => { setShowBook(false); loadAppointments(); }}
        />
      )}

      {rescheduleTarget && (
        <RescheduleModal
          appt={rescheduleTarget}
          onClose={() => setRescheduleTarget(null)}
          onSaved={() => { setRescheduleTarget(null); loadAppointments(); }}
        />
      )}
    </div>
  );
}

function BookAppointmentModal({ doctors, patients, isPatientOnly, defaultDate, onClose, onSaved }) {
  const toast = useToast();
  const [doctorId, setDoctorId] = useState(doctors[0]?.id || '');
  const [patientId, setPatientId] = useState(patients[0]?.id || '');
  const [date, setDate] = useState(defaultDate >= new Date().toISOString().slice(0, 10) ? defaultDate : new Date().toISOString().slice(0, 10));
  const [slots, setSlots] = useState([]);
  const [selectedSlot, setSelectedSlot] = useState('');
  const [reason, setReason] = useState('');
  const [loadingSlots, setLoadingSlots] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!doctorId && doctors[0]) setDoctorId(doctors[0].id);
  }, [doctors, doctorId]);

  useEffect(() => {
    if (!doctorId || !date) return;
    setLoadingSlots(true);
    setSelectedSlot('');
    api.get(`/doctors/${doctorId}/slots`, { params: { date } })
      .then((r) => setSlots(r.data))
      .catch(() => setSlots([]))
      .finally(() => setLoadingSlots(false));
  }, [doctorId, date]);

  const submit = async (e) => {
    e.preventDefault();
    if (!selectedSlot) return toast.error('Please select an available time slot.');
    setBusy(true);
    try {
      await api.post('/appointments', {
        doctorId,
        patientId: isPatientOnly ? undefined : patientId,
        appointmentDate: date,
        startTime: selectedSlot,
        reason,
      });
      toast.success('Appointment booked & confirmation queued!');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      title="Book Appointment"
      onClose={onClose}
      footer={
        <>
          <button className="btn btn-secondary" onClick={onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={busy || !selectedSlot} onClick={submit}>
            {busy ? 'Booking...' : 'Confirm Booking'}
          </button>
        </>
      }
    >
      <div className="form-grid">
        {!isPatientOnly && (
          <div className="field full">
            <label>Patient *</label>
            <select className="select" value={patientId} onChange={(e) => setPatientId(e.target.value)}>
              {patients.map((p) => <option key={p.id} value={p.id}>{p.fullName} ({p.mrn})</option>)}
            </select>
          </div>
        )}
        <div className="field">
          <label>Doctor *</label>
          <select className="select" value={doctorId} onChange={(e) => setDoctorId(e.target.value)}>
            {doctors.map((d) => <option key={d.id} value={d.id}>{d.fullName} — {d.departmentName}</option>)}
          </select>
        </div>
        <div className="field">
          <label>Date *</label>
          <input className="input" type="date" min={new Date().toISOString().slice(0, 10)} value={date} onChange={(e) => setDate(e.target.value)} />
        </div>
        <div className="field full">
          <label>Available Time Slots</label>
          {loadingSlots ? (
            <div className="muted">Loading slots...</div>
          ) : slots.length === 0 ? (
            <div className="alert-banner alert-warning" style={{ marginBottom: 0 }}>Doctor is unavailable or on leave on this date.</div>
          ) : (
            <div className="slot-grid">
              {slots.map((s) => {
                const start = String(s.startTime).slice(0, 5);
                const cls = s.available ? (selectedSlot === s.startTime ? 'selected' : 'available') : s.status.toLowerCase();
                return (
                  <button
                    key={s.startTime}
                    type="button"
                    disabled={!s.available}
                    className={`slot-btn ${cls}`}
                    onClick={() => setSelectedSlot(s.startTime)}
                  >
                    {start}
                  </button>
                );
              })}
            </div>
          )}
        </div>
        <div className="field full">
          <label>Reason / Chief Complaint</label>
          <textarea className="textarea" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Describe symptoms or visit purpose..." />
        </div>
      </div>
    </Modal>
  );
}

function RescheduleModal({ appt, onClose, onSaved }) {
  const toast = useToast();
  const [date, setDate] = useState(appt.appointmentDate);
  const [slots, setSlots] = useState([]);
  const [selectedSlot, setSelectedSlot] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    api.get(`/doctors/${appt.doctorId}/slots`, { params: { date } })
      .then((r) => setSlots(r.data))
      .catch(() => setSlots([]));
  }, [appt.doctorId, date]);

  const submit = async () => {
    if (!selectedSlot) return toast.error('Pick a new slot.');
    setBusy(true);
    try {
      await api.patch(`/appointments/${appt.id}/reschedule`, { appointmentDate: date, startTime: selectedSlot });
      toast.success('Appointment rescheduled.');
      onSaved();
    } catch (err) {
      toast.error(getErrMsg(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      title={`Reschedule — ${appt.doctorName}`}
      onClose={onClose}
      footer={
        <>
          <button className="btn btn-secondary" onClick={onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={busy || !selectedSlot} onClick={submit}>Save New Time</button>
        </>
      }
    >
      <div className="field" style={{ marginBottom: 14 }}>
        <label>New Date</label>
        <input className="input" type="date" min={new Date().toISOString().slice(0, 10)} value={date} onChange={(e) => { setDate(e.target.value); setSelectedSlot(''); }} />
      </div>
      <div className="field">
        <label>Available Slots</label>
        {slots.length === 0 ? (
          <div className="muted">No slots available on this date.</div>
        ) : (
          <div className="slot-grid">
            {slots.map((s) => (
              <button
                key={s.startTime}
                type="button"
                disabled={!s.available}
                className={`slot-btn ${s.available ? (selectedSlot === s.startTime ? 'selected' : 'available') : s.status.toLowerCase()}`}
                onClick={() => setSelectedSlot(s.startTime)}
              >
                {String(s.startTime).slice(0, 5)}
              </button>
            ))}
          </div>
        )}
      </div>
    </Modal>
  );
}

function DoctorScheduleManager({ doctors, currentUser }) {
  const toast = useToast();
  const [doctorId, setDoctorId] = useState(currentUser?.doctorId || doctors[0]?.id || '');
  const [schedules, setSchedules] = useState([]);
  const [leaves, setLeaves] = useState([]);
  const [leaveDate, setLeaveDate] = useState('');
  const [leaveReason, setLeaveReason] = useState('');

  useEffect(() => {
    if (!doctorId && doctors[0]) setDoctorId(doctors[0].id);
  }, [doctors, doctorId]);

  const load = useCallback(() => {
    if (!doctorId) return;
    api.get(`/doctors/${doctorId}/schedules`).then((r) => {
      const existing = Object.fromEntries(r.data.map((s) => [s.dayOfWeek, s]));
      setSchedules(
        DAYS_ORDER.map((day) => existing[day] || {
          dayOfWeek: day, startTime: '09:00:00', endTime: '17:00:00', slotDurationMinutes: 30, active: false,
        })
      );
    });
    api.get(`/doctors/${doctorId}/leaves`).then((r) => setLeaves(r.data));
  }, [doctorId]);

  useEffect(() => { load(); }, [load]);

  const saveSchedules = async () => {
    try {
      await api.put(`/doctors/${doctorId}/schedules`, schedules.map((s) => ({
        dayOfWeek: s.dayOfWeek,
        startTime: s.startTime.length === 5 ? `${s.startTime}:00` : s.startTime,
        endTime: s.endTime.length === 5 ? `${s.endTime}:00` : s.endTime,
        slotDurationMinutes: Number(s.slotDurationMinutes),
        active: Boolean(s.active),
      })));
      toast.success('Working hours updated.');
      load();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  const addLeave = async () => {
    if (!leaveDate) return;
    try {
      await api.post(`/doctors/${doctorId}/leaves`, { leaveDate, reason: leaveReason });
      setLeaveDate('');
      setLeaveReason('');
      toast.success('Leave date added.');
      load();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  const removeLeave = async (id) => {
    try {
      await api.delete(`/leaves/${id}`);
      load();
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div className="grid-2">
      <div className="card">
        <div className="row-between" style={{ marginBottom: 14, flexWrap: 'wrap' }}>
          <h3 className="card-title">Weekly Working Hours</h3>
          <select className="select" style={{ width: 220 }} value={doctorId} onChange={(e) => setDoctorId(e.target.value)}>
            {doctors.map((d) => <option key={d.id} value={d.id}>{d.fullName}</option>)}
          </select>
        </div>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Day</th><th>Open</th><th>Start</th><th>End</th><th>Slot (min)</th></tr></thead>
            <tbody>
              {schedules.map((s, idx) => (
                <tr key={s.dayOfWeek}>
                  <td style={{ fontWeight: 600, fontSize: '0.8rem' }}>{s.dayOfWeek.slice(0, 3)}</td>
                  <td>
                    <input
                      type="checkbox"
                      checked={s.active}
                      onChange={(e) => setSchedules((prev) => prev.map((x, i) => i === idx ? { ...x, active: e.target.checked } : x))}
                    />
                  </td>
                  <td><input className="input" type="time" value={String(s.startTime).slice(0, 5)} onChange={(e) => setSchedules((prev) => prev.map((x, i) => i === idx ? { ...x, startTime: e.target.value } : x))} /></td>
                  <td><input className="input" type="time" value={String(s.endTime).slice(0, 5)} onChange={(e) => setSchedules((prev) => prev.map((x, i) => i === idx ? { ...x, endTime: e.target.value } : x))} /></td>
                  <td><input className="input" type="number" min={10} max={120} value={s.slotDurationMinutes} style={{ width: 72 }} onChange={(e) => setSchedules((prev) => prev.map((x, i) => i === idx ? { ...x, slotDurationMinutes: e.target.value } : x))} /></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <button className="btn btn-primary" style={{ marginTop: 14 }} onClick={saveSchedules}>Save Schedule</button>
      </div>

      <div className="card">
        <h3 className="card-title" style={{ marginBottom: 14 }}>Doctor Leaves / Time Off</h3>
        <div className="form-grid" style={{ marginBottom: 14 }}>
          <div className="field">
            <label>Date</label>
            <input className="input" type="date" value={leaveDate} onChange={(e) => setLeaveDate(e.target.value)} />
          </div>
          <div className="field">
            <label>Reason</label>
            <input className="input" placeholder="Conference, personal..." value={leaveReason} onChange={(e) => setLeaveReason(e.target.value)} />
          </div>
        </div>
        <button className="btn btn-secondary btn-sm" onClick={addLeave}>+ Block Date</button>

        <div style={{ marginTop: 16 }}>
          {leaves.length === 0 ? <div className="muted">No leave dates configured.</div> : (
            leaves.map((l) => (
              <div key={l.id} className="row-between" style={{ padding: '10px 0', borderBottom: '1px solid var(--border)' }}>
                <div>
                  <div style={{ fontWeight: 600 }}>{formatDate(l.leaveDate)}</div>
                  <div className="muted">{l.reason || 'Unavailable'}</div>
                </div>
                <button className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => removeLeave(l.id)}>
                  <Trash2 size={14} />
                </button>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}

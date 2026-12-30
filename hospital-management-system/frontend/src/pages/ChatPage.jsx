import React, { useEffect, useState, useRef, useCallback } from 'react';
import { Client } from '@stomp/stompjs';
import { MessageSquarePlus, Send, Wifi, WifiOff } from 'lucide-react';
import { api, getErrMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { Modal, formatDateTime, initials } from '../components/ui';

export default function ChatPage() {
  const { user } = useAuth();
  const toast = useToast();

  const [conversations, setConversations] = useState([]);
  const [activeConv, setActiveConv] = useState(null);
  const [messages, setMessages] = useState([]);
  const [draft, setDraft] = useState('');
  const [connected, setConnected] = useState(false);
  const [showNew, setShowNew] = useState(false);
  const [contacts, setContacts] = useState([]);

  const clientRef = useRef(null);
  const subRef = useRef(null);
  const bottomRef = useRef(null);

  const loadConversations = useCallback(async () => {
    try {
      const { data } = await api.get('/chat/conversations');
      setConversations(data);
      if (!activeConv && data.length > 0) setActiveConv(data[0]);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  }, []);

  useEffect(() => {
    loadConversations();
    api.get('/contacts').then((r) => setContacts(r.data.filter((c) => c.id !== user.id))).catch(() => {});
  }, [loadConversations, user.id]);

  // Establish STOMP WebSocket connection
  useEffect(() => {
    const token = localStorage.getItem('hms_access_token');
    const wsProtocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const client = new Client({
      brokerURL: `${wsProtocol}://${window.location.host}/ws`,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 4000,
      onConnect: () => setConnected(true),
      onDisconnect: () => setConnected(false),
      onWebSocketClose: () => setConnected(false),
    });
    client.activate();
    clientRef.current = client;
    return () => {
      client.deactivate();
      clientRef.current = null;
    };
  }, []);

  // Load history + subscribe to active conversation topic
  useEffect(() => {
    if (!activeConv) return;
    api.get(`/chat/conversations/${activeConv.id}/messages`)
      .then((r) => {
        setMessages(r.data);
        setConversations((prev) => prev.map((c) => c.id === activeConv.id ? { ...c, unreadCount: 0 } : c));
      })
      .catch((err) => toast.error(getErrMsg(err)));

    if (subRef.current) {
      subRef.current.unsubscribe();
      subRef.current = null;
    }

    if (clientRef.current?.connected) {
      subRef.current = clientRef.current.subscribe(`/topic/chat/${activeConv.id}`, (frame) => {
        try {
          const msg = JSON.parse(frame.body);
          setMessages((prev) => (prev.some((m) => m.id === msg.id) ? prev : [...prev, msg]));
          setConversations((prev) => prev.map((c) =>
            c.id === activeConv.id ? { ...c, lastMessagePreview: msg.body, lastMessageAt: msg.sentAt } : c));
        } catch {
          /* ignore */
        }
      });
    }
  }, [activeConv?.id, connected]);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length]);

  const sendMessage = async (e) => {
    e.preventDefault();
    const text = draft.trim();
    if (!text || !activeConv) return;
    setDraft('');

    if (clientRef.current?.connected) {
      clientRef.current.publish({
        destination: `/app/chat/${activeConv.id}`,
        body: JSON.stringify({ body: text }),
      });
    } else {
      // Seamless REST fallback if socket is reconnecting
      try {
        const { data } = await api.post(`/chat/conversations/${activeConv.id}/messages`, { body: text });
        setMessages((prev) => [...prev, data]);
      } catch (err) {
        toast.error(getErrMsg(err));
      }
    }
  };

  const startConversation = async (targetUserId, subject) => {
    try {
      const { data } = await api.post('/chat/conversations', { targetUserId, subject });
      setConversations((prev) => prev.some((c) => c.id === data.id) ? prev : [data, ...prev]);
      setActiveConv(data);
      setShowNew(false);
    } catch (err) {
      toast.error(getErrMsg(err));
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Real-Time Chat</h1>
          <p>Instant messaging between patients and hospital staff via Spring STOMP WebSocket.</p>
        </div>
        <div className="row">
          <span className={`badge ${connected ? 'badge-success' : 'badge-warning'}`}>
            {connected ? <Wifi size={12} /> : <WifiOff size={12} />} {connected ? 'Live' : 'Reconnecting'}
          </span>
          <button className="btn btn-primary" onClick={() => setShowNew(true)}>
            <MessageSquarePlus size={16} /> New Chat
          </button>
        </div>
      </div>

      <div className="chat-layout">
        <div className="chat-list">
          <div style={{ padding: '12px 14px', borderBottom: '1px solid var(--border)', fontWeight: 700, fontSize: '0.85rem' }}>
            Conversations ({conversations.length})
          </div>
          <div style={{ overflowY: 'auto', flex: 1 }}>
            {conversations.length === 0 ? (
              <div className="empty">Start a new conversation with a doctor or staff member.</div>
            ) : (
              conversations.map((c) => (
                <div
                  key={c.id}
                  className={`chat-item ${activeConv?.id === c.id ? 'active' : ''}`}
                  onClick={() => setActiveConv(c)}
                >
                  <div className="row-between">
                    <div className="row" style={{ gap: 9, minWidth: 0 }}>
                      <div className="avatar" style={{ width: 32, height: 32, fontSize: '0.75rem' }}>{initials(c.otherUserName)}</div>
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontWeight: 700, fontSize: '0.86rem', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{c.otherUserName}</div>
                        <div className="muted" style={{ fontSize: '0.72rem' }}>{c.subject}</div>
                      </div>
                    </div>
                    {c.unreadCount > 0 && <span className="nav-badge">{c.unreadCount}</span>}
                  </div>
                  {c.lastMessagePreview && (
                    <div className="muted" style={{ fontSize: '0.76rem', marginTop: 6, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                      {c.lastMessagePreview}
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
        </div>

        <div className="chat-thread">
          {!activeConv ? (
            <div className="empty" style={{ margin: 'auto' }}>Select a conversation or start a new chat.</div>
          ) : (
            <>
              <div style={{ padding: '13px 18px', borderBottom: '1px solid var(--border)', background: '#fff' }}>
                <div style={{ fontWeight: 700 }}>{activeConv.otherUserName}</div>
                <div className="muted">{activeConv.subject} • {activeConv.otherUserEmail}</div>
              </div>

              <div className="chat-messages">
                {messages.map((m) => {
                  const mine = m.senderId === user.id;
                  return (
                    <div key={m.id} className={`msg-bubble ${mine ? 'mine' : 'theirs'}`}>
                      <div>{m.body}</div>
                      <div className="msg-meta">{mine ? 'You' : m.senderName} • {formatDateTime(m.sentAt)}</div>
                    </div>
                  );
                })}
                <div ref={bottomRef} />
              </div>

              <form onSubmit={sendMessage} style={{ padding: 12, borderTop: '1px solid var(--border)', display: 'flex', gap: 10, background: '#fff' }}>
                <input
                  className="input"
                  placeholder="Type a message..."
                  value={draft}
                  onChange={(e) => setDraft(e.target.value)}
                />
                <button className="btn btn-primary" type="submit" disabled={!draft.trim()}>
                  <Send size={15} /> Send
                </button>
              </form>
            </>
          )}
        </div>
      </div>

      {showNew && <NewChatModal contacts={contacts} onClose={() => setShowNew(false)} onStart={startConversation} />}
    </div>
  );
}

function NewChatModal({ contacts, onClose, onStart }) {
  const [targetId, setTargetId] = useState(contacts[0]?.id || '');
  const [subject, setSubject] = useState('Care Consultation');
  return (
    <Modal title="Start Conversation" size="sm" onClose={onClose} footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><button className="btn btn-primary" disabled={!targetId} onClick={() => onStart(targetId, subject)}>Start Chat</button></>}>
      <div className="field" style={{ marginBottom: 12 }}>
        <label>Select Recipient</label>
        <select className="select" value={targetId} onChange={(e) => setTargetId(e.target.value)}>
          {contacts.map((c) => <option key={c.id} value={c.id}>{c.fullName} — {c.label}</option>)}
        </select>
      </div>
      <div className="field">
        <label>Topic / Subject</label>
        <input className="input" value={subject} onChange={(e) => setSubject(e.target.value)} />
      </div>
    </Modal>
  );
}

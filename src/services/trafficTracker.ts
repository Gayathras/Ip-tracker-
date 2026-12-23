import { ConnectionType } from '../types/network';

export interface DailyUsageRecord {
  dateKey: string; // YYYY-MM-DD
  wifiRx: number;
  wifiTx: number;
  mobileRx: number;
  mobileTx: number;
}

export interface LiveTrafficSnapshot {
  rxBytesPerSec: number;
  txBytesPerSec: number;
  sessionRx: number;
  sessionTx: number;
  todayRecord: DailyUsageRecord;
  history: DailyUsageRecord[];
}

const STORAGE_KEY = 'ipfinder_data_usage_v1';

function todayKey(): string {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function formatSpeedRate(bytesPerSec: number): string {
  if (bytesPerSec < 1024) return `${Math.max(0, Math.round(bytesPerSec))} B/s`;
  const kb = bytesPerSec / 1024;
  if (kb < 1024) return `${kb < 10 ? kb.toFixed(1) : Math.round(kb)} KB/s`;
  const mb = kb / 1024;
  return `${mb < 10 ? mb.toFixed(2) : mb.toFixed(1)} MB/s`;
}

export function formatDataBytes(bytes: number): string {
  if (bytes < 1024) return `${Math.max(0, Math.round(bytes))} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(kb < 10 ? 1 : 0)} KB`;
  const mb = kb / 1024;
  if (mb < 1024) return `${mb.toFixed(mb < 10 ? 1 : 1)} MB`;
  const gb = mb / 1024;
  return `${gb.toFixed(2)} GB`;
}

class TrafficTracker {
  private history: DailyUsageRecord[] = [];
  private sessionRx = 0;
  private sessionTx = 0;
  private pendingRx = 0;
  private pendingTx = 0;
  private lastRxRate = 0;
  private lastTxRate = 0;
  private connectionType: ConnectionType = 'Wi-Fi';
  private listeners = new Set<(snap: LiveTrafficSnapshot) => void>();
  private timerId: number | null = null;
  private lastSaveAt = 0;

  constructor() {
    this.load();
    this.startLoop();
  }

  private load() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) {
        this.history = [];
        return;
      }
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) {
        this.history = parsed.filter(
          (r) => r && typeof r.dateKey === 'string',
        ) as DailyUsageRecord[];
      }
    } catch {
      this.history = [];
    }
  }

  private save() {
    try {
      const trimmed = this.history.slice(-60);
      this.history = trimmed;
      localStorage.setItem(STORAGE_KEY, JSON.stringify(trimmed));
    } catch {
      // ignore storage quota errors
    }
  }

  private getOrCreateToday(): DailyUsageRecord {
    const key = todayKey();
    let rec = this.history.find((r) => r.dateKey === key);
    if (!rec) {
      rec = { dateKey: key, wifiRx: 0, wifiTx: 0, mobileRx: 0, mobileTx: 0 };
      this.history.push(rec);
    }
    return rec;
  }

  public setConnectionType(type: ConnectionType) {
    this.connectionType = type;
  }

  public recordRx(bytes: number) {
    if (!Number.isFinite(bytes) || bytes <= 0) return;
    this.pendingRx += bytes;
    this.sessionRx += bytes;
    const rec = this.getOrCreateToday();
    if (this.connectionType === 'Cellular') {
      rec.mobileRx += bytes;
    } else {
      rec.wifiRx += bytes;
    }
  }

  public recordTx(bytes: number) {
    if (!Number.isFinite(bytes) || bytes <= 0) return;
    this.pendingTx += bytes;
    this.sessionTx += bytes;
    const rec = this.getOrCreateToday();
    if (this.connectionType === 'Cellular') {
      rec.mobileTx += bytes;
    } else {
      rec.wifiTx += bytes;
    }
  }

  public getSnapshot(): LiveTrafficSnapshot {
    const todayRecord = { ...this.getOrCreateToday() };
    return {
      rxBytesPerSec: this.lastRxRate,
      txBytesPerSec: this.lastTxRate,
      sessionRx: this.sessionRx,
      sessionTx: this.sessionTx,
      todayRecord,
      history: this.history.map((r) => ({ ...r })),
    };
  }

  public subscribe(listener: (snap: LiveTrafficSnapshot) => void): () => void {
    this.listeners.add(listener);
    listener(this.getSnapshot());
    return () => {
      this.listeners.delete(listener);
    };
  }

  public resetAll() {
    this.history = [];
    this.sessionRx = 0;
    this.sessionTx = 0;
    this.pendingRx = 0;
    this.pendingTx = 0;
    this.lastRxRate = 0;
    this.lastTxRate = 0;
    this.save();
    this.notify();
  }

  private notify() {
    const snap = this.getSnapshot();
    this.listeners.forEach((fn) => fn(snap));
  }

  private startLoop() {
    if (typeof window === 'undefined' || this.timerId !== null) return;
    this.timerId = window.setInterval(() => {
      this.lastRxRate = this.pendingRx;
      this.lastTxRate = this.pendingTx;
      const hadActivity = this.pendingRx > 0 || this.pendingTx > 0;
      this.pendingRx = 0;
      this.pendingTx = 0;

      const now = Date.now();
      if (hadActivity && now - this.lastSaveAt > 2000) {
        this.save();
        this.lastSaveAt = now;
      }
      this.notify();
    }, 1000);
  }
}

export const trafficTracker = new TrafficTracker();

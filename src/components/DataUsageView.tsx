import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Activity,
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Bell,
  Smartphone,
  Trash2,
  Wifi,
} from 'lucide-react';
import {
  DailyUsageRecord,
  formatDataBytes,
  formatSpeedRate,
  LiveTrafficSnapshot,
  trafficTracker,
} from '../services/trafficTracker';
import { ConnectionType } from '../types/network';

interface DataUsageViewProps {
  connectionType: ConnectionType;
  showStatusBarMeter: boolean;
  dailyDataLimitMb: number;
  onToggleStatusBarMeter: (enabled: boolean) => void;
  onChangeDailyLimitMb: (mb: number) => void;
}

function getLast7DateKeys(): Array<{ key: string; label: string }> {
  const out: Array<{ key: string; label: string }> = [];
  const now = new Date();
  for (let i = 6; i >= 0; i--) {
    const d = new Date(now);
    d.setDate(now.getDate() - i);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    const label =
      i === 0
        ? 'Today'
        : d.toLocaleDateString(undefined, { weekday: 'short' }).slice(0, 3);
    out.push({ key: `${y}-${m}-${day}`, label });
  }
  return out;
}

function sumRecord(r?: DailyUsageRecord): { wifi: number; mobile: number; total: number } {
  if (!r) return { wifi: 0, mobile: 0, total: 0 };
  const wifi = r.wifiRx + r.wifiTx;
  const mobile = r.mobileRx + r.mobileTx;
  return { wifi, mobile, total: wifi + mobile };
}

export const DataUsageView: React.FC<DataUsageViewProps> = ({
  connectionType,
  showStatusBarMeter,
  dailyDataLimitMb,
  onToggleStatusBarMeter,
  onChangeDailyLimitMb,
}) => {
  const [snap, setSnap] = useState<LiveTrafficSnapshot>(() => trafficTracker.getSnapshot());
  const [confirmReset, setConfirmReset] = useState(false);
  const rxHistoryRef = useRef<number[]>(Array(24).fill(0));
  const txHistoryRef = useRef<number[]>(Array(24).fill(0));

  useEffect(() => {
    return trafficTracker.subscribe((next) => {
      rxHistoryRef.current = [...rxHistoryRef.current.slice(-23), next.rxBytesPerSec];
      txHistoryRef.current = [...txHistoryRef.current.slice(-23), next.txBytesPerSec];
      setSnap(next);
    });
  }, []);

  const days7 = useMemo(() => getLast7DateKeys(), []);

  const stats = useMemo(() => {
    const map = new Map<string, DailyUsageRecord>();
    snap.history.forEach((r) => map.set(r.dateKey, r));

    const today = sumRecord(snap.todayRecord);
    let weekWifi = 0;
    let weekMobile = 0;
    const bars = days7.map(({ key, label }) => {
      const s = sumRecord(map.get(key));
      weekWifi += s.wifi;
      weekMobile += s.mobile;
      return { key, label, ...s };
    });

    let allWifi = 0;
    let allMobile = 0;
    snap.history.forEach((r) => {
      allWifi += r.wifiRx + r.wifiTx;
      allMobile += r.mobileRx + r.mobileTx;
    });

    const maxBar = Math.max(1024 * 1024, ...bars.map((b) => b.total));
    return {
      today,
      week: { wifi: weekWifi, mobile: weekMobile, total: weekWifi + weekMobile },
      all: { wifi: allWifi, mobile: allMobile, total: allWifi + allMobile },
      bars,
      maxBar,
    };
  }, [snap, days7]);

  const limitBytes = Math.max(1, dailyDataLimitMb) * 1024 * 1024;
  const limitPct = Math.min(100, (stats.today.total / limitBytes) * 100);
  const isNearLimit = limitPct >= 80;
  const isOverLimit = stats.today.total >= limitBytes;

  // Live speed sparkline SVG
  const sparkW = 300;
  const sparkH = 58;
  const rxArr = rxHistoryRef.current;
  const txArr = txHistoryRef.current;
  const sparkMax = Math.max(1024, ...rxArr, ...txArr);
  const buildPath = (arr: number[]) =>
    arr
      .map((val, i) => {
        const x = (i / Math.max(1, arr.length - 1)) * sparkW;
        const y = sparkH - 6 - Math.min(1, val / sparkMax) * (sparkH - 12);
        return `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
      })
      .join(' ');

  const handleReset = () => {
    if (!confirmReset) {
      setConfirmReset(true);
      window.setTimeout(() => setConfirmReset(false), 3000);
      return;
    }
    trafficTracker.resetAll();
    rxHistoryRef.current = Array(24).fill(0);
    txHistoryRef.current = Array(24).fill(0);
    setConfirmReset(false);
  };

  return (
    <div className="space-y-4">
      {/* Live Status Bar Meter Toggle + Real-Time Rate Cards */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              Live speed meter
            </h3>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              Shows real-time download &amp; upload speed right in the top bar.
            </p>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={showStatusBarMeter}
            aria-label="Toggle live speed meter in top bar"
            onClick={() => onToggleStatusBarMeter(!showStatusBarMeter)}
            className={`relative w-11 h-6 rounded-full transition-colors shrink-0 ${
              showStatusBarMeter ? 'bg-[#10B981]' : 'bg-slate-300 dark:bg-slate-700'
            }`}
          >
            <span
              className={`absolute top-0.5 left-0.5 w-5 h-5 rounded-full bg-white shadow transition-transform ${
                showStatusBarMeter ? 'translate-x-5' : 'translate-x-0'
              }`}
            />
          </button>
        </div>

        <div className="grid grid-cols-2 gap-2.5">
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5">
            <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
              <ArrowDown className="w-3.5 h-3.5 text-emerald-500" />
              <span>Download</span>
            </div>
            <div className="mt-1 font-mono tabular-nums text-xl font-bold text-slate-900 dark:text-white">
              {formatSpeedRate(snap.rxBytesPerSec)}
            </div>
            <div className="mt-0.5 text-[11px] font-mono text-slate-400 dark:text-slate-500">
              Session {formatDataBytes(snap.sessionRx)}
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5">
            <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
              <ArrowUp className="w-3.5 h-3.5 text-blue-500" />
              <span>Upload</span>
            </div>
            <div className="mt-1 font-mono tabular-nums text-xl font-bold text-slate-900 dark:text-white">
              {formatSpeedRate(snap.txBytesPerSec)}
            </div>
            <div className="mt-0.5 text-[11px] font-mono text-slate-400 dark:text-slate-500">
              Session {formatDataBytes(snap.sessionTx)}
            </div>
          </div>
        </div>

        {/* Live Sparkline */}
        <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3 space-y-1.5">
          <div className="flex items-center justify-between text-[11px] text-slate-400 dark:text-slate-500">
            <span className="inline-flex items-center gap-1">
              <Activity className="w-3 h-3" />
              Live transfer rate
            </span>
            <span className="font-mono tabular-nums">
              Peak {formatSpeedRate(sparkMax)}
            </span>
          </div>
          <svg viewBox={`0 0 ${sparkW} ${sparkH}`} className="w-full h-[58px] overflow-visible">
            <line
              x1="0"
              x2={sparkW}
              y1={sparkH - 6}
              y2={sparkH - 6}
              stroke="currentColor"
              className="text-slate-200 dark:text-slate-800"
              strokeWidth="1"
            />
            <path
              d={buildPath(rxArr)}
              fill="none"
              stroke="#10B981"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
            <path
              d={buildPath(txArr)}
              fill="none"
              stroke="#3B82F6"
              strokeWidth="1.75"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
        </div>
      </section>

      {/* Usage Totals: Today / 7 Days / All Time */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Data usage summary
          </h3>
          <span className="inline-flex items-center gap-1 text-[11px] font-medium text-slate-500 dark:text-slate-400">
            {connectionType === 'Wi-Fi' ? (
              <Wifi className="w-3.5 h-3.5 text-emerald-500" />
            ) : (
              <Smartphone className="w-3.5 h-3.5 text-amber-500" />
            )}
            <span>{connectionType}</span>
          </span>
        </div>

        <div className="grid grid-cols-3 gap-2.5">
          {[
            { label: 'Today', total: stats.today.total, wifi: stats.today.wifi, mobile: stats.today.mobile },
            { label: '7 days', total: stats.week.total, wifi: stats.week.wifi, mobile: stats.week.mobile },
            { label: 'All time', total: stats.all.total, wifi: stats.all.wifi, mobile: stats.all.mobile },
          ].map((item) => (
            <div
              key={item.label}
              className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3"
            >
              <div className="text-[11px] text-slate-500 dark:text-slate-400">{item.label}</div>
              <div className="mt-1 font-mono tabular-nums text-sm sm:text-base font-bold text-slate-900 dark:text-white">
                {formatDataBytes(item.total)}
              </div>
              <div className="mt-1 text-[10px] font-mono text-slate-400 dark:text-slate-500 truncate">
                W {formatDataBytes(item.wifi)}
              </div>
              <div className="text-[10px] font-mono text-slate-400 dark:text-slate-500 truncate">
                M {formatDataBytes(item.mobile)}
              </div>
            </div>
          ))}
        </div>

        {/* 7-Day Stacked Bar Chart */}
        <div className="pt-2 space-y-2">
          <div className="flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400">
            <span>Last 7 days</span>
            <div className="flex items-center gap-3 font-mono">
              <span className="inline-flex items-center gap-1">
                <span className="w-2 h-2 rounded-sm bg-emerald-500" />
                Wi-Fi
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="w-2 h-2 rounded-sm bg-amber-500" />
                Mobile
              </span>
            </div>
          </div>

          <div className="grid grid-cols-7 gap-2 items-end h-28 pt-2">
            {stats.bars.map((bar) => {
              const wifiH = Math.round((bar.wifi / stats.maxBar) * 84);
              const mobH = Math.round((bar.mobile / stats.maxBar) * 84);
              return (
                <div key={bar.key} className="flex flex-col items-center gap-1.5">
                  <div className="w-full max-w-[26px] h-[84px] rounded-lg bg-slate-100 dark:bg-slate-800/70 overflow-hidden flex flex-col justify-end">
                    {bar.mobile > 0 && (
                      <div
                        className="w-full bg-amber-500 transition-all duration-300"
                        style={{ height: `${Math.max(2, mobH)}px` }}
                        title={`Mobile: ${formatDataBytes(bar.mobile)}`}
                      />
                    )}
                    {bar.wifi > 0 && (
                      <div
                        className="w-full bg-emerald-500 transition-all duration-300"
                        style={{ height: `${Math.max(2, wifiH)}px` }}
                        title={`Wi-Fi: ${formatDataBytes(bar.wifi)}`}
                      />
                    )}
                  </div>
                  <span className="text-[10px] font-mono text-slate-500 dark:text-slate-400">
                    {bar.label}
                  </span>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* Daily Data Cap Alert */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-3.5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-slate-100">
            <Bell className="w-4 h-4 text-slate-500 dark:text-slate-400" />
            <span>Daily usage limit</span>
          </div>
          <span className="font-mono tabular-nums text-xs font-semibold text-slate-900 dark:text-slate-100">
            {dailyDataLimitMb >= 1024
              ? `${(dailyDataLimitMb / 1024).toFixed(1)} GB`
              : `${dailyDataLimitMb} MB`}
          </span>
        </div>

        <div className="w-full h-2 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
          <div
            className={`h-full rounded-full transition-all duration-300 ${
              isOverLimit ? 'bg-rose-500' : isNearLimit ? 'bg-amber-500' : 'bg-emerald-500'
            }`}
            style={{ width: `${limitPct}%` }}
          />
        </div>

        <div className="flex items-center justify-between text-[11px] font-mono text-slate-500 dark:text-slate-400">
          <span>{formatDataBytes(stats.today.total)} used today</span>
          <span>{limitPct.toFixed(0)}%</span>
        </div>

        {isNearLimit && (
          <div
            className={`rounded-2xl border px-3 py-2 flex items-start gap-2 text-xs ${
              isOverLimit
                ? 'bg-rose-50 dark:bg-rose-950/40 border-rose-200/80 dark:border-rose-900 text-rose-700 dark:text-rose-300'
                : 'bg-amber-50 dark:bg-amber-950/30 border-amber-200/80 dark:border-amber-900/70 text-amber-800 dark:text-amber-300'
            }`}
          >
            <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>
              {isOverLimit
                ? 'Daily data limit reached.'
                : 'Approaching your daily data limit.'}
            </span>
          </div>
        )}

        <input
          type="range"
          min={50}
          max={5120}
          step={50}
          value={dailyDataLimitMb}
          onChange={(e) => onChangeDailyLimitMb(Number(e.target.value))}
          aria-label="Daily data usage limit in megabytes"
          className="w-full accent-[#111111] dark:accent-white cursor-pointer"
        />
        <div className="flex items-center justify-between">
          <span className="text-[11px] text-slate-400 dark:text-slate-500">
            50 MB – 5 GB
          </span>
          <button
            type="button"
            onClick={handleReset}
            className={`px-3 py-1.5 rounded-full border text-xs font-medium inline-flex items-center gap-1.5 transition-colors ${
              confirmReset
                ? 'bg-rose-600 border-rose-600 text-white'
                : 'border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:text-rose-600'
            }`}
          >
            <Trash2 className="w-3.5 h-3.5" />
            <span>{confirmReset ? 'Tap again to reset' : 'Reset stats'}</span>
          </button>
        </div>
      </section>

      {/* Honest Platform Note */}
      <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#12151D] border border-slate-200/70 dark:border-slate-800 px-4 py-3 text-[11px] text-slate-500 dark:text-slate-400 leading-relaxed">
        In the web preview, this meter tracks data transferred by in-app tests (speed test, video test, data waster). On Android, the app runs a live speed meter directly inside the OS status bar and tracks total system-wide Wi-Fi &amp; mobile data usage.
      </div>
    </div>
  );
};

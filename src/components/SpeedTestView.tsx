import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowDown,
  ArrowUp,
  Gauge,
  Play,
  Share2,
  Square,
  Timer,
  Trash2,
} from 'lucide-react';
import { runSpeedTest } from '../services/networkApi';
import { ConnectionType, SpeedTestProgress, SpeedTestResult } from '../types/network';
import { formatRelativeTime } from '../utils/subnet';

interface SpeedTestViewProps {
  connectionType: ConnectionType;
  history: SpeedTestResult[];
  onSaveResult: (result: SpeedTestResult) => void;
  onClearHistory: () => void;
  onShareText: (text: string) => void;
}

const INITIAL_PROGRESS: SpeedTestProgress = {
  phase: 'idle',
  progress: 0,
  currentMbps: 0,
  pingMs: null,
  jitterMs: null,
  downloadMbps: null,
  uploadMbps: null,
  downloadCurve: [],
  uploadCurve: [],
  serverLabel: 'Cloudflare Edge',
};

function computeGaugeScale(mbps: number): number {
  if (mbps <= 10) return 10;
  if (mbps <= 25) return 25;
  if (mbps <= 50) return 50;
  if (mbps <= 100) return 100;
  if (mbps <= 250) return 250;
  if (mbps <= 500) return 500;
  return 1000;
}

const PHASE_LABELS: Record<SpeedTestProgress['phase'], string> = {
  idle: 'Ready to test',
  ping: 'Measuring ping & jitter',
  download: 'Testing download',
  upload: 'Testing upload',
  complete: 'Test complete',
  cancelled: 'Test stopped',
  error: 'Test failed',
};

const SPEED_DURATION_KEY = 'ipfinder_speed_duration_sec_v1';

function loadSavedDuration(): number {
  try {
    const raw = Number(localStorage.getItem(SPEED_DURATION_KEY));
    if (Number.isFinite(raw) && raw >= 3 && raw <= 60) return Math.round(raw);
  } catch {
    // ignore
  }
  return 8;
}

export const SpeedTestView: React.FC<SpeedTestViewProps> = ({
  connectionType,
  history,
  onSaveResult,
  onClearHistory,
  onShareText,
}) => {
  const [state, setState] = useState<SpeedTestProgress>(INITIAL_PROGRESS);
  const [durationSec, setDurationSec] = useState<number>(loadSavedDuration);
  const abortRef = useRef<AbortController | null>(null);

  const isRunning =
    state.phase === 'ping' || state.phase === 'download' || state.phase === 'upload';

  useEffect(() => {
    try {
      localStorage.setItem(SPEED_DURATION_KEY, String(durationSec));
    } catch {
      // ignore
    }
  }, [durationSec]);

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const handleStart = async () => {
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;
    setState({ ...INITIAL_PROGRESS, phase: 'ping', progress: 0.02 });

    await runSpeedTest(
      controller.signal,
      (update) => {
        setState(update);
        if (
          update.phase === 'complete' &&
          update.downloadMbps !== null &&
          update.pingMs !== null
        ) {
          onSaveResult({
            id: `${Date.now()}`,
            downloadMbps: update.downloadMbps,
            uploadMbps: update.uploadMbps ?? 0,
            pingMs: update.pingMs,
            jitterMs: update.jitterMs ?? 0,
            serverLabel: update.serverLabel,
            connectionType,
            timestamp: Date.now(),
            durationSec,
          });
        }
      },
      durationSec,
    );
  };

  const handleStop = () => {
    abortRef.current?.abort();
  };

  const handleShare = () => {
    const dl = state.downloadMbps !== null ? `${state.downloadMbps} Mbps` : '—';
    const ul = state.uploadMbps !== null ? `${state.uploadMbps} Mbps` : '—';
    const ping = state.pingMs !== null ? `${state.pingMs} ms` : '—';
    const jit = state.jitterMs !== null ? `${state.jitterMs} ms` : '—';
    onShareText(
      `IP Finder Speed Test (${connectionType})\nDownload: ${dl}\nUpload: ${ul}\nPing: ${ping} (Jitter ${jit})\nServer: ${state.serverLabel}`,
    );
  };

  const maxCurve = Math.max(
    10,
    state.currentMbps,
    ...(state.downloadCurve.length ? state.downloadCurve : [0]),
    ...(state.uploadCurve.length ? state.uploadCurve : [0]),
  );
  const scaleMax = computeGaugeScale(maxCurve);

  const gaugeColor =
    state.phase === 'upload'
      ? '#3B82F6'
      : state.phase === 'ping'
        ? '#F59E0B'
        : state.phase === 'error'
          ? '#EF4444'
          : '#10B981';

  // Radial gauge arc (240° sweep)
  const radius = 84;
  const cx = 110;
  const cy = 104;
  const startAngle = 150;
  const sweepAngle = 240;

  const polar = (deg: number) => {
    const rad = (deg * Math.PI) / 180;
    return {
      x: cx + radius * Math.cos(rad),
      y: cy + radius * Math.sin(rad),
    };
  };

  const arcPath = (start: number, end: number) => {
    const s = polar(start);
    const e = polar(end);
    const largeArc = end - start > 180 ? 1 : 0;
    return `M ${s.x.toFixed(2)} ${s.y.toFixed(2)} A ${radius} ${radius} 0 ${largeArc} 1 ${e.x.toFixed(2)} ${e.y.toFixed(2)}`;
  };

  const displayMbps =
    state.phase === 'complete' ? (state.downloadMbps ?? 0) : state.currentMbps;
  const fillFrac = Math.max(0, Math.min(1, displayMbps / scaleMax));
  const fillEnd = startAngle + sweepAngle * Math.max(0.008, fillFrac);

  // Dual throughput curve SVG
  const chartW = 320;
  const chartH = 74;
  const buildCurve = (arr: number[]) => {
    if (arr.length < 2) return '';
    return arr
      .map((val, i) => {
        const x = (i / (arr.length - 1)) * chartW;
        const y = chartH - 8 - Math.min(1, val / scaleMax) * (chartH - 16);
        return `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
      })
      .join(' ');
  };

  const dlPath = buildCurve(state.downloadCurve);
  const ulPath = buildCurve(state.uploadCurve);

  return (
    <div className="space-y-4">
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-5">
        {/* Top Row */}
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-xs font-medium text-slate-600 dark:text-slate-300">
            <Gauge className="w-4 h-4 text-slate-500 dark:text-slate-400" />
            <span>{state.serverLabel}</span>
            <span aria-hidden="true">·</span>
            <span>{connectionType}</span>
          </div>
          <span className="font-mono text-[11px] text-slate-400 dark:text-slate-500">
            Scale {scaleMax} Mbps
          </span>
        </div>

        {/* Speedometer Gauge */}
        <div className="flex flex-col items-center">
          <div className="relative w-[240px] h-[184px]">
            <svg viewBox="0 0 220 175" className="w-full h-full overflow-visible" aria-hidden="true">
              <path
                d={arcPath(startAngle, startAngle + sweepAngle)}
                fill="none"
                stroke="currentColor"
                className="text-slate-200/90 dark:text-slate-800"
                strokeWidth="13"
                strokeLinecap="round"
              />
              {(isRunning || state.phase === 'complete') && displayMbps > 0 && (
                <path
                  d={arcPath(startAngle, fillEnd)}
                  fill="none"
                  stroke={gaugeColor}
                  strokeWidth="13"
                  strokeLinecap="round"
                  style={{ transition: 'd 180ms ease-out, stroke 250ms ease' }}
                />
              )}
              {/* Scale tick labels */}
              {[0, 0.25, 0.5, 0.75, 1].map((frac) => {
                const ang = startAngle + sweepAngle * frac;
                const rad = (ang * Math.PI) / 180;
                const tx = cx + (radius - 22) * Math.cos(rad);
                const ty = cy + (radius - 22) * Math.sin(rad);
                return (
                  <text
                    key={frac}
                    x={tx}
                    y={ty}
                    textAnchor="middle"
                    dominantBaseline="middle"
                    className="fill-slate-400 dark:fill-slate-500 font-mono text-[9px]"
                  >
                    {Math.round(scaleMax * frac)}
                  </text>
                );
              })}
            </svg>

            <div className="absolute inset-0 flex flex-col items-center justify-center pt-6">
              <div className="font-mono tabular-nums text-[40px] leading-none font-bold text-slate-900 dark:text-white tracking-tight">
                {state.phase === 'ping' && state.pingMs !== null
                  ? state.pingMs.toFixed(0)
                  : displayMbps > 0
                    ? displayMbps.toFixed(1)
                    : '0.0'}
              </div>
              <div className="mt-1 text-xs font-mono text-slate-500 dark:text-slate-400">
                {state.phase === 'ping' ? 'ms' : 'Mbps'}
              </div>
              <div className="mt-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
                {PHASE_LABELS[state.phase]}
                {(state.phase === 'download' || state.phase === 'upload') && (
                  <span className="font-mono tabular-nums ml-1">
                    ·{' '}
                    {Math.max(
                      0,
                      Math.ceil(
                        durationSec *
                          (1 -
                            Math.min(
                              1,
                              state.phase === 'download'
                                ? (state.progress - 0.18) / 0.41
                                : (state.progress - 0.61) / 0.37,
                            )),
                      ),
                    )}
                    s
                  </span>
                )}
              </div>
            </div>
          </div>

          {/* Progress Bar */}
          {isRunning && (
            <div className="w-full max-w-[260px] h-1.5 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden mt-1">
              <div
                className="h-full rounded-full transition-all duration-200"
                style={{
                  width: `${Math.round(state.progress * 100)}%`,
                  backgroundColor: gaugeColor,
                }}
              />
            </div>
          )}
        </div>

        {/* Error / Partial Warning Alert */}
        {state.phase === 'error' && state.errorMessage && (
          <div className="rounded-2xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200/80 dark:border-rose-900 px-3.5 py-2.5 flex items-start gap-2 text-xs text-rose-700 dark:text-rose-300">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{state.errorMessage}</span>
          </div>
        )}
        {state.phase === 'complete' && state.errorMessage && (
          <div className="rounded-2xl bg-amber-50 dark:bg-amber-950/30 border border-amber-200/80 dark:border-amber-900/70 px-3.5 py-2.5 flex items-start gap-2 text-xs text-amber-800 dark:text-amber-300">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{state.errorMessage}</span>
          </div>
        )}

        {/* Custom Test Duration Timer */}
        <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5 space-y-2.5">
          <div className="flex items-center justify-between gap-2 text-xs">
            <span className="inline-flex items-center gap-1.5 font-medium text-slate-700 dark:text-slate-200">
              <Timer className="w-3.5 h-3.5 text-slate-500 dark:text-slate-400" />
              <span>Custom test timer</span>
            </span>
            <span className="font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
              {durationSec}s / phase
            </span>
          </div>
          <div className="grid grid-cols-4 gap-1.5">
            {[5, 10, 15, 30].map((sec) => (
              <button
                key={sec}
                type="button"
                disabled={isRunning}
                onClick={() => setDurationSec(sec)}
                className={`min-h-[34px] rounded-xl border text-xs font-mono font-semibold transition-colors disabled:opacity-50 ${
                  durationSec === sec
                    ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                    : 'bg-white dark:bg-[#161922] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
                }`}
              >
                {sec}s
              </button>
            ))}
          </div>
          <input
            type="range"
            min={3}
            max={60}
            step={1}
            disabled={isRunning}
            value={durationSec}
            onChange={(e) => setDurationSec(Number(e.target.value))}
            aria-label="Custom speed test duration per phase in seconds"
            className="w-full accent-[#111111] dark:accent-white disabled:opacity-50 cursor-pointer"
          />
          <div className="flex justify-between text-[10px] font-mono text-slate-400 dark:text-slate-500">
            <span>3s</span>
            <span>Est. total ~{durationSec * 2 + 2}s</span>
            <span>60s</span>
          </div>
        </div>

        {/* 4 Metric Readouts */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="flex items-center gap-1 text-[11px] text-slate-500 dark:text-slate-400">
              <ArrowDown className="w-3.5 h-3.5 text-emerald-500" />
              <span>Download</span>
            </div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.downloadMbps !== null ? state.downloadMbps.toFixed(1) : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">Mbps</span>
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="flex items-center gap-1 text-[11px] text-slate-500 dark:text-slate-400">
              <ArrowUp className="w-3.5 h-3.5 text-blue-500" />
              <span>Upload</span>
            </div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.uploadMbps !== null ? state.uploadMbps.toFixed(1) : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">Mbps</span>
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Ping</div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.pingMs !== null ? state.pingMs.toFixed(1) : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">ms</span>
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Jitter</div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.jitterMs !== null ? state.jitterMs.toFixed(1) : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">ms</span>
            </div>
          </div>
        </div>

        {/* Live Throughput Curve */}
        {(dlPath || ulPath) && (
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5 space-y-2">
            <div className="flex items-center justify-between text-[11px] text-slate-400 dark:text-slate-500">
              <span>Throughput profile</span>
              <div className="flex items-center gap-3 font-mono">
                <span className="inline-flex items-center gap-1">
                  <span className="w-2 h-0.5 rounded bg-emerald-500" />
                  DL
                </span>
                <span className="inline-flex items-center gap-1">
                  <span className="w-2 h-0.5 rounded bg-blue-500" />
                  UL
                </span>
              </div>
            </div>
            <svg viewBox={`0 0 ${chartW} ${chartH}`} className="w-full h-[74px] overflow-visible">
              {[0.33, 0.66].map((f) => (
                <line
                  key={f}
                  x1="0"
                  x2={chartW}
                  y1={chartH * f}
                  y2={chartH * f}
                  stroke="currentColor"
                  className="text-slate-200 dark:text-slate-800"
                  strokeDasharray="3 4"
                  strokeWidth="1"
                />
              ))}
              {dlPath && (
                <path
                  d={dlPath}
                  fill="none"
                  stroke="#10B981"
                  strokeWidth="2.2"
                  strokeLinejoin="round"
                  strokeLinecap="round"
                />
              )}
              {ulPath && (
                <path
                  d={ulPath}
                  fill="none"
                  stroke="#3B82F6"
                  strokeWidth="2.2"
                  strokeLinejoin="round"
                  strokeLinecap="round"
                />
              )}
            </svg>
          </div>
        )}

        {/* Controls */}
        <div className="flex items-center gap-2.5">
          {isRunning ? (
            <button
              type="button"
              onClick={handleStop}
              className="flex-1 min-h-[46px] px-5 rounded-full bg-rose-600 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 hover:bg-rose-700 transition-colors"
            >
              <Square className="w-3.5 h-3.5 fill-current" />
              <span>Stop test</span>
            </button>
          ) : (
            <button
              type="button"
              onClick={() => void handleStart()}
              className="flex-1 min-h-[46px] px-5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-semibold inline-flex items-center justify-center gap-2 hover:opacity-90 active:scale-[0.99] transition-all"
            >
              <Play className="w-4 h-4 fill-current" />
              <span>{state.phase === 'complete' ? 'Run again' : 'Start speed test'}</span>
            </button>
          )}
          {state.phase === 'complete' && (
            <button
              type="button"
              onClick={handleShare}
              className="min-h-[46px] px-5 rounded-full bg-white dark:bg-[#1E222E] border border-slate-200 dark:border-slate-700 text-slate-800 dark:text-slate-100 text-sm font-medium inline-flex items-center gap-2 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
            >
              <Share2 className="w-4 h-4" />
              <span>Share</span>
            </button>
          )}
        </div>
      </section>

      {/* Speed Test History */}
      {history.length > 0 && (
        <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Recent tests ({history.length})
            </h3>
            <button
              type="button"
              onClick={onClearHistory}
              className="text-xs font-medium text-slate-500 dark:text-slate-400 hover:text-rose-600 inline-flex items-center gap-1"
            >
              <Trash2 className="w-3.5 h-3.5" />
              <span>Clear</span>
            </button>
          </div>
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {history.map((item) => (
              <div
                key={item.id}
                className="py-2.5 flex items-center justify-between gap-3 text-xs"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-3 font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                    <span className="inline-flex items-center gap-0.5 text-emerald-600 dark:text-emerald-400">
                      <ArrowDown className="w-3 h-3" />
                      {item.downloadMbps.toFixed(1)}
                    </span>
                    <span className="inline-flex items-center gap-0.5 text-blue-600 dark:text-blue-400">
                      <ArrowUp className="w-3 h-3" />
                      {item.uploadMbps.toFixed(1)}
                    </span>
                    <span className="text-slate-500 dark:text-slate-400 font-normal">
                      {item.pingMs.toFixed(0)} ms
                    </span>
                  </div>
                  <div className="mt-0.5 text-[11px] text-slate-400 dark:text-slate-500">
                    {item.connectionType} · {item.serverLabel}
                  </div>
                </div>
                <span className="font-mono text-[11px] text-slate-400 dark:text-slate-500 shrink-0">
                  {formatRelativeTime(item.timestamp)}
                </span>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
};

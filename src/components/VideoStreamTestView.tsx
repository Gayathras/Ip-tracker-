import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Play,
  Share2,
  Square,
  Tv,
  XCircle,
} from 'lucide-react';
import { runVideoStreamTest } from '../services/networkApi';
import { ConnectionType, VideoQualityTier, VideoStreamProgress } from '../types/network';

interface VideoStreamTestViewProps {
  connectionType: ConnectionType;
  onShareText: (text: string) => void;
}

const TARGET_LINES: Array<{ tier: VideoQualityTier; label: string; mbps: number }> = [
  { tier: '4k', label: '4K (25 Mbps)', mbps: 25 },
  { tier: '1440p', label: '1440p (12 Mbps)', mbps: 12 },
  { tier: '1080p', label: '1080p (6 Mbps)', mbps: 6 },
  { tier: '720p', label: '720p (3 Mbps)', mbps: 3 },
];

const INITIAL_VIDEO: VideoStreamProgress = {
  status: 'idle',
  phaseLabel: 'Ready to test streaming',
  progress: 0,
  startupMs: null,
  sustainedMbps: null,
  minSegmentMbps: null,
  stabilityPct: null,
  rebufferRisk: null,
  maxQualityLabel: null,
  segmentMbps: [],
  checks: [],
};

export const VideoStreamTestView: React.FC<VideoStreamTestViewProps> = ({
  connectionType,
  onShareText,
}) => {
  const [state, setState] = useState<VideoStreamProgress>(INITIAL_VIDEO);
  const [targetTier, setTargetTier] = useState<VideoQualityTier>('4k');
  const abortRef = useRef<AbortController | null>(null);

  const isRunning = state.status === 'running';

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const handleStart = async () => {
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;
    setState({ ...INITIAL_VIDEO, status: 'running', phaseLabel: 'Starting stream test...' });
    await runVideoStreamTest(controller.signal, setState);
  };

  const handleStop = () => {
    abortRef.current?.abort();
  };

  const handleShare = () => {
    const report = [
      `IP Finder Video Streaming Test (${connectionType})`,
      `Max smooth quality: ${state.maxQualityLabel ?? '—'}`,
      `Sustained: ${state.sustainedMbps ?? '—'} Mbps (min ${state.minSegmentMbps ?? '—'} Mbps)`,
      `Startup delay: ${state.startupMs ?? '—'} ms`,
      `Stability: ${state.stabilityPct ?? '—'}% · Rebuffer risk: ${state.rebufferRisk ?? '—'}`,
    ].join('\n');
    onShareText(report);
  };

  const selectedRef = TARGET_LINES.find((t) => t.tier === targetTier) ?? TARGET_LINES[0];
  const barMax = Math.max(selectedRef.mbps * 1.25, 10, ...state.segmentMbps);
  const thresholdPct = Math.min(95, (selectedRef.mbps / barMax) * 100);

  return (
    <div className="space-y-4">
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-xs font-medium text-slate-600 dark:text-slate-300">
            <Tv className="w-4 h-4 text-slate-500 dark:text-slate-400" />
            <span>Adaptive video stream probe · {connectionType}</span>
          </div>
          <span className="font-mono text-[11px] text-slate-400 dark:text-slate-500">
            6 segments
          </span>
        </div>

        {/* Verdict Hero */}
        <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-4 text-center space-y-1.5">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
            {state.status === 'complete' ? 'Max smooth playback' : state.phaseLabel}
          </div>
          <div className="text-xl font-bold text-slate-900 dark:text-white">
            {state.maxQualityLabel ?? (state.sustainedMbps !== null ? `${state.sustainedMbps.toFixed(1)} Mbps` : 'Run test to check')}
          </div>
          {state.rebufferRisk && (
            <div
              className={`text-xs font-semibold ${
                state.rebufferRisk === 'None' || state.rebufferRisk === 'Low'
                  ? 'text-emerald-600 dark:text-emerald-400'
                  : state.rebufferRisk === 'Moderate'
                    ? 'text-amber-600 dark:text-amber-400'
                    : 'text-rose-600 dark:text-rose-400'
              }`}
            >
              Rebuffer risk: {state.rebufferRisk}
            </div>
          )}

          {isRunning && (
            <div className="pt-2 max-w-[260px] mx-auto">
              <div className="h-1.5 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
                <div
                  className="h-full rounded-full bg-emerald-500 transition-all duration-200"
                  style={{ width: `${Math.round(state.progress * 100)}%` }}
                />
              </div>
            </div>
          )}
        </div>

        {/* Key Streaming Stats */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Startup delay</div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.startupMs !== null ? state.startupMs : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">ms</span>
            </div>
          </div>
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Sustained</div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.sustainedMbps !== null ? state.sustainedMbps.toFixed(1) : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">Mbps</span>
            </div>
          </div>
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Lowest dip</div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.minSegmentMbps !== null ? state.minSegmentMbps.toFixed(1) : '—'}
              <span className="ml-1 text-[10px] font-normal text-slate-400">Mbps</span>
            </div>
          </div>
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Stability</div>
            <div className="mt-1 font-mono tabular-nums text-base font-bold text-slate-900 dark:text-white">
              {state.stabilityPct !== null ? state.stabilityPct : '—'}
              <span className="ml-0.5 text-[10px] font-normal text-slate-400">%</span>
            </div>
          </div>
        </div>

        {/* Segment Throughput Bar Chart */}
        {state.segmentMbps.length > 0 && (
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2 text-[11px]">
              <span className="text-slate-500 dark:text-slate-400 font-medium">
                Segment speed vs target
              </span>
              <div className="flex gap-1">
                {TARGET_LINES.map((t) => (
                  <button
                    key={t.tier}
                    type="button"
                    onClick={() => setTargetTier(t.tier)}
                    className={`px-2 py-0.5 rounded-full text-[10px] font-mono font-semibold transition-colors ${
                      targetTier === t.tier
                        ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111]'
                        : 'bg-white dark:bg-[#161922] text-slate-500 dark:text-slate-400 border border-slate-200 dark:border-slate-700'
                    }`}
                  >
                    {t.tier.toUpperCase()}
                  </button>
                ))}
              </div>
            </div>

            <div className="relative h-28 flex items-end gap-2 pt-3">
              {/* Target bitrate dashed threshold line */}
              <div
                className="absolute left-0 right-0 border-t border-dashed border-amber-500/80 pointer-events-none"
                style={{ bottom: `${thresholdPct}%` }}
              >
                <span className="absolute right-0 -top-4 text-[9px] font-mono text-amber-600 dark:text-amber-400 bg-[#F7F8FA] dark:bg-[#0E1015] px-1">
                  {selectedRef.label}
                </span>
              </div>

              {Array.from({ length: 6 }, (_, i) => {
                const val = state.segmentMbps[i];
                const hasVal = val !== undefined;
                const hPct = hasVal ? Math.max(8, Math.min(100, (val / barMax) * 100)) : 0;
                const ok = hasVal && val >= selectedRef.mbps;
                return (
                  <div key={i} className="flex-1 flex flex-col items-center justify-end h-full gap-1">
                    {hasVal ? (
                      <>
                        <div className="w-full flex-1 flex items-end justify-center">
                          <div
                            className={`w-full max-w-[36px] rounded-t-lg transition-all duration-300 ${
                              ok ? 'bg-emerald-500' : 'bg-amber-500'
                            }`}
                            style={{ height: `${hPct}%` }}
                          />
                        </div>
                        <span className="text-[10px] font-mono tabular-nums text-slate-600 dark:text-slate-300">
                          {val.toFixed(0)}
                        </span>
                      </>
                    ) : (
                      <>
                        <div className="w-full flex-1 flex items-end justify-center">
                          <div className="w-full max-w-[36px] h-1.5 rounded bg-slate-200 dark:bg-slate-800" />
                        </div>
                        <span className="text-[10px] font-mono text-slate-400">#{i + 1}</span>
                      </>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* Resolution Readiness Checklist */}
        {state.checks.length > 0 && (
          <div className="divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800 pt-1">
            {state.checks.map((c) => {
              const Icon =
                c.verdict === 'smooth'
                  ? CheckCircle2
                  : c.verdict === 'borderline'
                    ? AlertTriangle
                    : XCircle;
              const colorClass =
                c.verdict === 'smooth'
                  ? 'text-emerald-600 dark:text-emerald-400'
                  : c.verdict === 'borderline'
                    ? 'text-amber-600 dark:text-amber-400'
                    : 'text-rose-500 dark:text-rose-400';
              const label =
                c.verdict === 'smooth'
                  ? 'Smooth'
                  : c.verdict === 'borderline'
                    ? 'Borderline'
                    : 'Buffering';
              return (
                <div key={c.tier} className="py-2.5 flex items-center justify-between gap-3">
                  <div>
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {c.label} <span className="text-xs font-normal text-slate-500">· {c.resolution}</span>
                    </div>
                    <div className="text-[11px] font-mono text-slate-400 dark:text-slate-500">
                      Recommended ≥ {c.requiredMbps} Mbps
                    </div>
                  </div>
                  <div className={`inline-flex items-center gap-1.5 text-xs font-semibold ${colorClass}`}>
                    <Icon className="w-4 h-4" />
                    <span>{label}</span>
                  </div>
                </div>
              );
            })}
          </div>
        )}

        {state.status === 'error' && state.errorMessage && (
          <div className="rounded-2xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200/80 dark:border-rose-900 px-3.5 py-2.5 flex items-start gap-2 text-xs text-rose-700 dark:text-rose-300">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{state.errorMessage}</span>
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
              className="flex-1 min-h-[46px] px-5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-semibold inline-flex items-center justify-center gap-2 hover:opacity-90 transition-opacity"
            >
              <Play className="w-4 h-4 fill-current" />
              <span>{state.status === 'complete' ? 'Test again' : 'Start video test'}</span>
            </button>
          )}
          {state.status === 'complete' && (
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
    </div>
  );
};

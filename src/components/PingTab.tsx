import React, { useMemo, useState } from 'react';
import {
  Activity,
  Pause,
  Play,
  Plus,
  RefreshCw,
  Share2,
  SlidersHorizontal,
  Trash2,
  X,
} from 'lucide-react';
import { GlobalRegionNode, PingTarget } from '../types/network';
import { getLatencyTone } from '../utils/subnet';
import { SparklineBars } from './SparklineBars';

interface PingTabProps {
  targets: PingTarget[];
  globalRegions: GlobalRegionNode[];
  isPaused: boolean;
  onTogglePause: () => void;
  onPingNow: () => void;
  onAddTarget: (host: string) => void;
  onRemoveTarget: (id: string) => void;
  onRetestRegions: () => void;
  onOpenGlobalAnalysis?: () => void;
  onShareStats?: (summary: string) => void;
}

function computeFullStats(target: PingTarget) {
  const total = target.samples.length;
  const vals = target.samples
    .map((s) => s.latencyMs)
    .filter((v): v is number => v !== null);
  const lost = total - vals.length;
  const lossPct = total > 0 ? (lost / total) * 100 : 0;

  if (vals.length === 0) {
    return { min: null, avg: null, max: null, jitter: null, lossPct };
  }
  const min = Math.min(...vals);
  const max = Math.max(...vals);
  const avg = vals.reduce((acc, v) => acc + v, 0) / vals.length;
  let jitterSum = 0;
  for (let i = 1; i < vals.length; i++) {
    jitterSum += Math.abs(vals[i] - vals[i - 1]);
  }
  const jitter = vals.length > 1 ? jitterSum / (vals.length - 1) : 0;
  return { min, avg, max, jitter, lossPct };
}

export const PingTab: React.FC<PingTabProps> = ({
  targets,
  isPaused,
  onTogglePause,
  onPingNow,
  onAddTarget,
  onRemoveTarget,
  onOpenGlobalAnalysis,
  onShareStats,
}) => {
  const [selectedId, setSelectedId] = useState<string>(targets[0]?.id ?? '');
  const [showEditModal, setShowEditModal] = useState(false);
  const [customHost, setCustomHost] = useState('');

  const activeTarget = useMemo(
    () => targets.find((t) => t.id === selectedId) ?? targets[0],
    [targets, selectedId],
  );

  const otherTargets = useMemo(
    () => targets.filter((t) => t.id !== activeTarget?.id),
    [targets, activeTarget],
  );

  const stats = activeTarget
    ? computeFullStats(activeTarget)
    : { min: null, avg: null, max: null, jitter: null, lossPct: 0 };

  const handleAdd = (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = customHost.trim().replace(/^https?:\/\//i, '').split('/')[0];
    if (!cleaned) return;
    onAddTarget(cleaned);
    setCustomHost('');
  };

  const handleShare = () => {
    if (!activeTarget || !onShareStats) return;
    const text = [
      `Live Ping — ${activeTarget.name} (${activeTarget.host})`,
      `Current: ${activeTarget.currentMs !== null ? `${activeTarget.currentMs.toFixed(1)} ms` : 'Timed out'}`,
      `Avg: ${stats.avg !== null ? `${stats.avg.toFixed(1)} ms` : '—'} | Min: ${stats.min !== null ? `${stats.min.toFixed(1)} ms` : '—'} | Max: ${stats.max !== null ? `${stats.max.toFixed(1)} ms` : '—'}`,
      `Jitter: ${stats.jitter !== null ? `${stats.jitter.toFixed(1)} ms` : '—'} | Loss: ${stats.lossPct.toFixed(1)}%`,
    ].join('\n');
    onShareStats(text);
  };

  // Build SVG line chart path for active target
  const chartSamples = activeTarget?.samples.slice(-24) ?? [];
  const validChartVals = chartSamples
    .map((s) => s.latencyMs)
    .filter((v): v is number => v !== null);
  const rawMax = Math.max(200, ...(validChartVals.length ? validChartVals : [200]));
  const yCeiling = Math.ceil(rawMax / 100) * 100;
  const chartW = 320;
  const chartH = 110;
  const padTop = 10;
  const padBottom = 10;
  const plotH = chartH - padTop - padBottom;

  const points = chartSamples.map((s, idx) => {
    const x =
      chartSamples.length <= 1
        ? chartW - 8
        : 6 + (idx / Math.max(1, chartSamples.length - 1)) * (chartW - 12);
    const y =
      s.latencyMs === null
        ? null
        : padTop + plotH - Math.min(1, s.latencyMs / yCeiling) * plotH;
    return { x, y, val: s.latencyMs };
  });

  // Build line & area segments splitting cleanly on timeouts
  const polylineSegments: string[] = [];
  const areaPaths: string[] = [];
  let currentSeg: Array<{ x: number; y: number }> = [];
  const flushSegment = () => {
    if (currentSeg.length === 0) return;
    if (currentSeg.length >= 2) {
      polylineSegments.push(currentSeg.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' '));
      const baseY = chartH - padBottom;
      areaPaths.push(
        `M ${currentSeg[0].x.toFixed(1)} ${baseY} ` +
          currentSeg.map((p) => `L ${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ') +
          ` L ${currentSeg[currentSeg.length - 1].x.toFixed(1)} ${baseY} Z`,
      );
    }
    currentSeg = [];
  };
  for (const pt of points) {
    if (pt.y !== null) {
      currentSeg.push({ x: pt.x, y: pt.y });
    } else {
      flushSegment();
    }
  }
  flushSegment();

  const isTimedOut = activeTarget?.samples.length
    ? activeTarget.samples[activeTarget.samples.length - 1].latencyMs === null
    : false;
  const activeTone = getLatencyTone(activeTarget?.currentMs ?? null);
  const strokeHex =
    activeTone.level === 'good'
      ? '#10B981'
      : activeTone.level === 'moderate'
        ? '#F59E0B'
        : '#EF4444';

  return (
    <div className="space-y-5">
      {/* Header Controls */}
      <section className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100 flex items-center gap-2">
            <Activity className="w-4 h-4 text-slate-600 dark:text-slate-300" />
            <span>Live ping</span>
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Real-time RTT chart with full unlocked Avg, Min, Max, Jitter &amp; Loss stats.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onPingNow}
            className="min-h-[38px] px-3.5 rounded-full border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#161922] text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 inline-flex items-center gap-1.5"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span>Ping</span>
          </button>
          <button
            type="button"
            onClick={onTogglePause}
            className="min-h-[38px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1.5"
          >
            {isPaused ? <Play className="w-3.5 h-3.5" /> : <Pause className="w-3.5 h-3.5" />}
            <span>{isPaused ? 'Resume' : 'Stop'}</span>
          </button>
        </div>
      </section>

      {/* Primary Featured Target Card */}
      {activeTarget && (
        <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
          {/* Status Row */}
          <div className="flex items-center gap-2 flex-wrap">
            <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-slate-100 dark:bg-slate-800 text-xs font-medium text-slate-700 dark:text-slate-200">
              <span
                className={`w-2 h-2 rounded-full ${
                  isPaused ? 'bg-slate-400' : isTimedOut ? 'bg-rose-500 animate-pulse' : 'bg-emerald-500 animate-pulse'
                }`}
              />
              <span>{isPaused ? 'Paused' : 'Pinging'}</span>
            </span>
            {isTimedOut && (
              <span className="px-2.5 py-1 rounded-full bg-rose-50 dark:bg-rose-950/50 text-xs font-medium text-rose-600 dark:text-rose-400">
                Timed out
              </span>
            )}
          </div>

          {/* Target Identity + Large Monospace RTT */}
          <div className="flex items-baseline justify-between gap-4">
            <div className="min-w-0">
              <h3 className="text-lg font-bold text-slate-900 dark:text-slate-100 truncate">
                {activeTarget.name}
              </h3>
              <div className="font-mono text-xs text-slate-500 dark:text-slate-400 truncate">
                {activeTarget.host}
              </div>
            </div>
            <div className="text-right shrink-0">
              <span className="font-mono tabular-nums text-3xl sm:text-4xl font-bold text-slate-900 dark:text-white">
                {activeTarget.currentMs !== null ? activeTarget.currentMs.toFixed(1) : '—'}
              </span>
              <span className="ml-1 text-sm font-mono text-slate-500 dark:text-slate-400">ms</span>
            </div>
          </div>

          {/* Real-time SVG Line Chart */}
          <div className="relative rounded-2xl bg-[#F8FAFC] dark:bg-[#0E1118] border border-slate-200/70 dark:border-slate-800 px-3 py-2.5">
            <div className="flex justify-between text-[10px] font-mono text-slate-400 dark:text-slate-500 mb-1">
              <span>RTT trend</span>
              <span>{yCeiling} ms</span>
            </div>
            <svg viewBox={`0 0 ${chartW} ${chartH}`} className="w-full h-28 overflow-visible">
              <defs>
                <linearGradient id="pingAreaGrad" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor={strokeHex} stopOpacity="0.26" />
                  <stop offset="100%" stopColor={strokeHex} stopOpacity="0.02" />
                </linearGradient>
              </defs>
              {/* Dashed Horizontal Gridlines */}
              {[0.25, 0.5, 0.75].map((ratio) => (
                <line
                  key={ratio}
                  x1="0"
                  x2={chartW}
                  y1={padTop + plotH * ratio}
                  y2={padTop + plotH * ratio}
                  stroke="currentColor"
                  className="text-slate-200 dark:text-slate-800"
                  strokeDasharray="3 3"
                  strokeWidth="1"
                />
              ))}
              {/* Timeout Columns */}
              {points.map((pt, i) =>
                pt.y === null ? (
                  <rect
                    key={i}
                    x={pt.x - 4}
                    y={padTop}
                    width="8"
                    height={plotH}
                    rx="2"
                    fill="#EF4444"
                    fillOpacity="0.16"
                  />
                ) : null,
              )}
              {areaPaths.map((d, idx) => (
                <path key={`area-${idx}`} d={d} fill="url(#pingAreaGrad)" />
              ))}
              {polylineSegments.map((pts, idx) => (
                <polyline
                  key={idx}
                  fill="none"
                  stroke={strokeHex}
                  strokeWidth="2.2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  points={pts}
                />
              ))}
            </svg>
            <div className="flex justify-end text-[10px] font-mono text-slate-400 dark:text-slate-500">
              <span>0 ms</span>
            </div>
          </div>

          {/* Unlocked 5-Column Pro Stats */}
          <div className="pt-2 border-t border-slate-100 dark:border-slate-800 grid grid-cols-5 gap-2 text-xs">
            {[
              { label: 'Avg', val: stats.avg !== null ? `${stats.avg.toFixed(1)} ms` : '—' },
              { label: 'Min', val: stats.min !== null ? `${stats.min.toFixed(1)} ms` : '—' },
              { label: 'Max', val: stats.max !== null ? `${stats.max.toFixed(1)} ms` : '—' },
              { label: 'Jitter', val: stats.jitter !== null ? `${stats.jitter.toFixed(1)} ms` : '—' },
              { label: 'Loss', val: `${stats.lossPct.toFixed(1)}%` },
            ].map((item) => (
              <div key={item.label}>
                <div className="text-slate-500 dark:text-slate-400 text-[11px]">{item.label}</div>
                <div className="mt-0.5 font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                  {item.val}
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* OTHER TARGETS */}
      <section className="space-y-2.5">
        <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-1">
          Other targets
        </div>
        <div className="space-y-2">
          {otherTargets.map((target) => {
            const isLost =
              target.samples.length > 0 &&
              target.samples[target.samples.length - 1].latencyMs === null;
            const tone = getLatencyTone(target.currentMs);
            return (
              <div
                key={target.id}
                role="button"
                tabIndex={0}
                onClick={() => setSelectedId(target.id)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') setSelectedId(target.id);
                }}
                className="rounded-2xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 px-4 py-3.5 flex items-center justify-between gap-3 cursor-pointer hover:bg-slate-50 dark:hover:bg-[#1D2230] transition-colors"
              >
                <div className="flex items-center gap-3 min-w-0">
                  <span
                    className={`w-2 h-2 rounded-full shrink-0 ${
                      isLost ? 'bg-rose-500' : 'bg-amber-500'
                    }`}
                  />
                  <div className="min-w-0">
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 truncate">
                      {target.name}
                    </div>
                    <div className="font-mono text-xs text-slate-500 dark:text-slate-400 truncate">
                      {target.host}
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-3 shrink-0">
                  <div className="hidden sm:block">
                    <SparklineBars samples={target.samples} currentMs={null} maxBars={10} />
                  </div>
                  <span
                    className={`font-mono tabular-nums text-sm font-semibold ${
                      isLost ? 'text-rose-500' : tone.textClass
                    }`}
                  >
                    {isLost
                      ? 'Lost'
                      : target.currentMs !== null
                        ? `${target.currentMs.toFixed(1)} ms`
                        : '— ms'}
                  </span>
                </div>
              </div>
            );
          })}
        </div>
      </section>

      {/* Bottom Actions: Edit Targets & Share */}
      <div className="grid grid-cols-2 gap-3">
        <button
          type="button"
          onClick={() => setShowEditModal(true)}
          className="min-h-[44px] px-4 rounded-full bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-700 text-sm font-medium text-slate-800 dark:text-slate-100 hover:bg-slate-50 dark:hover:bg-slate-800 inline-flex items-center justify-center gap-2"
        >
          <SlidersHorizontal className="w-4 h-4" />
          <span>Edit targets</span>
        </button>

        <button
          type="button"
          onClick={handleShare}
          className="min-h-[44px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center justify-center gap-2"
        >
          <Share2 className="w-4 h-4" />
          <span>Share</span>
        </button>
      </div>

      {onOpenGlobalAnalysis && (
        <button
          type="button"
          onClick={onOpenGlobalAnalysis}
          className="w-full min-h-[44px] px-4 rounded-2xl bg-slate-100 dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 text-xs font-semibold text-slate-700 dark:text-slate-200 hover:bg-slate-200/70 dark:hover:bg-slate-800 transition-colors"
        >
          Open Global Ping Analysis (60-probe world map) →
        </button>
      )}

      {/* Edit Targets Modal */}
      {showEditModal && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/50 backdrop-blur-sm sm:p-4"
          onClick={() => setShowEditModal(false)}
        >
          <div
            className="w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-800 p-5 shadow-2xl space-y-4"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                Edit Ping Targets
              </h3>
              <button
                type="button"
                onClick={() => setShowEditModal(false)}
                className="w-8 h-8 rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <form onSubmit={handleAdd} className="flex gap-2">
              <input
                type="text"
                value={customHost}
                onChange={(e) => setCustomHost(e.target.value)}
                placeholder="github.com or cloudflare.com"
                className="flex-1 min-h-[42px] px-4 rounded-full bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200 dark:border-slate-700 text-xs font-mono text-slate-900 dark:text-slate-100"
              />
              <button
                type="submit"
                disabled={!customHost.trim()}
                className="min-h-[42px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1 disabled:opacity-40"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Add</span>
              </button>
            </form>

            <div className="divide-y divide-slate-100 dark:divide-slate-800 max-h-60 overflow-y-auto">
              {targets.map((t) => (
                <div key={t.id} className="py-2.5 flex items-center justify-between gap-2">
                  <div className="min-w-0">
                    <div className="text-sm font-medium text-slate-900 dark:text-slate-100 truncate">
                      {t.name}
                    </div>
                    <div className="font-mono text-xs text-slate-500 dark:text-slate-400 truncate">
                      {t.host}
                    </div>
                  </div>
                  {t.isCustom && (
                    <button
                      type="button"
                      onClick={() => onRemoveTarget(t.id)}
                      className="w-8 h-8 rounded-full flex items-center justify-center text-rose-500 hover:bg-rose-50 dark:hover:bg-rose-950/30"
                      aria-label={`Remove ${t.host}`}
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  )}
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

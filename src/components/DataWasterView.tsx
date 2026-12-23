import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Flame,
  Play,
  RotateCcw,
  Square,
} from 'lucide-react';
import { runDataWaster } from '../services/networkApi';
import { ConnectionType, DataWasterProgress } from '../types/network';

interface DataWasterViewProps {
  connectionType: ConnectionType;
}

const CAP_PRESETS: Array<{ label: string; mb: number | null }> = [
  { label: '50 MB', mb: 50 },
  { label: '100 MB', mb: 100 },
  { label: '250 MB', mb: 250 },
  { label: '500 MB', mb: 500 },
  { label: '1 GB', mb: 1024 },
  { label: 'No limit', mb: null },
];

function formatBytes(bytes: number): { value: string; unit: string } {
  if (bytes >= 1_000_000_000) {
    return { value: (bytes / 1_000_000_000).toFixed(2), unit: 'GB' };
  }
  return { value: (bytes / 1_000_000).toFixed(1), unit: 'MB' };
}

function formatDuration(sec: number): string {
  const s = Math.max(0, Math.floor(sec));
  const m = Math.floor(s / 60);
  const rem = s % 60;
  return `${m}:${String(rem).padStart(2, '0')}`;
}

export const DataWasterView: React.FC<DataWasterViewProps> = ({ connectionType }) => {
  const [targetMb, setTargetMb] = useState<number | null>(100);
  const [threads, setThreads] = useState<number>(2);
  const [progress, setProgress] = useState<DataWasterProgress>({
    status: 'idle',
    bytesDownloaded: 0,
    targetBytes: 100 * 1_000_000,
    currentMbps: 0,
    avgMbps: 0,
    elapsedSec: 0,
    activeThreads: 0,
    curve: [],
  });
  const abortRef = useRef<AbortController | null>(null);

  const isRunning = progress.status === 'running';

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const handleStart = async () => {
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;
    const capBytes = targetMb !== null ? targetMb * 1_000_000 : null;
    setProgress({
      status: 'running',
      bytesDownloaded: 0,
      targetBytes: capBytes,
      currentMbps: 0,
      avgMbps: 0,
      elapsedSec: 0,
      activeThreads: threads,
      curve: [],
    });
    await runDataWaster(controller.signal, capBytes, threads, setProgress);
  };

  const handleStop = () => {
    abortRef.current?.abort();
  };

  const handleReset = () => {
    abortRef.current?.abort();
    setProgress({
      status: 'idle',
      bytesDownloaded: 0,
      targetBytes: targetMb !== null ? targetMb * 1_000_000 : null,
      currentMbps: 0,
      avgMbps: 0,
      elapsedSec: 0,
      activeThreads: 0,
      curve: [],
    });
  };

  const formatted = formatBytes(progress.bytesDownloaded);
  const mbPerSec = progress.currentMbps / 8;
  const pct =
    targetMb !== null && targetMb > 0
      ? Math.min(100, (progress.bytesDownloaded / (targetMb * 1_000_000)) * 100)
      : 0;

  const maxCurve = Math.max(10, ...progress.curve);
  const chartW = 320;
  const chartH = 74;
  const path =
    progress.curve.length >= 2
      ? progress.curve
          .map((v, i) => {
            const x = (i / (progress.curve.length - 1)) * chartW;
            const y = chartH - 8 - (v / maxCurve) * (chartH - 16);
            return `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
          })
          .join(' ')
      : '';

  return (
    <div className="space-y-4">
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-xs font-medium text-slate-600 dark:text-slate-300">
            <Flame className="w-4 h-4 text-amber-500" />
            <span>Controlled bandwidth burn · {connectionType}</span>
          </div>
          <span className="font-mono text-[11px] text-slate-400 dark:text-slate-500">
            {isRunning ? `${progress.activeThreads} streams` : 'Idle'}
          </span>
        </div>

        {connectionType === 'Cellular' && (
          <div className="rounded-2xl bg-amber-50 dark:bg-amber-950/30 border border-amber-200/80 dark:border-amber-900/70 px-3.5 py-2.5 flex items-start gap-2 text-xs text-amber-800 dark:text-amber-300">
            <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>
              You are on cellular data. Set a safety cap below to avoid unexpected mobile data charges.
            </span>
          </div>
        )}

        {/* Primary Consumed Readout */}
        <div className="text-center py-2">
          <div className="flex items-baseline justify-center gap-1.5">
            <span className="font-mono tabular-nums text-[44px] leading-none font-bold text-slate-900 dark:text-white tracking-tight">
              {formatted.value}
            </span>
            <span className="font-mono text-base font-medium text-slate-500 dark:text-slate-400">
              {formatted.unit}
            </span>
          </div>
          <div className="mt-1.5 text-xs text-slate-500 dark:text-slate-400">
            {progress.status === 'complete'
              ? 'Target cap reached'
              : progress.status === 'cancelled'
                ? 'Stopped by user'
                : progress.status === 'error'
                  ? 'Interrupted'
                  : targetMb !== null
                    ? `Target cap: ${targetMb >= 1024 ? `${(targetMb / 1024).toFixed(1)} GB` : `${targetMb} MB`}`
                    : 'Unlimited (manual stop)'}
          </div>

          {targetMb !== null && (
            <div className="mt-3 max-w-xs mx-auto h-2 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
              <div
                className="h-full rounded-full bg-amber-500 transition-all duration-200"
                style={{ width: `${pct}%` }}
              />
            </div>
          )}
        </div>

        {/* Telemetry Grid */}
        <div className="grid grid-cols-3 gap-2.5">
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Live rate</div>
            <div className="mt-1 font-mono tabular-nums text-sm font-bold text-slate-900 dark:text-white">
              {progress.currentMbps.toFixed(1)}
              <span className="ml-1 text-[10px] font-normal text-slate-400">Mbps</span>
            </div>
            <div className="text-[10px] font-mono text-slate-400">{mbPerSec.toFixed(1)} MB/s</div>
          </div>

          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Average</div>
            <div className="mt-1 font-mono tabular-nums text-sm font-bold text-slate-900 dark:text-white">
              {progress.avgMbps.toFixed(1)}
              <span className="ml-1 text-[10px] font-normal text-slate-400">Mbps</span>
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3">
            <div className="text-[11px] text-slate-500 dark:text-slate-400">Elapsed</div>
            <div className="mt-1 font-mono tabular-nums text-sm font-bold text-slate-900 dark:text-white">
              {formatDuration(progress.elapsedSec)}
            </div>
          </div>
        </div>

        {/* Live Curve */}
        {path && (
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5 space-y-1.5">
            <div className="flex justify-between text-[11px] font-mono text-slate-400 dark:text-slate-500">
              <span>Throughput load</span>
              <span>Peak {maxCurve.toFixed(0)} Mbps</span>
            </div>
            <svg viewBox={`0 0 ${chartW} ${chartH}`} className="w-full h-[74px] overflow-visible">
              <path
                d={path}
                fill="none"
                stroke="#F59E0B"
                strokeWidth="2.2"
                strokeLinejoin="round"
                strokeLinecap="round"
              />
            </svg>
          </div>
        )}

        {/* Cap Selector */}
        <div className="space-y-2.5">
          <div className="flex items-center justify-between text-xs font-medium text-slate-700 dark:text-slate-300">
            <span>Data cap</span>
            <span className="font-mono text-slate-500 dark:text-slate-400">
              {targetMb === null
                ? 'Unlimited'
                : targetMb >= 1024
                  ? `${(targetMb / 1024).toFixed(targetMb % 1024 === 0 ? 0 : 1)} GB`
                  : `${targetMb} MB`}
            </span>
          </div>
          <div className="grid grid-cols-3 sm:grid-cols-6 gap-1.5">
            {CAP_PRESETS.map((preset) => {
              const selected = targetMb === preset.mb;
              return (
                <button
                  key={preset.label}
                  type="button"
                  disabled={isRunning}
                  onClick={() => setTargetMb(preset.mb)}
                  className={`min-h-[36px] rounded-xl border text-xs font-semibold transition-colors disabled:opacity-50 ${
                    selected
                      ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                      : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
                  }`}
                >
                  {preset.label}
                </button>
              );
            })}
          </div>
          {targetMb !== null && (
            <input
              type="range"
              min={10}
              max={2048}
              step={10}
              disabled={isRunning}
              value={targetMb}
              onChange={(e) => setTargetMb(Number(e.target.value))}
              aria-label="Custom data cap in megabytes"
              className="w-full accent-amber-500 disabled:opacity-50 cursor-pointer"
            />
          )}
        </div>

        {/* Parallel Streams */}
        <div className="flex items-center justify-between gap-3">
          <span className="text-xs font-medium text-slate-700 dark:text-slate-300">
            Parallel streams
          </span>
          <div className="flex gap-1.5">
            {[1, 2, 4].map((count) => (
              <button
                key={count}
                type="button"
                disabled={isRunning}
                onClick={() => setThreads(count)}
                className={`min-w-[42px] min-h-[34px] rounded-full border text-xs font-mono font-semibold transition-colors disabled:opacity-50 ${
                  threads === count
                    ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                    : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
                }`}
              >
                {count}×
              </button>
            ))}
          </div>
        </div>

        {progress.status === 'error' && progress.errorMessage && (
          <div className="rounded-2xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200/80 dark:border-rose-900 px-3.5 py-2.5 flex items-start gap-2 text-xs text-rose-700 dark:text-rose-300">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{progress.errorMessage}</span>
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
              <span>Stop wasting</span>
            </button>
          ) : (
            <button
              type="button"
              onClick={() => void handleStart()}
              className="flex-1 min-h-[46px] px-5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-semibold inline-flex items-center justify-center gap-2 hover:opacity-90 transition-opacity"
            >
              <Play className="w-4 h-4 fill-current" />
              <span>{progress.bytesDownloaded > 0 ? 'Run again' : 'Start data waster'}</span>
            </button>
          )}
          {!isRunning && progress.bytesDownloaded > 0 && (
            <button
              type="button"
              onClick={handleReset}
              aria-label="Reset counter"
              className="min-h-[46px] min-w-[46px] rounded-full bg-white dark:bg-[#1E222E] border border-slate-200 dark:border-slate-700 flex items-center justify-center text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800"
            >
              <RotateCcw className="w-4 h-4" />
            </button>
          )}
        </div>
      </section>
    </div>
  );
};

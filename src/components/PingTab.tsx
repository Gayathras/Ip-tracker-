import React, { useState } from 'react';
import {
  Activity,
  Globe,
  Pause,
  Play,
  Plus,
  RefreshCw,
  Trash2,
} from 'lucide-react';
import { GlobalRegionNode, PingTarget } from '../types/network';
import { countryCodeToFlag, getLatencyTone } from '../utils/subnet';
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
}

function computeStats(target: PingTarget) {
  const vals = target.samples
    .map((s) => s.latencyMs)
    .filter((v): v is number => v !== null);
  if (vals.length === 0) {
    return { min: null, avg: null, max: null, jitter: null, count: 0 };
  }
  const min = Math.min(...vals);
  const max = Math.max(...vals);
  const avg = vals.reduce((acc, v) => acc + v, 0) / vals.length;
  let jitterSum = 0;
  for (let i = 1; i < vals.length; i++) {
    jitterSum += Math.abs(vals[i] - vals[i - 1]);
  }
  const jitter = vals.length > 1 ? jitterSum / (vals.length - 1) : 0;
  return { min, avg, max, jitter, count: vals.length };
}

export const PingTab: React.FC<PingTabProps> = ({
  targets,
  globalRegions,
  isPaused,
  onTogglePause,
  onPingNow,
  onAddTarget,
  onRemoveTarget,
  onRetestRegions,
}) => {
  const [customHost, setCustomHost] = useState('');

  const handleAdd = (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = customHost.trim().replace(/^https?:\/\//i, '').split('/')[0];
    if (!cleaned) return;
    onAddTarget(cleaned);
    setCustomHost('');
  };

  return (
    <div className="space-y-6">
      {/* Live Monitor Header + Controls */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100 flex items-center gap-2">
              <Activity className="w-4 h-4 text-slate-600 dark:text-slate-300" />
              <span>Live Latency Monitor</span>
            </h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              Continuous HTTPS/DoH RTT probes every 3 seconds (browser-safe ICMP alternative).
            </p>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onPingNow}
              className="min-h-[40px] px-4 rounded-full border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 inline-flex items-center gap-1.5"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              <span>Ping Now</span>
            </button>
            <button
              type="button"
              onClick={onTogglePause}
              className="min-h-[40px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1.5"
            >
              {isPaused ? <Play className="w-3.5 h-3.5" /> : <Pause className="w-3.5 h-3.5" />}
              <span>{isPaused ? 'Resume' : 'Pause'}</span>
            </button>
          </div>
        </div>

        {/* Add Custom Target */}
        <form onSubmit={handleAdd} className="mt-4 flex gap-2">
          <input
            type="text"
            value={customHost}
            onChange={(e) => setCustomHost(e.target.value)}
            placeholder="Add host to probe (e.g. github.com or cloudflare.com)"
            className="flex-1 min-h-[42px] px-4 rounded-full bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200 dark:border-slate-700 text-xs font-mono text-slate-900 dark:text-slate-100 placeholder:font-sans placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-slate-900 dark:focus:ring-white"
          />
          <button
            type="submit"
            disabled={!customHost.trim()}
            className="min-h-[42px] px-4 rounded-full border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#1E222E] text-xs font-medium text-slate-800 dark:text-slate-100 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-40 inline-flex items-center gap-1.5 shrink-0"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>Add Target</span>
          </button>
        </form>
      </section>

      {/* Targets List */}
      <section className="space-y-3">
        {targets.map((target) => {
          const stats = computeStats(target);
          const tone = getLatencyTone(target.currentMs);
          return (
            <div
              key={target.id}
              className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5"
            >
              <div className="flex items-start justify-between gap-4">
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {target.name}
                    </h3>
                    <span className={`text-xs font-medium ${tone.textClass}`}>
                      · {tone.label}
                    </span>
                  </div>
                  <div className="font-mono text-xs text-slate-500 dark:text-slate-400 truncate">
                    {target.host}
                  </div>
                </div>

                <div className="flex items-center gap-2">
                  <SparklineBars
                    samples={target.samples}
                    currentMs={target.currentMs}
                    maxBars={22}
                  />
                  {target.isCustom && (
                    <button
                      type="button"
                      onClick={() => onRemoveTarget(target.id)}
                      aria-label={`Remove ${target.host}`}
                      className="w-8 h-8 rounded-full flex items-center justify-center text-slate-400 hover:text-rose-600 hover:bg-slate-100 dark:hover:bg-slate-800"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  )}
                </div>
              </div>

              <div className="mt-4 pt-3 border-t border-slate-100 dark:border-slate-800 grid grid-cols-4 gap-3 text-xs">
                <div>
                  <span className="text-slate-500 dark:text-slate-400">Min</span>
                  <div className="mt-0.5 font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                    {stats.min !== null ? `${stats.min.toFixed(1)} ms` : '—'}
                  </div>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400">Avg</span>
                  <div className="mt-0.5 font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                    {stats.avg !== null ? `${stats.avg.toFixed(1)} ms` : '—'}
                  </div>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400">Max</span>
                  <div className="mt-0.5 font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                    {stats.max !== null ? `${stats.max.toFixed(1)} ms` : '—'}
                  </div>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400">Jitter</span>
                  <div className="mt-0.5 font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                    {stats.jitter !== null ? `${stats.jitter.toFixed(1)} ms` : '—'}
                  </div>
                </div>
              </div>
            </div>
          );
        })}
      </section>

      {/* Global Edge Nodes */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <div className="flex items-center justify-between gap-2 mb-4">
          <div className="flex items-center gap-2">
            <Globe className="w-4 h-4 text-slate-500 dark:text-slate-400" />
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Global Edge Nodes
            </h3>
          </div>
          <button
            type="button"
            onClick={onRetestRegions}
            className="px-3 py-1.5 rounded-full border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 inline-flex items-center gap-1.5"
          >
            <RefreshCw className="w-3 h-3" />
            <span>Re-test</span>
          </button>
        </div>

        <div className="divide-y divide-slate-100 dark:divide-slate-800">
          {globalRegions.map((node) => {
            const tone = getLatencyTone(node.latencyMs);
            return (
              <div
                key={node.code}
                className="py-3 flex items-center justify-between gap-4"
              >
                <div className="flex items-center gap-3 min-w-0">
                  <span className="text-lg">{countryCodeToFlag(node.countryCode)}</span>
                  <div className="min-w-0">
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {node.city}{' '}
                      <span className="font-mono text-xs font-normal text-slate-500 dark:text-slate-400">
                        ({node.code})
                      </span>
                    </div>
                    <div className="text-xs text-slate-500 dark:text-slate-400 truncate">
                      {node.country}
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-3 shrink-0">
                  <span className={`text-xs font-medium ${tone.textClass}`}>
                    {tone.label}
                  </span>
                  <span
                    className={`font-mono tabular-nums text-sm font-semibold min-w-[58px] text-right ${tone.textClass}`}
                  >
                    {node.latencyMs !== null ? `${node.latencyMs} ms` : '— ms'}
                  </span>
                </div>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
};

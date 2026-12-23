import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Info, Pause, Play, RefreshCw, Signal, Wifi } from 'lucide-react';
import { sampleSignalStrength } from '../services/networkApi';
import { LocalNetworkInfo, SignalStrengthSnapshot } from '../types/network';

interface SignalStrengthViewProps {
  localNet: LocalNetworkInfo;
}

function toneForScore(score: number): {
  stroke: string;
  text: string;
  bar: string;
  fillStart: string;
} {
  if (score >= 78) {
    return {
      stroke: '#10B981',
      text: 'text-emerald-600 dark:text-emerald-400',
      bar: 'bg-emerald-500',
      fillStart: 'rgba(16, 185, 129, 0.22)',
    };
  }
  if (score >= 52) {
    return {
      stroke: '#F59E0B',
      text: 'text-amber-600 dark:text-amber-400',
      bar: 'bg-amber-500',
      fillStart: 'rgba(245, 158, 11, 0.22)',
    };
  }
  return {
    stroke: '#EF4444',
    text: 'text-rose-600 dark:text-rose-400',
    bar: 'bg-rose-500',
    fillStart: 'rgba(239, 68, 68, 0.22)',
  };
}

export const SignalStrengthView: React.FC<SignalStrengthViewProps> = ({ localNet }) => {
  const [samples, setSamples] = useState<SignalStrengthSnapshot[]>([]);
  const [isMonitoring, setIsMonitoring] = useState(true);
  const [isSampling, setIsSampling] = useState(false);
  const lastRttRef = useRef<number | null>(null);

  const takeSample = useCallback(async () => {
    setIsSampling(true);
    try {
      const snap = await sampleSignalStrength(localNet, lastRttRef.current);
      lastRttRef.current = snap.rttMs;
      setSamples((prev) => [...prev.slice(-23), snap]);
    } finally {
      setIsSampling(false);
    }
  }, [localNet]);

  useEffect(() => {
    void takeSample();
  }, [takeSample]);

  useEffect(() => {
    if (!isMonitoring) return;
    const id = window.setInterval(() => {
      void takeSample();
    }, 2500);
    return () => window.clearInterval(id);
  }, [isMonitoring, takeSample]);

  const latest = samples[samples.length - 1] ?? null;
  const score = latest?.qualityScore ?? 0;
  const tone = toneForScore(score);

  const avgDbm =
    samples.length > 0
      ? Math.round(samples.reduce((acc, s) => acc + s.dbm, 0) / samples.length)
      : null;
  const minDbm = samples.length > 0 ? Math.min(...samples.map((s) => s.dbm)) : null;
  const maxDbm = samples.length > 0 ? Math.max(...samples.map((s) => s.dbm)) : null;

  // Radial gauge arc geometry (240° sweep)
  const radius = 78;
  const cx = 100;
  const cy = 96;
  const startAngle = 150;
  const sweepAngle = 240;

  const polarToCartesian = (angleDeg: number) => {
    const rad = ((angleDeg - 90) * Math.PI) / 180;
    // Standard SVG coordinates where 0 deg is right when not subtracting 90; use explicit trig:
    void rad;
    const a = (angleDeg * Math.PI) / 180;
    return {
      x: cx + radius * Math.cos(a),
      y: cy + radius * Math.sin(a),
    };
  };

  const describeArc = (start: number, end: number) => {
    const s = polarToCartesian(start);
    const e = polarToCartesian(end);
    const largeArc = end - start > 180 ? 1 : 0;
    return `M ${s.x.toFixed(2)} ${s.y.toFixed(2)} A ${radius} ${radius} 0 ${largeArc} 1 ${e.x.toFixed(2)} ${e.y.toFixed(2)}`;
  };

  const progressEnd = startAngle + sweepAngle * Math.max(0.01, Math.min(1, score / 100));

  // History chart geometry
  const chartW = 320;
  const chartH = 92;
  const padY = 10;
  const minBound = -110;
  const maxBound = -45;
  const chartPts = samples.map((s, idx) => {
    const x = samples.length <= 1 ? chartW / 2 : (idx / (samples.length - 1)) * chartW;
    const clamped = Math.max(minBound, Math.min(maxBound, s.dbm));
    const ratio = (clamped - minBound) / (maxBound - minBound);
    const y = chartH - padY - ratio * (chartH - padY * 2);
    return { x, y };
  });

  const linePath =
    chartPts.length >= 2
      ? chartPts.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ')
      : '';
  const areaPath =
    chartPts.length >= 2
      ? `${linePath} L ${chartPts[chartPts.length - 1].x.toFixed(1)} ${chartH} L ${chartPts[0].x.toFixed(1)} ${chartH} Z`
      : '';

  const ConnIcon = localNet.connectionType === 'Wi-Fi' ? Wifi : Signal;

  return (
    <div className="space-y-4">
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-5">
        {/* Header */}
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <span className="w-9 h-9 rounded-xl bg-slate-100 dark:bg-slate-800/80 flex items-center justify-center text-slate-700 dark:text-slate-200 shrink-0">
              <ConnIcon className="w-4 h-4" />
            </span>
            <div className="min-w-0">
              <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 truncate">
                {latest ? `${latest.connectionType} · ${latest.radioLabel}` : localNet.connectionType}
              </div>
              <div className="text-xs text-slate-500 dark:text-slate-400">
                {isMonitoring ? 'Live sampling' : 'Paused'} · {latest?.sourceLabel ?? 'Sampling...'}
              </div>
            </div>
          </div>
          {latest && (
            <span
              className={`px-2.5 py-1 rounded-full bg-slate-100 dark:bg-slate-800/90 text-xs font-semibold shrink-0 ${tone.text}`}
            >
              {latest.qualityLabel}
            </span>
          )}
        </div>

        {/* Radial dBm Gauge + 5-bar meter */}
        <div className="flex flex-col items-center">
          <div className="relative w-[220px] h-[168px]">
            <svg viewBox="0 0 200 165" className="w-full h-full overflow-visible" aria-hidden="true">
              <path
                d={describeArc(startAngle, startAngle + sweepAngle)}
                fill="none"
                stroke="currentColor"
                className="text-slate-200/90 dark:text-slate-800"
                strokeWidth="12"
                strokeLinecap="round"
              />
              {latest && (
                <path
                  d={describeArc(startAngle, progressEnd)}
                  fill="none"
                  stroke={tone.stroke}
                  strokeWidth="12"
                  strokeLinecap="round"
                  style={{ transition: 'stroke-dasharray 300ms ease, d 300ms ease' }}
                />
              )}
            </svg>

            <div className="absolute inset-0 flex flex-col items-center justify-center pt-4">
              <div className="font-mono tabular-nums text-4xl font-bold text-slate-900 dark:text-white tracking-tight">
                {latest ? latest.dbm : '—'}
              </div>
              <div className="text-xs font-mono text-slate-500 dark:text-slate-400 -mt-0.5">
                dBm · {latest ? `${latest.qualityScore}%` : 'measuring'}
              </div>
              {/* 4-bar signal strength meter */}
              <div className="mt-2.5 flex items-end gap-1 h-4" aria-label={`Signal bars: ${latest?.bars ?? 0} of 4`}>
                {[1, 2, 3, 4].map((level) => {
                  const active = (latest?.bars ?? 0) >= level;
                  return (
                    <span
                      key={level}
                      className={`w-1.5 rounded-sm transition-colors ${
                        active ? tone.bar : 'bg-slate-200 dark:bg-slate-800'
                      }`}
                      style={{ height: `${level * 4}px` }}
                    />
                  );
                })}
              </div>
            </div>
          </div>
        </div>

        {/* History Chart */}
        <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800/80 p-3.5 space-y-2">
          <div className="flex items-center justify-between text-[11px] font-mono text-slate-400 dark:text-slate-500">
            <span>Signal trend (estimated dBm)</span>
            <span>-45 dBm</span>
          </div>
          <svg viewBox={`0 0 ${chartW} ${chartH}`} className="w-full h-[92px] overflow-visible">
            <defs>
              <linearGradient id="sigAreaGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor={tone.stroke} stopOpacity="0.24" />
                <stop offset="100%" stopColor={tone.stroke} stopOpacity="0.01" />
              </linearGradient>
            </defs>
            {[0.25, 0.5, 0.75].map((f) => (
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
            {areaPath && <path d={areaPath} fill="url(#sigAreaGrad)" />}
            {linePath && (
              <path
                d={linePath}
                fill="none"
                stroke={tone.stroke}
                strokeWidth="2.2"
                strokeLinejoin="round"
                strokeLinecap="round"
              />
            )}
            {chartPts.length === 1 && (
              <circle cx={chartPts[0].x} cy={chartPts[0].y} r="3.5" fill={tone.stroke} />
            )}
          </svg>
          <div className="grid grid-cols-3 gap-2 pt-1 border-t border-slate-200/60 dark:border-slate-800/80 text-xs">
            <div>
              <div className="text-[11px] text-slate-400 dark:text-slate-500">Avg</div>
              <div className="font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                {avgDbm !== null ? `${avgDbm} dBm` : '—'}
              </div>
            </div>
            <div>
              <div className="text-[11px] text-slate-400 dark:text-slate-500">Best</div>
              <div className="font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                {maxDbm !== null ? `${maxDbm} dBm` : '—'}
              </div>
            </div>
            <div>
              <div className="text-[11px] text-slate-400 dark:text-slate-500">Lowest</div>
              <div className="font-mono tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                {minDbm !== null ? `${minDbm} dBm` : '—'}
              </div>
            </div>
          </div>
        </div>

        {/* Link Details */}
        <div className="space-y-2.5 text-sm">
          {[
            ['Connection type', latest?.connectionType ?? localNet.connectionType],
            ['Radio / effective', latest?.effectiveType || latest?.radioLabel || localNet.effectiveRadio],
            [
              'Live RTT',
              latest?.rttMs !== null && latest?.rttMs !== undefined ? `${latest.rttMs} ms` : '—',
            ],
            [
              'RTT jitter',
              latest?.jitterMs !== null && latest?.jitterMs !== undefined
                ? `${latest.jitterMs} ms`
                : '—',
            ],
            [
              'Browser downlink est.',
              latest?.downlinkMbps !== null && latest?.downlinkMbps !== undefined
                ? `${latest.downlinkMbps} Mbps`
                : 'Not exposed',
            ],
          ].map(([label, val]) => (
            <div key={label} className="flex items-baseline justify-between gap-4">
              <span className="text-xs text-slate-500 dark:text-slate-400">{label}</span>
              <span className="font-mono tabular-nums text-xs sm:text-sm font-medium text-slate-900 dark:text-slate-100">
                {val}
              </span>
            </div>
          ))}
        </div>

        {/* Action Controls */}
        <div className="flex items-center gap-2.5 pt-1">
          <button
            type="button"
            onClick={() => setIsMonitoring((m) => !m)}
            className="flex-1 min-h-[44px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center justify-center gap-2 hover:opacity-90 transition-opacity"
          >
            {isMonitoring ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
            <span>{isMonitoring ? 'Pause monitor' : 'Resume monitor'}</span>
          </button>
          <button
            type="button"
            onClick={() => void takeSample()}
            disabled={isSampling}
            className="min-h-[44px] px-5 rounded-full bg-white dark:bg-[#1E222E] border border-slate-200 dark:border-slate-700 text-slate-800 dark:text-slate-100 text-sm font-medium inline-flex items-center gap-2 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
          >
            <RefreshCw className={`w-4 h-4 ${isSampling ? 'animate-spin' : ''}`} />
            <span>Sample</span>
          </button>
        </div>

        <div className="flex items-start gap-2 text-[11px] text-slate-400 dark:text-slate-500 leading-relaxed">
          <Info className="w-3.5 h-3.5 shrink-0 mt-0.5" />
          <span>
            Web browsers cannot read raw Wi-Fi RSSI or cellular modem dBm directly. This meter estimates signal quality from the Network Information API and live HTTPS RTT stability; the Android app reads native hardware RSSI and link speed.
          </span>
        </div>
      </section>
    </div>
  );
};

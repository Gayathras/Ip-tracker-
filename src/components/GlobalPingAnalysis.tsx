import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Info, Pause, Play, RefreshCw, RotateCcw } from 'lucide-react';
import { GlobalRegionNode, IpMetadata } from '../types/network';
import { probeGlobalRegionSample } from '../services/networkApi';
import { countryCodeToFlag } from '../utils/subnet';

interface GlobalPingAnalysisProps {
  ipv4: IpMetadata;
  regions: GlobalRegionNode[];
}

const TOTAL_PINGS = 60;

// Clean simplified continent polygon paths on a 360x180 equirectangular projection (lon + 180, 90 - lat)
const CONTINENT_PATHS = [
  // North America
  'M 18 28 L 52 18 L 106 16 L 122 28 L 108 42 L 102 52 L 86 68 L 76 76 L 68 72 L 56 58 L 36 48 L 20 38 Z',
  // Greenland
  'M 122 10 L 154 8 L 160 22 L 136 28 Z',
  // South America
  'M 94 78 L 116 80 L 134 98 L 128 126 L 112 154 L 102 150 L 98 118 L 88 94 Z',
  // Europe
  'M 168 24 L 198 18 L 222 24 L 216 42 L 194 48 L 172 46 L 166 36 Z',
  // Africa
  'M 166 52 L 198 50 L 220 68 L 228 84 L 214 114 L 198 134 L 186 128 L 178 96 L 162 78 Z',
  // Asia
  'M 218 20 L 278 16 L 332 24 L 342 40 L 314 54 L 296 72 L 276 80 L 254 78 L 238 66 L 218 54 Z',
  // SE Asia / Indonesia hint
  'M 278 86 L 306 88 L 304 98 L 276 96 Z',
  // Australia
  'M 294 106 L 330 104 L 338 126 L 320 138 L 294 130 Z',
  // Japan
  'M 316 42 L 324 40 L 322 54 L 314 52 Z',
];

function projectLonLat(lon: number, lat: number): { x: number; y: number } {
  const x = Math.max(8, Math.min(352, lon + 180));
  const y = Math.max(8, Math.min(172, 90 - lat));
  return { x, y };
}

interface RegionSeriesStats {
  latest: number | null;
  median: number | null;
  min: number | null;
  max: number | null;
  jitter: number | null;
  lossPct: number;
  samples: Array<number | null>;
}

function computeRegionStats(samples: Array<number | null>): RegionSeriesStats {
  if (samples.length === 0) {
    return { latest: null, median: null, min: null, max: null, jitter: null, lossPct: 0, samples };
  }
  const valid = samples.filter((v): v is number => v !== null);
  const lost = samples.length - valid.length;
  const lossPct = Math.round((lost / samples.length) * 1000) / 10;
  if (valid.length === 0) {
    return { latest: null, median: null, min: null, max: null, jitter: null, lossPct, samples };
  }
  const sorted = [...valid].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  const median =
    sorted.length % 2 === 0 ? (sorted[mid - 1] + sorted[mid]) / 2 : sorted[mid];
  let jitterSum = 0;
  for (let i = 1; i < valid.length; i++) {
    jitterSum += Math.abs(valid[i] - valid[i - 1]);
  }
  const jitter = valid.length > 1 ? jitterSum / (valid.length - 1) : 0;
  return {
    latest: samples[samples.length - 1],
    median,
    min: sorted[0],
    max: sorted[sorted.length - 1],
    jitter,
    lossPct,
    samples,
  };
}

function toneForMs(ms: number | null) {
  if (ms === null) return { text: 'text-rose-500', bar: 'bg-rose-500', hex: '#EF4444' };
  if (ms < 130) return { text: 'text-emerald-600 dark:text-emerald-400', bar: 'bg-emerald-500', hex: '#10B981' };
  if (ms < 210) return { text: 'text-amber-600 dark:text-amber-400', bar: 'bg-amber-500', hex: '#F59E0B' };
  return { text: 'text-rose-600 dark:text-rose-400', bar: 'bg-rose-500', hex: '#EF4444' };
}

export const GlobalPingAnalysis: React.FC<GlobalPingAnalysisProps> = ({ ipv4, regions }) => {
  const [samplesByCode, setSamplesByCode] = useState<Record<string, Array<number | null>>>({});
  const [pingIndex, setPingIndex] = useState<number>(0);
  const [isRunning, setIsRunning] = useState<boolean>(true);
  const pingCountRef = useRef<number>(0);

  const runOneRound = useCallback(async () => {
    if (pingCountRef.current >= TOTAL_PINGS) {
      setIsRunning(false);
      return;
    }
    const results = await Promise.all(
      regions.map(async (node) => ({
        code: node.code,
        ms: await probeGlobalRegionSample(node),
      })),
    );
    pingCountRef.current += 1;
    setPingIndex(pingCountRef.current);
    setSamplesByCode((prev) => {
      const next = { ...prev };
      for (const r of results) {
        next[r.code] = [...(next[r.code] ?? []), r.ms];
      }
      return next;
    });
    if (pingCountRef.current >= TOTAL_PINGS) {
      setIsRunning(false);
    }
  }, [regions]);

  const handleRestart = () => {
    pingCountRef.current = 0;
    setPingIndex(0);
    setSamplesByCode({});
    setIsRunning(true);
    void runOneRound();
  };

  useEffect(() => {
    handleRestart();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ipv4.ip]);

  useEffect(() => {
    if (!isRunning) return;
    const id = window.setInterval(() => {
      void runOneRound();
    }, 1000);
    return () => window.clearInterval(id);
  }, [isRunning, runOneRound]);

  const userPoint = useMemo(
    () => projectLonLat(ipv4.longitude || 135.2, ipv4.latitude || 34.7),
    [ipv4.latitude, ipv4.longitude],
  );

  const statsMap = useMemo(() => {
    const map: Record<string, RegionSeriesStats> = {};
    for (const r of regions) {
      map[r.code] = computeRegionStats(samplesByCode[r.code] ?? []);
    }
    return map;
  }, [regions, samplesByCode]);

  const globalMaxMs = useMemo(() => {
    let highest = 320;
    for (const r of regions) {
      const m = statsMap[r.code]?.max ?? r.latencyMs ?? 0;
      if (m > highest) highest = m;
    }
    return Math.ceil(highest / 50) * 50;
  }, [regions, statsMap]);

  const secondsLeft = Math.max(0, TOTAL_PINGS - pingIndex);

  return (
    <div className="space-y-4">
      {/* World Map & Great-Circle Arcs */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-4 space-y-3">
        <div className="flex items-center justify-between gap-2">
          <span className="inline-flex items-center gap-1.5 text-xs font-medium text-emerald-700 dark:text-emerald-400">
            <span className={`w-2 h-2 rounded-full bg-emerald-500 ${isRunning ? 'animate-pulse' : ''}`} />
            <span>Unlimited Global Analysis</span>
          </span>

          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => setIsRunning((r) => !r)}
              className="px-3 py-1.5 rounded-full border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 inline-flex items-center gap-1"
            >
              {isRunning ? <Pause className="w-3 h-3" /> : <Play className="w-3 h-3" />}
              <span>{isRunning ? 'Pause' : 'Resume'}</span>
            </button>
            <button
              type="button"
              onClick={handleRestart}
              className="px-3 py-1.5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1"
            >
              <RotateCcw className="w-3 h-3" />
              <span>Start over</span>
            </button>
          </div>
        </div>

        <div className="rounded-2xl bg-[#F2F5FB] dark:bg-[#0E1118] border border-slate-200/70 dark:border-slate-800 p-2 overflow-hidden">
          <svg viewBox="0 0 360 180" className="w-full h-auto block" role="img" aria-label="Global ping latency map">
            {/* Continent Silhouettes */}
            <g className="fill-slate-300/70 dark:fill-slate-700/60 stroke-slate-400/60 dark:stroke-slate-600/70" strokeWidth="0.8">
              {CONTINENT_PATHS.map((d, i) => (
                <path key={i} d={d} />
              ))}
            </g>

            {/* Curved Great-Circle Symbolic Arcs */}
            {regions.map((node) => {
              const target = projectLonLat(node.lon, node.lat);
              const midX = (userPoint.x + target.x) / 2;
              const dist = Math.hypot(target.x - userPoint.x, target.y - userPoint.y);
              const arcLift = Math.min(48, Math.max(14, dist * 0.24));
              const midY = Math.min(userPoint.y, target.y) - arcLift;
              const st = statsMap[node.code];
              const strokeColor = toneForMs(st?.median ?? node.latencyMs).hex;
              return (
                <g key={node.code}>
                  <path
                    d={`M ${userPoint.x} ${userPoint.y} Q ${midX} ${midY} ${target.x} ${target.y}`}
                    fill="none"
                    stroke={strokeColor}
                    strokeWidth="1.25"
                    strokeDasharray="3 3"
                    strokeOpacity="0.85"
                  />
                  <circle cx={target.x} cy={target.y} r="3" fill={strokeColor} />
                  <text
                    x={target.x}
                    y={target.y + 9}
                    textAnchor="middle"
                    fontSize="7"
                    fontWeight="700"
                    className="fill-slate-700 dark:fill-slate-200 font-mono"
                  >
                    {node.code}
                  </text>
                </g>
              );
            })}

            {/* User Origin Node */}
            <circle cx={userPoint.x} cy={userPoint.y} r="4.2" fill="#10B981" />
            <circle cx={userPoint.x} cy={userPoint.y} r="7.5" fill="#10B981" fillOpacity="0.22" />
            <text
              x={userPoint.x}
              y={Math.max(12, userPoint.y - 8)}
              textAnchor="middle"
              fontSize="7"
              fontWeight="700"
              fill="#10B981"
            >
              Your IP
            </text>
          </svg>
        </div>

        <div className="flex items-center gap-1.5 text-[11px] text-slate-500 dark:text-slate-400">
          <Info className="w-3.5 h-3.5 shrink-0" />
          <span>Your IP location is approximate; the lines are symbolic, not cable routes.</span>
        </div>

        {/* 5 Region Vertical Sparkline Columns */}
        <div className="grid grid-cols-5 gap-2 pt-2 border-t border-slate-100 dark:border-slate-800">
          {regions.map((node) => {
            const st = statsMap[node.code];
            const currentVal = st?.latest ?? node.latencyMs;
            const tone = toneForMs(currentVal);
            const bars = (st?.samples ?? []).slice(-10);
            return (
              <div key={node.code} className="flex flex-col items-center text-center">
                <div className={`font-mono tabular-nums text-xs sm:text-sm font-bold ${tone.text}`}>
                  {currentVal !== null ? `${Math.round(currentVal)} ms` : 'Lost'}
                </div>
                <div className="mt-1.5 h-10 w-full flex items-end justify-center gap-[2px] px-1">
                  {Array.from({ length: 10 }).map((_, idx) => {
                    const offset = Math.max(0, 10 - bars.length);
                    const sample = idx >= offset ? bars[idx - offset] : undefined;
                    if (sample === undefined) {
                      return <span key={idx} className="w-1 h-1 rounded-full bg-slate-200 dark:bg-slate-800" />;
                    }
                    if (sample === null) {
                      return <span key={idx} className="w-1 h-8 rounded-full bg-rose-500/80" />;
                    }
                    const hPct = Math.max(18, Math.min(100, Math.round((sample / globalMaxMs) * 100)));
                    return (
                      <span
                        key={idx}
                        style={{ height: `${hPct}%` }}
                        className={`w-1 rounded-full ${toneForMs(sample).bar}`}
                      />
                    );
                  })}
                </div>
                <div className="mt-1.5 flex items-center gap-1 text-[11px] font-medium text-slate-600 dark:text-slate-300">
                  <span>{countryCodeToFlag(node.countryCode)}</span>
                  <span>{node.code}</span>
                </div>
              </div>
            );
          })}
        </div>

        <div className="flex items-center justify-center gap-4 text-[11px] text-slate-500 dark:text-slate-400">
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2 h-2 rounded-full bg-amber-500" />
            <span>Replied</span>
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2 h-2 rounded-full bg-rose-500" />
            <span>Lost</span>
          </span>
        </div>

        {/* Ping Progress Bar */}
        <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/80 dark:border-slate-800 p-3.5 space-y-2">
          <div className="flex items-center justify-between text-xs">
            <span className="font-semibold text-slate-900 dark:text-slate-100">
              Ping {pingIndex} of {TOTAL_PINGS}
            </span>
            <span className="text-slate-500 dark:text-slate-400 font-mono tabular-nums">
              {secondsLeft > 0 ? `About ${secondsLeft} sec left` : 'Complete'}
            </span>
          </div>
          <div className="h-1.5 w-full rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
            <div
              className="h-full rounded-full bg-slate-900 dark:bg-white transition-all duration-300"
              style={{ width: `${Math.round((pingIndex / TOTAL_PINGS) * 100)}%` }}
            />
          </div>
          <div className="flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400">
            <span className="inline-flex items-center gap-1">
              <RefreshCw className="w-3 h-3" />
              <span>Tap Start over anytime for a fresh 60-probe run</span>
            </span>
          </div>
        </div>
      </section>

      {/* SERVERS Breakdown with Light-speed Minimum, Range, Median & Jitter */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
        <div className="flex items-center justify-between text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
          <span>Servers</span>
          <span>Median</span>
        </div>

        <div className="divide-y divide-slate-100 dark:divide-slate-800">
          {regions.map((node) => {
            const st = statsMap[node.code];
            const medianVal = st?.median ?? node.latencyMs ?? 0;
            const minVal = st?.min ?? medianVal;
            const maxVal = st?.max ?? medianVal;
            const jitterVal = st?.jitter ?? 0;
            const lossPct = st?.lossPct ?? 0;
            const tone = toneForMs(medianVal);

            const scaleMax = Math.max(globalMaxMs, maxVal + 20);
            const lightPct = Math.min(96, Math.max(2, (node.lightSpeedMinMs / scaleMax) * 100));
            const minPct = Math.min(96, Math.max(2, (minVal / scaleMax) * 100));
            const maxPct = Math.min(98, Math.max(minPct + 2, (maxVal / scaleMax) * 100));
            const medPct = Math.min(97, Math.max(minPct, (medianVal / scaleMax) * 100));

            return (
              <div key={node.code} className="py-3.5 space-y-2">
                <div className="flex items-baseline justify-between gap-3">
                  <div>
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 flex items-center gap-2">
                      <span>{countryCodeToFlag(node.countryCode)}</span>
                      <span>{node.city}</span>
                    </div>
                    <div className="text-[11px] font-mono text-slate-500 dark:text-slate-400">
                      {node.code} · ~{node.distanceKm.toLocaleString()} km
                    </div>
                  </div>
                  <span className={`font-mono tabular-nums text-sm font-bold ${tone.text}`}>
                    {medianVal.toFixed(1)} ms
                  </span>
                </div>

                {/* Whisker track: Light-speed minimum tick + Range bar + Median dot */}
                <div className="relative h-4 flex items-center">
                  <div className="w-full h-[3px] rounded-full bg-slate-200 dark:bg-slate-800" />
                  {/* Light-speed minimum tick */}
                  <div
                    title={`Light-speed minimum: ~${node.lightSpeedMinMs} ms`}
                    style={{ left: `${lightPct}%` }}
                    className="absolute w-[2px] h-3 bg-slate-400 dark:bg-slate-500 rounded-full"
                  />
                  {/* Min-Max range bar */}
                  <div
                    style={{ left: `${minPct}%`, width: `${Math.max(2, maxPct - minPct)}%` }}
                    className={`absolute h-[4px] rounded-full opacity-60 ${tone.bar}`}
                  />
                  {/* Median dot */}
                  <div
                    style={{ left: `calc(${medPct}% - 4px)` }}
                    className={`absolute w-2.5 h-2.5 rounded-full ring-2 ring-white dark:ring-[#161922] ${tone.bar}`}
                  />
                </div>

                <div className="flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400 font-mono tabular-nums">
                  <div className="flex items-center gap-3">
                    <span>~ {jitterVal.toFixed(1)} ms</span>
                    <span>Loss {lossPct.toFixed(1)}%</span>
                  </div>
                  {node.distanceKm > 7500 && (
                    <span className="font-sans text-[11px] text-slate-400 dark:text-slate-500">
                      Long route
                    </span>
                  )}
                </div>
              </div>
            );
          })}
        </div>

        <div className="pt-2 border-t border-slate-100 dark:border-slate-800 flex flex-wrap items-center gap-x-4 gap-y-1 text-[11px] text-slate-500 dark:text-slate-400">
          <span>| Light-speed minimum</span>
          <span>— Range</span>
          <span>● Median</span>
          <span>~ Jitter</span>
          <span>Loss</span>
        </div>
      </section>
    </div>
  );
};

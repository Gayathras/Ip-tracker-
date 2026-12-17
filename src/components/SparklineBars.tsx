import React from 'react';
import { PingSample } from '../types/network';
import { getLatencyTone } from '../utils/subnet';

interface SparklineBarsProps {
  samples: PingSample[];
  currentMs: number | null;
  maxBars?: number;
  showReadout?: boolean;
}

export const SparklineBars: React.FC<SparklineBarsProps> = ({
  samples,
  currentMs,
  maxBars = 14,
  showReadout = true,
}) => {
  const slice = samples.slice(-maxBars);
  const padded: Array<PingSample | null> = [
    ...Array(Math.max(0, maxBars - slice.length)).fill(null),
    ...slice,
  ];

  const validValues = slice
    .map((s) => s.latencyMs)
    .filter((v): v is number => v !== null);
  const maxVal = Math.max(80, ...validValues);
  const currentTone = getLatencyTone(currentMs);

  return (
    <div className="flex items-center gap-3 shrink-0">
      <div
        className="flex items-end gap-[2px] h-5"
        aria-label="Latency history sparkline"
      >
        {padded.map((sample, idx) => {
          if (!sample || sample.latencyMs === null) {
            return (
              <span
                key={idx}
                className="w-[2.5px] h-1 rounded-full bg-slate-200 dark:bg-slate-700"
              />
            );
          }
          const ratio = Math.min(1, Math.max(0.18, sample.latencyMs / maxVal));
          const heightPx = Math.round(ratio * 18);
          const tone = getLatencyTone(sample.latencyMs);
          return (
            <span
              key={sample.timestamp + '-' + idx}
              style={{ height: `${heightPx}px` }}
              className={`w-[2.5px] rounded-full transition-all duration-150 ${tone.barClass}`}
            />
          );
        })}
      </div>

      {showReadout && (
        <span
          className={`font-mono tabular-nums text-sm font-medium min-w-[66px] text-right whitespace-nowrap ${currentTone.textClass}`}
        >
          {currentMs !== null ? `${currentMs.toFixed(1)} ms` : '— ms'}
        </span>
      )}
    </div>
  );
};

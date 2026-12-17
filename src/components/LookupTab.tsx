import React, { useEffect, useState } from 'react';
import {
  Clock,
  Copy,
  Globe,
  Loader2,
  MapPin,
  Search,
  Trash2,
} from 'lucide-react';
import { lookupIpOrDomain } from '../services/networkApi';
import { LookupHistoryItem } from '../types/network';
import { countryCodeToFlag, formatRelativeTime } from '../utils/subnet';

interface LookupTabProps {
  initialQuery?: string;
  history: LookupHistoryItem[];
  onAddHistory: (item: LookupHistoryItem) => void;
  onDeleteHistoryItem: (id: string) => void;
  onClearHistory: () => void;
  onCopy: (text: string, label?: string) => void;
}

const PRESET_QUERIES = ['8.8.8.8', '1.1.1.1', 'cloudflare.com', '2606:4700:4700::1111'];

export const LookupTab: React.FC<LookupTabProps> = ({
  initialQuery,
  history,
  onAddHistory,
  onDeleteHistoryItem,
  onClearHistory,
  onCopy,
}) => {
  const [query, setQuery] = useState(initialQuery || '');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [activeResult, setActiveResult] = useState<LookupHistoryItem | null>(
    history[0] || null,
  );

  const runLookup = async (target: string) => {
    const trimmed = target.trim();
    if (!trimmed) return;
    setLoading(true);
    setError(null);
    try {
      const result = await lookupIpOrDomain(trimmed);
      setActiveResult(result);
      onAddHistory(result);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Lookup failed');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (initialQuery) {
      setQuery(initialQuery);
      void runLookup(initialQuery);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialQuery]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    void runLookup(query);
  };

  return (
    <div className="space-y-6">
      {/* Search Card */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          IP &amp; Domain Lookup
        </h2>
        <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
          Inspect any IPv4, IPv6 address, or hostname via DNS + Geolocation lookup.
        </p>

        <form onSubmit={handleSubmit} className="mt-4 flex flex-col sm:flex-row gap-2.5">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-slate-400 absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="e.g. 8.8.8.8, 2606:4700:4700::1111, or github.com"
              className="w-full min-h-[44px] pl-10 pr-4 rounded-full bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200 dark:border-slate-700 text-sm font-mono text-slate-900 dark:text-slate-100 placeholder:font-sans placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-slate-900 dark:focus:ring-white"
            />
          </div>
          <button
            type="submit"
            disabled={loading || !query.trim()}
            className="min-h-[44px] px-6 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center justify-center gap-2 hover:opacity-90 disabled:opacity-50 transition-opacity whitespace-nowrap shrink-0"
          >
            {loading ? <Loader2 className="w-4 h-4 animate-spin" /> : <Search className="w-4 h-4" />}
            <span>{loading ? 'Resolving...' : 'Lookup'}</span>
          </button>
        </form>

        {/* Quick examples */}
        <div className="mt-3 flex items-center gap-2 flex-wrap">
          <span className="text-xs text-slate-400 dark:text-slate-500">Try:</span>
          {PRESET_QUERIES.map((preset) => (
            <button
              key={preset}
              type="button"
              onClick={() => {
                setQuery(preset);
                void runLookup(preset);
              }}
              className="px-3 py-1 rounded-full text-xs font-mono bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700 transition-colors"
            >
              {preset}
            </button>
          ))}
        </div>

        {error && (
          <div className="mt-3 p-3 rounded-2xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 text-xs text-rose-700 dark:text-rose-300">
            {error}
          </div>
        )}
      </section>

      {/* Active Result */}
      {activeResult && (
        <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
          <div className="flex items-start justify-between gap-4 pb-4 border-b border-slate-100 dark:border-slate-800">
            <div className="min-w-0">
              <div className="text-xs text-slate-500 dark:text-slate-400 flex items-center gap-1.5">
                <span>{activeResult.queryType}</span>
                {activeResult.query !== activeResult.resolvedIp && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span className="font-mono truncate">{activeResult.query}</span>
                  </>
                )}
                {activeResult.isFallback && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span className="text-amber-600 dark:text-amber-400">Offline fallback</span>
                  </>
                )}
              </div>
              <div className="mt-1 font-mono tabular-nums text-2xl font-bold text-slate-900 dark:text-white break-all">
                {activeResult.resolvedIp}
              </div>
              <div className="mt-1 flex items-center gap-2 text-sm text-slate-700 dark:text-slate-300">
                <span>{countryCodeToFlag(activeResult.countryCode)}</span>
                <span>
                  {[activeResult.city, activeResult.region, activeResult.country]
                    .filter(Boolean)
                    .join(', ')}
                </span>
              </div>
            </div>

            <button
              type="button"
              onClick={() => onCopy(activeResult.resolvedIp, 'Resolved IP')}
              className="min-h-[40px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1.5 shrink-0"
            >
              <Copy className="w-3.5 h-3.5" />
              <span>Copy</span>
            </button>
          </div>

          <div className="mt-4 grid grid-cols-2 sm:grid-cols-4 gap-4 text-sm">
            <div>
              <div className="text-xs text-slate-500 dark:text-slate-400">ISP / Organization</div>
              <div className="mt-0.5 font-medium text-slate-900 dark:text-slate-100">
                {activeResult.isp}
              </div>
            </div>
            <div>
              <div className="text-xs text-slate-500 dark:text-slate-400">ASN</div>
              <div className="mt-0.5 font-mono font-medium text-slate-900 dark:text-slate-100">
                {activeResult.asn}
              </div>
            </div>
            <div>
              <div className="text-xs text-slate-500 dark:text-slate-400">Time zone</div>
              <div className="mt-0.5 font-medium text-slate-900 dark:text-slate-100">
                {activeResult.timezone}
              </div>
            </div>
            <div>
              <div className="text-xs text-slate-500 dark:text-slate-400">Coordinates</div>
              <div className="mt-0.5 font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100 inline-flex items-center gap-1">
                <MapPin className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                <span>
                  {activeResult.latitude.toFixed(2)}, {activeResult.longitude.toFixed(2)}
                </span>
              </div>
            </div>
          </div>
        </section>
      )}

      {/* Lookup History */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <div className="flex items-center justify-between gap-2 mb-3">
          <div className="flex items-center gap-2">
            <Clock className="w-4 h-4 text-slate-500 dark:text-slate-400" />
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Recent Lookups
            </h3>
          </div>
          {history.length > 0 && (
            <button
              type="button"
              onClick={onClearHistory}
              className="text-xs font-medium text-slate-500 hover:text-rose-600 dark:text-slate-400 dark:hover:text-rose-400 transition-colors"
            >
              Clear all
            </button>
          )}
        </div>

        {history.length === 0 ? (
          <div className="py-8 text-center text-sm text-slate-500 dark:text-slate-400">
            <Globe className="w-6 h-6 mx-auto mb-2 text-slate-300 dark:text-slate-600" />
            No lookup history yet. Search an IP or domain above.
          </div>
        ) : (
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {history.map((item) => (
              <div
                key={item.id}
                className="py-3 flex items-center justify-between gap-3"
              >
                <button
                  type="button"
                  onClick={() => {
                    setActiveResult(item);
                    setQuery(item.query);
                  }}
                  className="min-w-0 flex-1 text-left group"
                >
                  <div className="flex items-center gap-2">
                    <span className="text-sm">{countryCodeToFlag(item.countryCode)}</span>
                    <span className="font-mono text-sm font-semibold text-slate-900 dark:text-slate-100 group-hover:underline truncate">
                      {item.query}
                    </span>
                    {item.query !== item.resolvedIp && (
                      <span className="font-mono text-xs text-slate-400 truncate">
                        → {item.resolvedIp}
                      </span>
                    )}
                  </div>
                  <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400 truncate">
                    {item.isp} · {item.country} · {formatRelativeTime(item.lookedUpAt)}
                  </div>
                </button>

                <button
                  type="button"
                  onClick={() => onDeleteHistoryItem(item.id)}
                  aria-label={`Remove ${item.query} from history`}
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-400 hover:text-rose-600 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
};

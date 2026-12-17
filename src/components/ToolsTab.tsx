import React, { useState } from 'react';
import {
  Calculator,
  Copy,
  FileSearch,
  Globe,
  Loader2,
  Search,
} from 'lucide-react';
import { performDnsLookup } from '../services/networkApi';
import { ConnectionDetails, DnsRecordResult, IpMetadata, LocalNetworkInfo } from '../types/network';
import { calculateIpv4Subnet } from '../utils/subnet';

interface ToolsTabProps {
  ipv4: IpMetadata;
  localNet: LocalNetworkInfo;
  connectionDetails: ConnectionDetails;
  onCopy: (text: string, label?: string) => void;
}

type ToolSubTab = 'subnet' | 'dns' | 'headers';

const RECORD_TYPES: Array<'A' | 'AAAA' | 'MX' | 'TXT' | 'NS' | 'CNAME'> = [
  'A',
  'AAAA',
  'MX',
  'TXT',
  'NS',
  'CNAME',
];

export const ToolsTab: React.FC<ToolsTabProps> = ({
  ipv4,
  localNet,
  connectionDetails,
  onCopy,
}) => {
  const [activeTool, setActiveTool] = useState<ToolSubTab>('subnet');

  // Subnet calculator state
  const [cidrInput, setCidrInput] = useState('192.168.1.0/24');
  const subnet = calculateIpv4Subnet(cidrInput);

  // DNS Lookup state
  const [dnsDomain, setDnsDomain] = useState('cloudflare.com');
  const [dnsType, setDnsType] = useState<'A' | 'AAAA' | 'MX' | 'TXT' | 'NS' | 'CNAME'>('A');
  const [dnsRecords, setDnsRecords] = useState<DnsRecordResult[]>([]);
  const [dnsLoading, setDnsLoading] = useState(false);
  const [dnsError, setDnsError] = useState<string | null>(null);
  const [dnsQueried, setDnsQueried] = useState(false);

  // Header inspector state
  const [httpHeaders, setHttpHeaders] = useState<Array<[string, string]>>([]);
  const [headersLoading, setHeadersLoading] = useState(false);
  const [headersNote, setHeadersNote] = useState<string | null>(null);

  const handleDnsSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setDnsLoading(true);
    setDnsError(null);
    setDnsQueried(true);
    try {
      const results = await performDnsLookup(dnsDomain, dnsType);
      setDnsRecords(results);
    } catch (err) {
      setDnsRecords([]);
      setDnsError(err instanceof Error ? err.message : 'DNS lookup failed');
    } finally {
      setDnsLoading(false);
    }
  };

  const handleProbeHeaders = async () => {
    setHeadersLoading(true);
    setHeadersNote(null);
    try {
      const res = await fetch('https://httpbin.org/get', { cache: 'no-store' });
      const headerEntries: Array<[string, string]> = [];
      res.headers.forEach((value, key) => {
        headerEntries.push([key, value]);
      });
      const json = await res.json();
      if (json.headers) {
        Object.entries(json.headers).forEach(([k, v]) => {
          headerEntries.push([`Echo-${k}`, String(v)]);
        });
      }
      setHttpHeaders(headerEntries);
    } catch {
      setHeadersNote('Remote echo endpoint unreachable or blocked; showing local browser transport telemetry below.');
    } finally {
      setHeadersLoading(false);
    }
  };

  const handleSliderChange = (prefix: number) => {
    const baseIp = cidrInput.split('/')[0] || '192.168.1.0';
    setCidrInput(`${baseIp}/${prefix}`);
  };

  const currentPrefix = Number(cidrInput.split('/')[1] ?? 24);

  return (
    <div className="space-y-6">
      {/* Sub-navigation Segmented Control */}
      <div className="p-1 rounded-full bg-slate-200/70 dark:bg-[#161922] border border-slate-200/60 dark:border-slate-800 grid grid-cols-3 gap-1">
        <button
          type="button"
          onClick={() => setActiveTool('subnet')}
          className={`min-h-[40px] px-3 rounded-full text-xs font-semibold inline-flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap ${
            activeTool === 'subnet'
              ? 'bg-white dark:bg-[#242938] text-slate-900 dark:text-white shadow-xs'
              : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
          }`}
        >
          <Calculator className="w-3.5 h-3.5" />
          <span>Subnet</span>
        </button>
        <button
          type="button"
          onClick={() => setActiveTool('dns')}
          className={`min-h-[40px] px-3 rounded-full text-xs font-semibold inline-flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap ${
            activeTool === 'dns'
              ? 'bg-white dark:bg-[#242938] text-slate-900 dark:text-white shadow-xs'
              : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
          }`}
        >
          <Globe className="w-3.5 h-3.5" />
          <span>DNS Lookup</span>
        </button>
        <button
          type="button"
          onClick={() => setActiveTool('headers')}
          className={`min-h-[40px] px-3 rounded-full text-xs font-semibold inline-flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap ${
            activeTool === 'headers'
              ? 'bg-white dark:bg-[#242938] text-slate-900 dark:text-white shadow-xs'
              : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
          }`}
        >
          <FileSearch className="w-3.5 h-3.5" />
          <span>Headers</span>
        </button>
      </div>

      {/* 1. SUBNET CALCULATOR */}
      {activeTool === 'subnet' && (
        <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-5">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              IPv4 CIDR Subnet Calculator
            </h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              Calculate network boundaries, usable host range, wildcard masks, and binary bitmasks.
            </p>
          </div>

          <div className="space-y-3">
            <input
              type="text"
              value={cidrInput}
              onChange={(e) => setCidrInput(e.target.value)}
              placeholder="192.168.1.0/24"
              className="w-full min-h-[44px] px-4 rounded-full bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200 dark:border-slate-700 font-mono text-sm text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-slate-900 dark:focus:ring-white"
            />

            <div className="flex items-center gap-3">
              <span className="font-mono text-xs text-slate-500 dark:text-slate-400 w-10">
                /{Number.isFinite(currentPrefix) ? currentPrefix : 24}
              </span>
              <input
                type="range"
                min={0}
                max={32}
                value={Number.isFinite(currentPrefix) ? Math.min(32, Math.max(0, currentPrefix)) : 24}
                onChange={(e) => handleSliderChange(Number(e.target.value))}
                className="flex-1 accent-[#111111] dark:accent-white"
              />
            </div>

            <div className="flex flex-wrap gap-2">
              {['10.0.0.0/8', '172.16.0.0/12', '192.168.1.0/24', `${ipv4.ip}/24`].map((preset) => (
                <button
                  key={preset}
                  type="button"
                  onClick={() => setCidrInput(preset)}
                  className="px-3 py-1 rounded-full text-xs font-mono bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700"
                >
                  {preset}
                </button>
              ))}
            </div>
          </div>

          {!subnet ? (
            <div className="p-3 rounded-2xl bg-rose-50 dark:bg-rose-950/40 text-xs text-rose-700 dark:text-rose-300">
              Enter a valid IPv4 CIDR block (e.g., 192.168.1.0/24).
            </div>
          ) : (
            <div className="space-y-3 pt-2 border-t border-slate-100 dark:border-slate-800 text-sm">
              {[
                ['Network address', subnet.networkAddress],
                ['Broadcast address', subnet.broadcastAddress],
                ['Usable host range', `${subnet.firstUsableHost} – ${subnet.lastUsableHost}`],
                ['Usable hosts', subnet.usableHosts.toLocaleString()],
                ['Subnet mask', subnet.subnetMask],
                ['Wildcard mask', subnet.wildcardMask],
                ['Classification', `${subnet.ipClass} · ${subnet.isPrivate ? 'Private RFC 1918/6598' : 'Public Routable'}`],
                ['Binary mask', subnet.binaryMask],
              ].map(([label, val]) => (
                <div key={label} className="flex items-baseline justify-between gap-4">
                  <span className="text-xs sm:text-sm text-slate-500 dark:text-slate-400 shrink-0">
                    {label}
                  </span>
                  <button
                    type="button"
                    onClick={() => onCopy(val, label)}
                    className="font-mono tabular-nums text-xs sm:text-sm font-medium text-slate-900 dark:text-slate-100 text-right hover:underline break-all"
                    title={`Copy ${label}`}
                  >
                    {val}
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>
      )}

      {/* 2. DNS LOOKUP */}
      {activeTool === 'dns' && (
        <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              DNS-over-HTTPS Lookup
            </h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              Query live DNS records via Google Public DNS (<span className="font-mono">dns.google</span>).
            </p>
          </div>

          <form onSubmit={handleDnsSubmit} className="space-y-3">
            <div className="flex flex-col sm:flex-row gap-2">
              <input
                type="text"
                value={dnsDomain}
                onChange={(e) => setDnsDomain(e.target.value)}
                placeholder="example.com"
                className="flex-1 min-h-[44px] px-4 rounded-full bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200 dark:border-slate-700 font-mono text-sm text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-slate-900 dark:focus:ring-white"
              />
              <button
                type="submit"
                disabled={dnsLoading || !dnsDomain.trim()}
                className="min-h-[44px] px-6 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center justify-center gap-2 shrink-0"
              >
                {dnsLoading ? <Loader2 className="w-4 h-4 animate-spin" /> : <Search className="w-4 h-4" />}
                <span>Query</span>
              </button>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {RECORD_TYPES.map((type) => (
                <button
                  key={type}
                  type="button"
                  onClick={() => setDnsType(type)}
                  className={`px-3 py-1.5 rounded-full text-xs font-mono font-semibold transition-colors ${
                    dnsType === type
                      ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111]'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                  }`}
                >
                  {type}
                </button>
              ))}
            </div>
          </form>

          {dnsError && (
            <div className="p-3 rounded-2xl bg-rose-50 dark:bg-rose-950/40 text-xs text-rose-700 dark:text-rose-300">
              {dnsError}
            </div>
          )}

          {dnsQueried && !dnsLoading && !dnsError && dnsRecords.length === 0 && (
            <div className="py-6 text-center text-xs text-slate-500 dark:text-slate-400">
              No {dnsType} records found for {dnsDomain}.
            </div>
          )}

          {dnsRecords.length > 0 && (
            <div className="divide-y divide-slate-100 dark:divide-slate-800 pt-2 border-t border-slate-100 dark:border-slate-800">
              {dnsRecords.map((rec, idx) => (
                <div key={idx} className="py-3 flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
                      <span className="font-mono font-semibold text-slate-800 dark:text-slate-200">
                        {rec.typeName}
                      </span>
                      <span>·</span>
                      <span className="font-mono tabular-nums">TTL {rec.TTL}s</span>
                    </div>
                    <div className="mt-1 font-mono text-xs sm:text-sm text-slate-900 dark:text-slate-100 break-all">
                      {rec.data}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onCopy(rec.data, `${rec.typeName} record`)}
                    className="w-8 h-8 rounded-full flex items-center justify-center text-slate-400 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 shrink-0"
                  >
                    <Copy className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>
      )}

      {/* 3. HEADER & TRANSPORT INSPECTOR */}
      {activeTool === 'headers' && (
        <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
          <div className="flex items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                Header &amp; Transport Inspector
              </h2>
              <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                Inspect browser transport metadata and live HTTP echo headers.
              </p>
            </div>
            <button
              type="button"
              onClick={handleProbeHeaders}
              disabled={headersLoading}
              className="min-h-[40px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1.5 shrink-0"
            >
              {headersLoading && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
              <span>Probe HTTP Headers</span>
            </button>
          </div>

          <div className="space-y-2.5 pt-2 border-t border-slate-100 dark:border-slate-800 text-sm">
            {[
              ['Origin IP', ipv4.ip],
              ['Protocol', connectionDetails.protocol],
              ['TLS / Cipher', `${connectionDetails.encryption} · ${connectionDetails.cipher}`],
              ['Network API Type', `${localNet.connectionType} (${localNet.effectiveRadio})`],
              [
                'Downlink Estimate',
                localNet.downlinkMbps !== null ? `${localNet.downlinkMbps} Mbps` : 'Not exposed by browser',
              ],
              ['User-Agent', typeof navigator !== 'undefined' ? navigator.userAgent : 'Unknown'],
            ].map(([label, value]) => (
              <div key={label} className="flex flex-col sm:flex-row sm:items-baseline justify-between gap-1 sm:gap-4">
                <span className="text-xs text-slate-500 dark:text-slate-400 shrink-0">{label}</span>
                <span className="font-mono text-xs text-slate-900 dark:text-slate-100 sm:text-right break-all">
                  {value}
                </span>
              </div>
            ))}
          </div>

          {headersNote && (
            <div className="p-3 rounded-2xl bg-amber-50 dark:bg-amber-950/30 text-xs text-amber-800 dark:text-amber-300">
              {headersNote}
            </div>
          )}

          {httpHeaders.length > 0 && (
            <div className="pt-3 border-t border-slate-100 dark:border-slate-800">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 mb-2">
                Echoed HTTP Headers
              </h3>
              <div className="space-y-2">
                {httpHeaders.map(([k, v], i) => (
                  <div
                    key={`${k}-${i}`}
                    className="flex flex-col sm:flex-row sm:items-baseline justify-between gap-1 text-xs"
                  >
                    <span className="font-mono font-semibold text-slate-700 dark:text-slate-300">
                      {k}
                    </span>
                    <span className="font-mono text-slate-500 dark:text-slate-400 sm:text-right break-all">
                      {v}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </section>
      )}
    </div>
  );
};

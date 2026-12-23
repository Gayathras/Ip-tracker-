import React, { useState } from 'react';
import {
  Activity,
  ArrowLeft,
  ArrowUpDown,
  Calculator,
  ChevronRight,
  Copy,
  FileSearch,
  Flame,
  Gauge,
  Globe,
  History,
  Loader2,
  RefreshCw,
  Search,
  ShieldCheck,
  Signal,
  Trash2,
  Tv,
} from 'lucide-react';
import { performDnsLookup, runDnsLeakTest } from '../services/networkApi';
import {
  ConnectionDetails,
  DnsLeakResult,
  DnsRecordResult,
  GlobalRegionNode,
  IpLogEntry,
  IpMetadata,
  LocalNetworkInfo,
  PingTarget,
  SpeedTestResult,
} from '../types/network';
import { calculateIpv4Subnet, countryCodeToFlag, formatRelativeTime } from '../utils/subnet';
import { DataUsageView } from './DataUsageView';
import { DataWasterView } from './DataWasterView';
import { GlobalPingAnalysis } from './GlobalPingAnalysis';
import { PingTab } from './PingTab';
import { SignalStrengthView } from './SignalStrengthView';
import { SpeedTestView } from './SpeedTestView';
import { VideoStreamTestView } from './VideoStreamTestView';

interface ToolsTabProps {
  ipv4: IpMetadata;
  localNet: LocalNetworkInfo;
  connectionDetails: ConnectionDetails;
  globalRegions: GlobalRegionNode[];
  ipLog: IpLogEntry[];
  speedHistory: SpeedTestResult[];
  pingTargets: PingTarget[];
  isPingPaused: boolean;
  showStatusBarMeter: boolean;
  dailyDataLimitMb: number;
  initialSubTool?: ToolSubView;
  onSubToolHandled?: () => void;
  onToggleStatusBarMeter: (enabled: boolean) => void;
  onChangeDailyLimitMb: (mb: number) => void;
  onTogglePingPause: () => void;
  onPingNow: () => void;
  onAddPingTarget: (host: string) => void;
  onRemovePingTarget: (id: string) => void;
  onRetestRegions: () => void;
  onClearIpLog: () => void;
  onSaveSpeedResult: (result: SpeedTestResult) => void;
  onClearSpeedHistory: () => void;
  onCopy: (text: string, label?: string) => void;
  onShareText: (text: string) => void;
}

export type ToolSubView =
  | 'hub'
  | 'speed_test'
  | 'signal_strength'
  | 'video_test'
  | 'data_waster'
  | 'data_usage'
  | 'live_ping'
  | 'global_ping'
  | 'dns_leak'
  | 'ip_log'
  | 'subnet'
  | 'dns'
  | 'headers';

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
  globalRegions,
  ipLog,
  speedHistory,
  pingTargets,
  isPingPaused,
  showStatusBarMeter,
  dailyDataLimitMb,
  initialSubTool,
  onSubToolHandled,
  onToggleStatusBarMeter,
  onChangeDailyLimitMb,
  onTogglePingPause,
  onPingNow,
  onAddPingTarget,
  onRemovePingTarget,
  onRetestRegions,
  onClearIpLog,
  onSaveSpeedResult,
  onClearSpeedHistory,
  onCopy,
  onShareText,
}) => {
  const [activeView, setActiveView] = useState<ToolSubView>(initialSubTool ?? 'hub');

  React.useEffect(() => {
    if (initialSubTool && initialSubTool !== 'hub') {
      setActiveView(initialSubTool);
      onSubToolHandled?.();
    }
  }, [initialSubTool, onSubToolHandled]);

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

  // DNS Leak Test state
  const [leakResult, setLeakResult] = useState<DnsLeakResult | null>(null);
  const [leakLoading, setLeakLoading] = useState(false);

  // Header inspector state
  const [httpHeaders, setHttpHeaders] = useState<Array<[string, string]>>([]);
  const [headersLoading, setHeadersLoading] = useState(false);
  const [headersNote, setHeadersNote] = useState<string | null>(null);

  const handleOpenDnsLeak = async () => {
    setActiveView('dns_leak');
    if (!leakResult) {
      await handleRunLeakTest();
    }
  };

  const handleRunLeakTest = async () => {
    setLeakLoading(true);
    try {
      const res = await runDnsLeakTest(localNet);
      setLeakResult(res);
    } finally {
      setLeakLoading(false);
    }
  };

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
      setHeadersNote(
        'Remote echo endpoint unreachable or blocked; showing local browser transport telemetry below.',
      );
    } finally {
      setHeadersLoading(false);
    }
  };

  const handleSliderChange = (prefix: number) => {
    const baseIp = cidrInput.split('/')[0] || '192.168.1.0';
    setCidrInput(`${baseIp}/${prefix}`);
  };

  const currentPrefix = Number(cidrInput.split('/')[1] ?? 24);

  const VIEW_TITLES: Record<ToolSubView, string> = {
    hub: 'Tools',
    speed_test: 'Speed test',
    signal_strength: 'Signal strength',
    video_test: 'Video streaming test',
    data_waster: 'Data waster',
    data_usage: 'Data usage & meter',
    live_ping: 'Live ping',
    global_ping: 'Global ping analysis',
    dns_leak: 'DNS leak test',
    ip_log: 'IP address log',
    subnet: 'Subnet calculator',
    dns: 'DNS lookup',
    headers: 'HTTP headers',
  };

  if (activeView !== 'hub') {
    return (
      <div className="space-y-4">
        {/* Back Navigation Bar */}
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => setActiveView('hub')}
            aria-label="Back to Tools"
            className="min-h-[40px] min-w-[40px] rounded-full bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-700 flex items-center justify-center text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            {VIEW_TITLES[activeView]}
          </h2>
        </div>

        {activeView === 'speed_test' && (
          <SpeedTestView
            connectionType={localNet.connectionType}
            history={speedHistory}
            onSaveResult={onSaveSpeedResult}
            onClearHistory={onClearSpeedHistory}
            onShareText={onShareText}
          />
        )}

        {activeView === 'signal_strength' && (
          <SignalStrengthView localNet={localNet} />
        )}

        {activeView === 'video_test' && (
          <VideoStreamTestView
            connectionType={localNet.connectionType}
            onShareText={onShareText}
          />
        )}

        {activeView === 'data_waster' && (
          <DataWasterView connectionType={localNet.connectionType} />
        )}

        {activeView === 'data_usage' && (
          <DataUsageView
            connectionType={localNet.connectionType}
            showStatusBarMeter={showStatusBarMeter}
            dailyDataLimitMb={dailyDataLimitMb}
            onToggleStatusBarMeter={onToggleStatusBarMeter}
            onChangeDailyLimitMb={onChangeDailyLimitMb}
          />
        )}

        {activeView === 'live_ping' && (
          <PingTab
            targets={pingTargets}
            globalRegions={globalRegions}
            isPaused={isPingPaused}
            onTogglePause={onTogglePingPause}
            onPingNow={onPingNow}
            onAddTarget={onAddPingTarget}
            onRemoveTarget={onRemovePingTarget}
            onRetestRegions={onRetestRegions}
            onOpenGlobalAnalysis={() => setActiveView('global_ping')}
            onShareStats={onShareText}
          />
        )}

        {activeView === 'global_ping' && (
          <GlobalPingAnalysis ipv4={ipv4} regions={globalRegions} />
        )}

        {activeView === 'dns_leak' && (
          <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  DNS Resolver Check
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Checks which DNS servers handle your lookups and whether queries are encrypted.
                </p>
              </div>
              <button
                type="button"
                onClick={() => void handleRunLeakTest()}
                disabled={leakLoading}
                className="min-h-[38px] px-4 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium inline-flex items-center gap-1.5 shrink-0"
              >
                {leakLoading ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <RefreshCw className="w-3.5 h-3.5" />
                )}
                <span>{leakLoading ? 'Testing...' : 'Re-run'}</span>
              </button>
            </div>

            {leakResult && (
              <div className="space-y-4 pt-2 border-t border-slate-100 dark:border-slate-800">
                <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/80 dark:border-slate-800 p-4 space-y-1.5">
                  <div className="text-xs font-semibold text-emerald-700 dark:text-emerald-400">
                    {leakResult.statusLabel}
                  </div>
                  <p className="text-xs text-slate-600 dark:text-slate-300">{leakResult.detail}</p>
                </div>

                <div className="space-y-2.5 text-sm">
                  <div className="flex items-baseline justify-between gap-4">
                    <span className="text-xs text-slate-500 dark:text-slate-400">
                      Detected Exit Resolver
                    </span>
                    <button
                      type="button"
                      onClick={() => onCopy(leakResult.resolverIp, 'Resolver IP')}
                      className="font-mono font-semibold text-slate-900 dark:text-slate-100 hover:underline"
                    >
                      {leakResult.resolverIp}
                    </button>
                  </div>
                  <div className="flex items-baseline justify-between gap-4">
                    <span className="text-xs text-slate-500 dark:text-slate-400">Provider</span>
                    <span className="font-medium text-slate-900 dark:text-slate-100 text-right">
                      {countryCodeToFlag(leakResult.countryCode)} {leakResult.resolverProvider}
                    </span>
                  </div>
                  <div className="flex items-baseline justify-between gap-4">
                    <span className="text-xs text-slate-500 dark:text-slate-400">Private DNS</span>
                    <span className="font-medium text-slate-900 dark:text-slate-100">
                      {leakResult.privateDns}
                    </span>
                  </div>
                  <div className="flex items-start justify-between gap-4">
                    <span className="text-xs text-slate-500 dark:text-slate-400">
                      Interface DNS
                    </span>
                    <div className="font-mono text-xs text-slate-900 dark:text-slate-100 text-right">
                      {leakResult.deviceDns.map((d) => (
                        <div key={d}>{d}</div>
                      ))}
                    </div>
                  </div>
                </div>
              </div>
            )}
          </section>
        )}

        {activeView === 'ip_log' && (
          <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  Public IP History ({ipLog.length})
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Unlimited log of every public IPv4 &amp; ISP change detected on your device.
                </p>
              </div>
              {ipLog.length > 0 && (
                <button
                  type="button"
                  onClick={onClearIpLog}
                  className="px-3 py-1.5 rounded-full border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-600 dark:text-slate-300 hover:text-rose-600 inline-flex items-center gap-1"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                  <span>Clear</span>
                </button>
              )}
            </div>

            {ipLog.length === 0 ? (
              <div className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                No IP changes recorded yet. Pull down on Home to refresh and log.
              </div>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {ipLog.map((entry) => (
                  <div key={entry.id} className="py-3 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <button
                        type="button"
                        onClick={() => onCopy(entry.ip, 'Logged IP')}
                        className="font-mono tabular-nums text-sm font-bold text-slate-900 dark:text-slate-100 hover:underline text-left"
                      >
                        {entry.ip}
                      </button>
                      <div className="text-xs text-slate-500 dark:text-slate-400 truncate">
                        {countryCodeToFlag(entry.countryCode)} {entry.country} · {entry.isp}
                      </div>
                    </div>
                    <div className="text-right shrink-0">
                      <div className="text-xs font-medium text-slate-700 dark:text-slate-300">
                        {entry.connectionType}
                      </div>
                      <div className="text-[11px] text-slate-400 dark:text-slate-500 font-mono">
                        {formatRelativeTime(entry.timestamp)}
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>
        )}

        {activeView === 'subnet' && (
          <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-5">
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
                {['10.0.0.0/8', '172.16.0.0/12', '192.168.1.0/24', `${ipv4.ip}/24`].map(
                  (preset) => (
                    <button
                      key={preset}
                      type="button"
                      onClick={() => setCidrInput(preset)}
                      className="px-3 py-1 rounded-full text-xs font-mono bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700"
                    >
                      {preset}
                    </button>
                  ),
                )}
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
                  [
                    'Classification',
                    `${subnet.ipClass} · ${subnet.isPrivate ? 'Private RFC 1918/6598' : 'Public Routable'}`,
                  ],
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

        {activeView === 'dns' && (
          <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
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
                  {dnsLoading ? (
                    <Loader2 className="w-4 h-4 animate-spin" />
                  ) : (
                    <Search className="w-4 h-4" />
                  )}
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

        {activeView === 'headers' && (
          <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  Header &amp; Transport Inspector
                </h3>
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
                  localNet.downlinkMbps !== null
                    ? `${localNet.downlinkMbps} Mbps`
                    : 'Not exposed by browser',
                ],
                ['User-Agent', typeof navigator !== 'undefined' ? navigator.userAgent : 'Unknown'],
              ].map(([label, value]) => (
                <div
                  key={label}
                  className="flex flex-col sm:flex-row sm:items-baseline justify-between gap-1 sm:gap-4"
                >
                  <span className="text-xs text-slate-500 dark:text-slate-400 shrink-0">
                    {label}
                  </span>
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
                <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 mb-2">
                  Echoed HTTP Headers
                </h4>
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
  }

  // Hub Menu matching video Tools screen (00:08)
  const hubItems: Array<{
    id: ToolSubView;
    title: string;
    subtitle: string;
    icon: React.ComponentType<{ className?: string }>;
    onOpen: () => void;
  }> = [
    {
      id: 'speed_test',
      title: 'Speed test',
      subtitle: 'Measure download, upload, ping, and jitter in real time.',
      icon: Gauge,
      onOpen: () => setActiveView('speed_test'),
    },
    {
      id: 'signal_strength',
      title: 'Signal strength',
      subtitle: `Check ${localNet.connectionType} quality, dBm trend, and stability.`,
      icon: Signal,
      onOpen: () => setActiveView('signal_strength'),
    },
    {
      id: 'video_test',
      title: 'Video streaming test',
      subtitle: 'Check 4K, 1440p, 1080p, and 720p playback readiness.',
      icon: Tv,
      onOpen: () => setActiveView('video_test'),
    },
    {
      id: 'data_waster',
      title: 'Data waster',
      subtitle: 'Controlled multi-stream download load test with safety cap.',
      icon: Flame,
      onOpen: () => setActiveView('data_waster'),
    },
    {
      id: 'data_usage',
      title: 'Data usage & speed meter',
      subtitle: 'Live status bar speed meter and Wi-Fi / Mobile usage tracker.',
      icon: ArrowUpDown,
      onOpen: () => setActiveView('data_usage'),
    },
    {
      id: 'live_ping',
      title: 'Live ping',
      subtitle: 'Measure the latency to your targets in real time.',
      icon: Activity,
      onOpen: () => setActiveView('live_ping'),
    },
    {
      id: 'global_ping',
      title: 'Global ping analysis',
      subtitle: 'Check your latency to cities around the world.',
      icon: Globe,
      onOpen: () => setActiveView('global_ping'),
    },
    {
      id: 'dns_leak',
      title: 'DNS leak test',
      subtitle: 'See which DNS servers your device uses.',
      icon: ShieldCheck,
      onOpen: () => void handleOpenDnsLeak(),
    },
    {
      id: 'ip_log',
      title: 'IP address log',
      subtitle: `Changes to your public IP (${ipLog.length} recorded).`,
      icon: History,
      onOpen: () => setActiveView('ip_log'),
    },
    {
      id: 'subnet',
      title: 'CIDR subnet calculator',
      subtitle: 'Network boundaries, masks, and usable host ranges.',
      icon: Calculator,
      onOpen: () => setActiveView('subnet'),
    },
    {
      id: 'dns',
      title: 'DNS record lookup',
      subtitle: 'Query live A, AAAA, MX, TXT, NS, and CNAME records.',
      icon: Search,
      onOpen: () => setActiveView('dns'),
    },
    {
      id: 'headers',
      title: 'Header & TLS inspector',
      subtitle: 'Inspect browser transport protocol and echo headers.',
      icon: FileSearch,
      onOpen: () => setActiveView('headers'),
    },
  ];

  return (
    <div className="space-y-4">
      <div>
        <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">Tools</h2>
        <p className="text-xs text-slate-500 dark:text-slate-400">
          All diagnostics, live telemetry, and unlimited history unlocked.
        </p>
      </div>

      <div className="space-y-2.5">
        {hubItems.map((item) => {
          const Icon = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              onClick={item.onOpen}
              className="w-full rounded-2xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 px-4 py-4 flex items-center justify-between gap-3 text-left hover:bg-slate-50 dark:hover:bg-[#1D2230] transition-colors"
            >
              <div className="flex items-start gap-3.5 min-w-0">
                <span className="w-9 h-9 rounded-xl bg-slate-100 dark:bg-slate-800/80 flex items-center justify-center text-slate-700 dark:text-slate-200 shrink-0 mt-0.5">
                  <Icon className="w-4 h-4" />
                </span>
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                    {item.title}
                  </div>
                  <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                    {item.subtitle}
                  </div>
                </div>
              </div>
              <ChevronRight className="w-4 h-4 text-slate-400 shrink-0" />
            </button>
          );
        })}
      </div>
    </div>
  );
};

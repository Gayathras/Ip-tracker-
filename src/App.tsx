import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Activity,
  Bookmark,
  Check,
  Home,
  Loader2,
  Search,
  Settings,
  Wrench,
} from 'lucide-react';
import { HomeDashboard } from './components/HomeDashboard';
import { LookupTab } from './components/LookupTab';
import { OfflinePage } from './components/OfflinePage';
import { PingTab } from './components/PingTab';
import { SettingsTab } from './components/SettingsTab';
import { ToolsTab, ToolSubView } from './components/ToolsTab';
import { WidgetPreview } from './components/WidgetPreview';
import {
  FALLBACK_IPV4,
  FALLBACK_IPV6,
  GLOBAL_REGIONS_BASE,
  fetchCloudflareTrace,
  fetchPublicIpv4,
  fetchPublicIpv6,
  gatherConnectionDetails,
  gatherLocalNetworkInfo,
  measureGlobalRegions,
  measureHttpPing,
} from './services/networkApi';
import {
  formatSpeedRate,
  LiveTrafficSnapshot,
  trafficTracker,
} from './services/trafficTracker';
import {
  AppSettings,
  ConnectionDetails,
  DashboardCardConfig,
  GlobalRegionNode,
  IpLogEntry,
  IpMetadata,
  Ipv6Metadata,
  LocalNetworkInfo,
  LookupHistoryItem,
  PingTarget,
  SpeedTestResult,
  TabId,
} from './types/network';

const SETTINGS_STORAGE_KEY = 'ipfinder_settings_v1';
const HISTORY_STORAGE_KEY = 'ipfinder_history_v1';
const IP_LOG_STORAGE_KEY = 'ipfinder_ip_log_v1';
const SPEED_HISTORY_STORAGE_KEY = 'ipfinder_speed_history_v1';

const DEFAULT_CARDS: DashboardCardConfig[] = [
  { id: 'hero_ipv4', label: 'Public IPv4 Summary', visible: true },
  { id: 'ipv6', label: 'IPv6 Address & Region', visible: true },
  { id: 'live_ping', label: 'Live Ping Sparklines', visible: true },
  { id: 'global_latency', label: 'Global Edge Latency', visible: true },
  { id: 'local_network', label: 'Local Network Interface', visible: true },
  { id: 'connection_details', label: 'Connection & TLS Details', visible: true },
];

const DEFAULT_SETTINGS: AppSettings = {
  theme: 'light',
  widgetTheme: 'dark-glass',
  widgetShowLatency: true,
  refreshIntervalSec: 30,
  dataSource: 'auto',
  showStatusBarMeter: true,
  dailyDataLimitMb: 500,
  cards: DEFAULT_CARDS,
};

const INITIAL_PING_TARGETS: PingTarget[] = [
  {
    id: 'google-dns',
    name: 'Google DNS',
    host: 'dns.google',
    url: 'https://dns.google/resolve?name=example.com&type=A',
    samples: [],
    currentMs: null,
    status: 'idle',
  },
  {
    id: 'cloudflare-dns',
    name: 'Cloudflare DNS',
    host: 'one.one.one.one',
    url: 'https://cloudflare-dns.com/dns-query?name=example.com&type=A',
    samples: [],
    currentMs: null,
    status: 'idle',
  },
];

function loadSavedSettings(): AppSettings {
  try {
    const raw = localStorage.getItem(SETTINGS_STORAGE_KEY);
    if (!raw) return DEFAULT_SETTINGS;
    const parsed = JSON.parse(raw) as Partial<AppSettings>;
    return {
      ...DEFAULT_SETTINGS,
      ...parsed,
      cards:
        Array.isArray(parsed.cards) && parsed.cards.length === DEFAULT_CARDS.length
          ? parsed.cards
          : DEFAULT_CARDS,
    };
  } catch {
    return DEFAULT_SETTINGS;
  }
}

function loadSavedHistory(): LookupHistoryItem[] {
  try {
    const raw = localStorage.getItem(HISTORY_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function loadSavedIpLog(): IpLogEntry[] {
  try {
    const raw = localStorage.getItem(IP_LOG_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function loadSavedSpeedHistory(): SpeedTestResult[] {
  try {
    const raw = localStorage.getItem(SPEED_HISTORY_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export default function App() {
  const [settings, setSettings] = useState<AppSettings>(loadSavedSettings);
  const [history, setHistory] = useState<LookupHistoryItem[]>(loadSavedHistory);
  const [ipLog, setIpLog] = useState<IpLogEntry[]>(loadSavedIpLog);
  const [speedHistory, setSpeedHistory] = useState<SpeedTestResult[]>(loadSavedSpeedHistory);
  const [activeTab, setActiveTab] = useState<TabId>('home');
  const [toolsSubView, setToolsSubView] = useState<ToolSubView>('hub');
  const [lookupSeed, setLookupSeed] = useState<string | undefined>(undefined);

  const [ipv4, setIpv4] = useState<IpMetadata>(FALLBACK_IPV4);
  const [ipv6, setIpv6] = useState<Ipv6Metadata>(FALLBACK_IPV6);
  const [localNet, setLocalNet] = useState<LocalNetworkInfo>({
    connectionType: 'Cellular',
    effectiveRadio: '5G',
    downlinkMbps: null,
    localIpv4: '10.164.145.166/32',
    localIpv4Source: 'sandbox-estimate',
    subnetMask: '255.255.255.255',
    localIpv6: `${FALLBACK_IPV6.ip}/64`,
    dnsServers: ['172.16.206.49', '172.16.206.50'],
    privateDns: 'Off',
    isSandboxedEstimate: true,
  });
  const [connectionDetails, setConnectionDetails] = useState<ConnectionDetails>({
    dataCenterCountry: 'Japan',
    dataCenterCountryCode: 'JP',
    dataCenterCode: 'NRT',
    latencyMs: 11,
    connectedOver: 'IPv4',
    protocol: 'HTTPS (HTTP/2)',
    encryption: 'TLS 1.3',
    cipher: 'AEAD-AES128-GCM-SHA256',
  });

  const [pingTargets, setPingTargets] = useState<PingTarget[]>(INITIAL_PING_TARGETS);
  const [isPingPaused, setIsPingPaused] = useState(false);
  const [globalRegions, setGlobalRegions] = useState<GlobalRegionNode[]>(
    GLOBAL_REGIONS_BASE.map((r) => ({
      ...r,
      latencyMs: r.estimatedBaselineMs,
      distanceKm: Math.round(r.estimatedBaselineMs * 95),
      lightSpeedMinMs: Math.max(4, Math.round(r.estimatedBaselineMs * 0.95)),
    })),
  );

  const [isInitialLoading, setIsInitialLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(true);
  const [isOnline, setIsOnline] = useState<boolean>(
    typeof navigator !== 'undefined' ? navigator.onLine : true,
  );
  const [previewOffline, setPreviewOffline] = useState(false);
  const [offlineToolsBypass, setOfflineToolsBypass] = useState(false);
  const [countdownSec, setCountdownSec] = useState<number>(settings.refreshIntervalSec);
  const [toastMessage, setToastMessage] = useState<string | null>(null);
  const [liveTraffic, setLiveTraffic] = useState<LiveTrafficSnapshot>(() =>
    trafficTracker.getSnapshot(),
  );
  const toastTimerRef = useRef<number | null>(null);
  const widgetRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    return trafficTracker.subscribe(setLiveTraffic);
  }, []);

  useEffect(() => {
    trafficTracker.setConnectionType(localNet.connectionType);
  }, [localNet.connectionType]);

  useEffect(() => {
    const handleOnline = () => {
      setIsOnline(true);
      setOfflineToolsBypass(false);
      void refreshNetworkState();
    };
    const handleOffline = () => {
      setIsOnline(false);
      setOfflineToolsBypass(false);
    };
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Sync Tailwind dark class
  useEffect(() => {
    const root = document.documentElement;
    if (settings.theme === 'dark') {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [settings.theme]);

  // Persist settings & history
  useEffect(() => {
    try {
      localStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(settings));
    } catch {
      // ignore storage quota errors
    }
  }, [settings]);

  useEffect(() => {
    try {
      localStorage.setItem(HISTORY_STORAGE_KEY, JSON.stringify(history));
    } catch {
      // ignore
    }
  }, [history]);

  useEffect(() => {
    try {
      localStorage.setItem(IP_LOG_STORAGE_KEY, JSON.stringify(ipLog));
    } catch {
      // ignore
    }
  }, [ipLog]);

  useEffect(() => {
    try {
      localStorage.setItem(SPEED_HISTORY_STORAGE_KEY, JSON.stringify(speedHistory));
    } catch {
      // ignore
    }
  }, [speedHistory]);

  const showToast = useCallback((msg: string) => {
    setToastMessage(msg);
    if (toastTimerRef.current) {
      window.clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = window.setTimeout(() => {
      setToastMessage(null);
    }, 2400);
  }, []);

  const handleCopy = useCallback(
    async (text: string, label = 'Value') => {
      try {
        await navigator.clipboard.writeText(text);
        showToast(`${label} copied to clipboard`);
      } catch {
        showToast(`Could not access clipboard`);
      }
    },
    [showToast],
  );

  const refreshNetworkState = useCallback(async () => {
    setIsRefreshing(true);
    const startedAt = performance.now();
    try {
      const [v4, trace] = await Promise.all([
        fetchPublicIpv4(settings.dataSource),
        fetchCloudflareTrace(),
      ]);
      setIpv4(v4);

      const v6 = await fetchPublicIpv6(v4);
      setIpv6(v6);

      const [localInfo, regions] = await Promise.all([
        gatherLocalNetworkInfo(v6),
        measureGlobalRegions(v4.latitude, v4.longitude, trace?.rttMs ?? null),
      ]);
      setLocalNet(localInfo);
      setGlobalRegions(regions);
      setConnectionDetails(gatherConnectionDetails(v4, v6, trace));

      if (!v4.isFallback) {
        setIpLog((prev) => {
          const latest = prev[0];
          if (latest && latest.ip === v4.ip && latest.isp === v4.isp) {
            return prev;
          }
          const entry: IpLogEntry = {
            id: `${Date.now()}`,
            ip: v4.ip,
            ipv6: v6.available ? v6.ip : null,
            country: v4.country,
            countryCode: v4.countryCode,
            isp: v4.isp,
            connectionType: localInfo.connectionType,
            timestamp: Date.now(),
          };
          return [entry, ...prev].slice(0, 100);
        });
      }
    } finally {
      const elapsed = performance.now() - startedAt;
      if (elapsed < 320) {
        await new Promise((r) => window.setTimeout(r, 320 - elapsed));
      }
      setIsRefreshing(false);
      setIsInitialLoading(false);
      setCountdownSec(settings.refreshIntervalSec);
    }
  }, [settings.dataSource, settings.refreshIntervalSec]);

  const showOfflinePage =
    (previewOffline || (!isOnline && settings.dataSource !== 'fallback')) &&
    !offlineToolsBypass;

  useEffect(() => {
    void refreshNetworkState();
  }, [refreshNetworkState]);

  // Live 1-second auto-refresh countdown timer
  useEffect(() => {
    if (!settings.refreshIntervalSec || settings.refreshIntervalSec <= 0) {
      setCountdownSec(0);
      return;
    }
    setCountdownSec(settings.refreshIntervalSec);
    const id = window.setInterval(() => {
      setCountdownSec((prev) => {
        if (prev <= 1) {
          void refreshNetworkState();
          return settings.refreshIntervalSec;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [settings.refreshIntervalSec, refreshNetworkState]);

  // Live ping loop
  const runPingCycle = useCallback(async () => {
    const targetsSnapshot = pingTargets;
    const results = await Promise.all(
      targetsSnapshot.map(async (target) => {
        const ms = await measureHttpPing(target.url);
        return { id: target.id, ms };
      }),
    );

    setPingTargets((prev) =>
      prev.map((t) => {
        const match = results.find((r) => r.id === t.id);
        if (!match) return t;
        const sample = { timestamp: Date.now(), latencyMs: match.ms };
        return {
          ...t,
          currentMs: match.ms,
          status: match.ms !== null ? 'ok' : 'timeout',
          samples: [...t.samples.slice(-29), sample],
        };
      }),
    );
  }, [pingTargets]);

  useEffect(() => {
    void runPingCycle();
    // Run initial seed burst for sparklines
    const burst = window.setTimeout(() => {
      void runPingCycle();
    }, 650);
    return () => window.clearTimeout(burst);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (isPingPaused) return;
    const interval = window.setInterval(() => {
      void runPingCycle();
    }, 3000);
    return () => window.clearInterval(interval);
  }, [isPingPaused, runPingCycle]);

  const handleShareSummary = async () => {
    const summary = [
      `Public IPv4: ${ipv4.ip}`,
      ipv6.ip ? `IPv6: ${ipv6.ip}` : null,
      `Location: ${ipv4.city ? `${ipv4.city}, ` : ''}${ipv4.country} (${ipv4.timezone})`,
      `ISP: ${ipv4.isp}`,
      `Edge: ${connectionDetails.dataCenterCountry} (${connectionDetails.dataCenterCode}) · ${connectionDetails.protocol}`,
    ]
      .filter(Boolean)
      .join('\n');

    if (navigator.share) {
      try {
        await navigator.share({
          title: 'IP Finder Network Summary',
          text: summary,
        });
        return;
      } catch {
        // user cancelled or unavailable; fall through to clipboard
      }
    }
    await handleCopy(summary, 'Network summary');
  };

  const handleInspectInLookup = (ip: string) => {
    setLookupSeed(ip);
    setActiveTab('lookup');
  };

  const handleAddPingTarget = (host: string) => {
    const id = `custom-${Date.now()}`;
    const newTarget: PingTarget = {
      id,
      name: host,
      host,
      url: `https://${host}/`,
      samples: [],
      currentMs: null,
      status: 'probing',
      isCustom: true,
    };
    setPingTargets((prev) => [...prev, newTarget]);
    void measureHttpPing(newTarget.url).then((ms) => {
      setPingTargets((prev) =>
        prev.map((t) =>
          t.id === id
            ? {
                ...t,
                currentMs: ms,
                status: ms !== null ? 'ok' : 'timeout',
                samples: [{ timestamp: Date.now(), latencyMs: ms }],
              }
            : t,
        ),
      );
    });
  };

  const handleRemovePingTarget = (id: string) => {
    setPingTargets((prev) => prev.filter((t) => t.id !== id));
  };

  const handleRetestRegions = async () => {
    const trace = await fetchCloudflareTrace();
    const updated = await measureGlobalRegions(
      ipv4.latitude,
      ipv4.longitude,
      trace?.rttMs ?? pingTargets[0]?.currentMs ?? null,
    );
    setGlobalRegions(updated);
    showToast('Global latency updated');
  };

  const handleAddHistory = (item: LookupHistoryItem) => {
    setHistory((prev) => {
      const filtered = prev.filter((p) => p.query.toLowerCase() !== item.query.toLowerCase());
      return [item, ...filtered].slice(0, 20);
    });
  };

  const handleSaveCurrentSnapshot = () => {
    handleAddHistory({
      id: `${Date.now()}`,
      query: ipv4.ip,
      resolvedIp: ipv4.ip,
      queryType: 'IPv4',
      country: ipv4.country,
      countryCode: ipv4.countryCode,
      region: ipv4.region,
      city: ipv4.city,
      isp: ipv4.isp,
      asn: ipv4.asn,
      timezone: ipv4.timezone,
      latitude: ipv4.latitude,
      longitude: ipv4.longitude,
      lookedUpAt: Date.now(),
      isFallback: ipv4.isFallback,
    });
    showToast('Saved current IP to Lookup history');
  };

  const handleScrollToWidget = () => {
    setActiveTab('home');
    window.setTimeout(() => {
      widgetRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 60);
  };

  const handleResetDefaults = () => {
    setSettings(DEFAULT_SETTINGS);
    setHistory([]);
    localStorage.removeItem(SETTINGS_STORAGE_KEY);
    localStorage.removeItem(HISTORY_STORAGE_KEY);
    showToast('Preferences and history reset');
  };

  const navItems: Array<{ id: TabId; label: string; icon: typeof Home }> = [
    { id: 'home', label: 'Home', icon: Home },
    { id: 'lookup', label: 'Lookup', icon: Search },
    { id: 'ping', label: 'Ping', icon: Activity },
    { id: 'tools', label: 'Tools', icon: Wrench },
    { id: 'settings', label: 'Settings', icon: Settings },
  ];

  const primaryPingMs = pingTargets[0]?.currentMs ?? null;

  return (
    <div className="min-h-screen bg-[#F7F8FA] dark:bg-[#0E1015] text-[#111318] dark:text-[#F1F3F7] pb-24 transition-colors">
      {/* Top App Header */}
      <header className="max-w-6xl mx-auto px-4 sm:px-6 pt-4 pb-3 flex items-center justify-between gap-4">
        <button
          type="button"
          onClick={() => setActiveTab('home')}
          className="flex items-center gap-2.5 text-xl font-semibold tracking-tight text-slate-900 dark:text-white whitespace-nowrap"
        >
          <span className="w-7 h-7 rounded-lg bg-[#111318] dark:bg-white flex items-center justify-center shrink-0">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <circle cx="12" cy="12" r="8" className="stroke-white dark:stroke-[#111318]" strokeWidth="2" />
              <line x1="4" y1="12" x2="20" y2="12" className="stroke-white/60 dark:stroke-[#111318]/50" strokeWidth="1.5" />
              <circle cx="12" cy="12" r="2" className="fill-white dark:fill-[#111318]" />
              <circle cx="17.5" cy="6.5" r="2" fill="#10B981" />
            </svg>
          </span>
          <span>IP Finder</span>
        </button>

        <div className="flex items-center gap-1.5">
          {settings.showStatusBarMeter !== false && (
            <button
              type="button"
              onClick={() => {
                setToolsSubView('data_usage');
                setActiveTab('tools');
              }}
              title="Open Data Usage & Live Speed Meter"
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-full border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#161922] text-[11px] font-mono tabular-nums font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors whitespace-nowrap"
            >
              <span className="text-emerald-600 dark:text-emerald-400">
                ↓ {formatSpeedRate(liveTraffic.rxBytesPerSec)}
              </span>
              <span className="hidden sm:inline text-slate-300 dark:text-slate-700">|</span>
              <span className="hidden sm:inline text-blue-600 dark:text-blue-400">
                ↑ {formatSpeedRate(liveTraffic.txBytesPerSec)}
              </span>
            </button>
          )}
          <button
            type="button"
            onClick={handleScrollToWidget}
            title="Jump to Home Screen Widget Preview"
            className="hidden sm:inline-flex items-center gap-1.5 px-3.5 py-2 rounded-full border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#161922] text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
          >
            <span>Widget Preview</span>
          </button>
          <button
            type="button"
            onClick={handleSaveCurrentSnapshot}
            title="Save current IP snapshot to history"
            aria-label="Save current IP snapshot to history"
            className="min-h-[40px] min-w-[40px] rounded-full flex items-center justify-center text-slate-700 dark:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800 transition-colors"
          >
            <Bookmark className="w-5 h-5" />
          </button>
        </div>
      </header>

      {/* Main Content Container */}
      <main className="max-w-6xl mx-auto px-4 sm:px-6 pt-2">
        {!isOnline && offlineToolsBypass && !previewOffline && (
          <div className="mb-3 rounded-2xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 px-4 py-2.5 flex items-center justify-between gap-3 text-xs text-rose-700 dark:text-rose-300">
            <span>You&apos;re offline — showing local tools &amp; saved history</span>
            <button
              type="button"
              onClick={() => {
                setOfflineToolsBypass(false);
                void refreshNetworkState();
              }}
              className="font-semibold underline shrink-0"
            >
              Retry connection
            </button>
          </div>
        )}
        {showOfflinePage ? (
          <OfflinePage
            isChecking={isRefreshing}
            lastKnownIp={!ipv4.isFallback ? ipv4.ip : ipLog[0]?.ip}
            isPreview={previewOffline}
            onRetry={() => {
              setIsOnline(typeof navigator !== 'undefined' ? navigator.onLine : true);
              void refreshNetworkState();
            }}
            onExitPreview={() => setPreviewOffline(false)}
            onUseOfflineTools={() => {
              setPreviewOffline(false);
              setOfflineToolsBypass(true);
              setToolsSubView('subnet');
              setActiveTab('tools');
            }}
          />
        ) : null}
        {!showOfflinePage && isInitialLoading && (
          <div className="min-h-[60vh] flex flex-col items-center justify-center text-center gap-3">
            <span className="w-14 h-14 rounded-2xl bg-[#111318] dark:bg-white flex items-center justify-center shadow-sm">
              <svg width="32" height="32" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <circle cx="12" cy="12" r="8" className="stroke-white dark:stroke-[#111318]" strokeWidth="2" />
                <line x1="4" y1="12" x2="20" y2="12" className="stroke-white/60 dark:stroke-[#111318]/50" strokeWidth="1.5" />
                <circle cx="12" cy="12" r="2" className="fill-white dark:fill-[#111318]" />
                <circle cx="17.5" cy="6.5" r="2" fill="#10B981" />
              </svg>
            </span>
            <Loader2 className="w-5 h-5 animate-spin text-slate-600 dark:text-slate-300 mt-1" />
            <p className="text-sm font-medium text-slate-700 dark:text-slate-200">
              Resolving public IPv4 &amp; network route...
            </p>
          </div>
        )}
        {!showOfflinePage && !isInitialLoading && activeTab === 'home' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            {/* Primary IP Dashboard */}
            <div className="lg:col-span-7">
              <HomeDashboard
                ipv4={ipv4}
                ipv6={ipv6}
                pingTargets={pingTargets}
                globalRegions={globalRegions}
                localNet={localNet}
                connectionDetails={connectionDetails}
                cards={settings.cards}
                isRefreshing = {isRefreshing}
                refreshIntervalSec={settings.refreshIntervalSec}
                countdownSec={countdownSec}
                isPingPaused={isPingPaused}
                onRefresh={() => void refreshNetworkState()}
                onUpdateRefreshInterval={(sec) =>
                  setSettings((s) => ({ ...s, refreshIntervalSec: sec }))
                }
                onCopy={(txt, lbl) => void handleCopy(txt, lbl)}
                onShareSummary={() => void handleShareSummary()}
                onInspectInLookup={handleInspectInLookup}
                onTogglePingPause={() => setIsPingPaused((p) => !p)}
                onPingNow={() => void runPingCycle()}
                onRetestRegions={() => void handleRetestRegions()}
                onUpdateCards={(cards) => setSettings((s) => ({ ...s, cards }))}
                onOpenPingTab={() => setActiveTab('ping')}
                onOpenSignalTool={() => {
                  setToolsSubView('signal_strength');
                  setActiveTab('tools');
                }}
                onOpenSpeedTool={() => {
                  setToolsSubView('speed_test');
                  setActiveTab('tools');
                }}
              />
            </div>

            {/* Companion Home Screen Widget Live Preview */}
            <aside ref={widgetRef} className="lg:col-span-5 lg:sticky lg:top-6">
              <WidgetPreview
                ipv4={ipv4}
                localNet={localNet}
                connectionDetails={connectionDetails}
                livePingMs={primaryPingMs}
                isRefreshing={isRefreshing}
                widgetTheme={settings.widgetTheme}
                showLatency={settings.widgetShowLatency}
                onCopyIp={(ip, lbl) => void handleCopy(ip, lbl)}
                onRefresh={() => void refreshNetworkState()}
                onOpenAppHome={() => {
                  setActiveTab('home');
                  window.scrollTo({ top: 0, behavior: 'smooth' });
                }}
                onToggleWidgetTheme={() =>
                  setSettings((s) => ({
                    ...s,
                    widgetTheme:
                      s.widgetTheme === 'dark-glass' ? 'light-frosted' : 'dark-glass',
                  }))
                }
              />
            </aside>
          </div>
        )}

        {!showOfflinePage && activeTab === 'lookup' && (
          <div className="max-w-3xl mx-auto">
            <LookupTab
              initialQuery={lookupSeed}
              history={history}
              onAddHistory={handleAddHistory}
              onDeleteHistoryItem={(id) =>
                setHistory((prev) => prev.filter((item) => item.id !== id))
              }
              onClearHistory={() => setHistory([])}
              onCopy={(txt, lbl) => void handleCopy(txt, lbl)}
            />
          </div>
        )}

        {!showOfflinePage && activeTab === 'ping' && (
          <div className="max-w-3xl mx-auto">
            <PingTab
              targets={pingTargets}
              globalRegions={globalRegions}
              isPaused={isPingPaused}
              onTogglePause={() => setIsPingPaused((p) => !p)}
              onPingNow={() => void runPingCycle()}
              onAddTarget={handleAddPingTarget}
              onRemoveTarget={handleRemovePingTarget}
              onRetestRegions={() => void handleRetestRegions()}
              onOpenGlobalAnalysis={() => {
                setToolsSubView('global_ping');
                setActiveTab('tools');
              }}
              onShareStats={(txt) => void handleCopy(txt, 'Ping statistics')}
            />
          </div>
        )}

        {!showOfflinePage && activeTab === 'tools' && (
          <div className="max-w-3xl mx-auto">
            <ToolsTab
              ipv4={ipv4}
              localNet={localNet}
              connectionDetails={connectionDetails}
              globalRegions={globalRegions}
              ipLog={ipLog}
              speedHistory={speedHistory}
              pingTargets={pingTargets}
              isPingPaused={isPingPaused}
              showStatusBarMeter={settings.showStatusBarMeter !== false}
              dailyDataLimitMb={settings.dailyDataLimitMb ?? 500}
              initialSubTool={toolsSubView}
              onSubToolHandled={() => setToolsSubView('hub')}
              onToggleStatusBarMeter={(enabled) =>
                setSettings((s) => ({ ...s, showStatusBarMeter: enabled }))
              }
              onChangeDailyLimitMb={(mb) =>
                setSettings((s) => ({ ...s, dailyDataLimitMb: mb }))
              }
              onTogglePingPause={() => setIsPingPaused((p) => !p)}
              onPingNow={() => void runPingCycle()}
              onAddPingTarget={handleAddPingTarget}
              onRemovePingTarget={handleRemovePingTarget}
              onRetestRegions={() => void handleRetestRegions()}
              onClearIpLog={() => setIpLog([])}
              onSaveSpeedResult={(res) =>
                setSpeedHistory((prev) => [res, ...prev].slice(0, 25))
              }
              onClearSpeedHistory={() => setSpeedHistory([])}
              onCopy={(txt, lbl) => void handleCopy(txt, lbl)}
              onShareText={(txt) => void handleCopy(txt, 'Speed / Ping report')}
            />
          </div>
        )}

        {!showOfflinePage && activeTab === 'settings' && (
          <div className="max-w-2xl mx-auto">
            <SettingsTab
              settings={settings}
              onUpdateSettings={setSettings}
              onResetDefaults={handleResetDefaults}
              onPreviewOffline={() => setPreviewOffline(true)}
            />
          </div>
        )}
      </main>

      {/* Clipboard / Action Toast */}
      {toastMessage && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-20 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-xs font-medium shadow-lg inline-flex items-center gap-2 whitespace-nowrap"
        >
          <Check className="w-3.5 h-3.5 text-emerald-400 dark:text-emerald-600" />
          <span>{toastMessage}</span>
        </div>
      )}

      {/* 5-Tab Bottom Navigation Bar */}
      <nav
        aria-label="Primary navigation"
        className="fixed bottom-0 left-0 right-0 z-40 bg-white/95 dark:bg-[#141720]/95 backdrop-blur-md border-t border-slate-200/80 dark:border-slate-800"
      >
        <div className="max-w-2xl mx-auto grid grid-cols-5 h-16 px-2 items-center">
          {navItems.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                aria-current={active ? 'page' : undefined}
                className="flex flex-col items-center justify-center min-h-[44px] gap-0.5 group focus:outline-none"
              >
                <span
                  className={`px-4 py-1 rounded-full transition-colors ${
                    active
                      ? 'bg-[#E6E9EF] dark:bg-[#242938] text-[#111318] dark:text-white'
                      : 'text-slate-500 dark:text-slate-400 group-hover:text-slate-800 dark:group-hover:text-slate-200'
                  }`}
                >
                  <Icon className="w-[19px] h-[19px]" strokeWidth={active ? 2.25 : 1.75} />
                </span>
                <span
                  className={`text-[10px] tracking-tight ${
                    active
                      ? 'font-semibold text-[#111318] dark:text-white'
                      : 'font-medium text-slate-500 dark:text-slate-400'
                  }`}
                >
                  {item.label}
                </span>
              </button>
            );
          })}
        </div>
      </nav>
    </div>
  );
}

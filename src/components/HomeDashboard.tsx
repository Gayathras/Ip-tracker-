import React, { useEffect, useRef, useState } from 'react';
import {
  Activity,
  ArrowDown,
  ArrowLeftRight,
  ArrowUp,
  Check,
  Copy,
  Eye,
  EyeOff,
  Globe,
  Info,
  LayoutGrid,
  MoreHorizontal,
  RefreshCw,
  Router,
  Share2,
  Signal,
  Timer,
  X,
} from 'lucide-react';
import {
  CardId,
  ConnectionDetails,
  DashboardCardConfig,
  GlobalRegionNode,
  IpMetadata,
  Ipv6Metadata,
  LocalNetworkInfo,
  PingTarget,
} from '../types/network';
import { countryCodeToFlag, formatRelativeTime, getLatencyTone } from '../utils/subnet';
import { SparklineBars } from './SparklineBars';

interface HomeDashboardProps {
  ipv4: IpMetadata;
  ipv6: Ipv6Metadata;
  pingTargets: PingTarget[];
  globalRegions: GlobalRegionNode[];
  localNet: LocalNetworkInfo;
  connectionDetails: ConnectionDetails;
  cards: DashboardCardConfig[];
  isRefreshing: boolean;
  refreshIntervalSec: number;
  countdownSec: number;
  isPingPaused: boolean;
  onRefresh: () => void;
  onUpdateRefreshInterval: (sec: number) => void;
  onCopy: (text: string, label?: string) => void;
  onShareSummary: () => void;
  onInspectInLookup: (ip: string) => void;
  onTogglePingPause: () => void;
  onPingNow: () => void;
  onRetestRegions: () => void;
  onUpdateCards: (cards: DashboardCardConfig[]) => void;
  onOpenPingTab: () => void;
  onOpenSignalTool?: () => void;
  onOpenSpeedTool?: () => void;
}

interface SpinningOctetProps {
  target: string;
  index: number;
  isRefreshing: boolean;
  refreshCycle: number;
}

function randomDigitsFor(target: string): string {
  if (target.length <= 1) return String(Math.floor(1 + Math.random() * 8));
  if (target.length === 2) return String(Math.floor(10 + Math.random() * 89));
  return String(Math.floor(100 + Math.random() * 155));
}

const SpinningOctet: React.FC<SpinningOctetProps> = ({
  target,
  index,
  isRefreshing,
  refreshCycle,
}) => {
  const [displayed, setDisplayed] = useState<string>(target);
  const [locked, setLocked] = useState<boolean>(true);
  const [flash, setFlash] = useState<boolean>(false);

  useEffect(() => {
    let cancelled = false;
    let timerId: number | null = null;
    let flashId: number | null = null;

    if (isRefreshing) {
      setLocked(false);
      setFlash(false);
      timerId = window.setInterval(() => {
        if (!cancelled) {
          setDisplayed(randomDigitsFor(target));
        }
      }, 48);
      return () => {
        cancelled = true;
        if (timerId !== null) window.clearInterval(timerId);
      };
    }

    setLocked(false);
    setFlash(false);
    const totalSteps = 4 + index * 3;
    let step = 0;

    timerId = window.setInterval(() => {
      if (cancelled) return;
      step += 1;
      if (step < totalSteps) {
        setDisplayed(randomDigitsFor(target));
      } else {
        if (timerId !== null) window.clearInterval(timerId);
        setDisplayed(target);
        setLocked(true);
        setFlash(true);
        flashId = window.setTimeout(() => {
          if (!cancelled) setFlash(false);
        }, 300);
      }
    }, 45);

    return () => {
      cancelled = true;
      if (timerId !== null) window.clearInterval(timerId);
      if (flashId !== null) window.clearTimeout(flashId);
    };
  }, [target, index, isRefreshing, refreshCycle]);

  return (
    <span
      key={locked ? `locked-${refreshCycle}-${index}-${target}` : `spin-${index}`}
      className={`inline-block font-mono tabular-nums transition-colors duration-200 ${
        locked ? 'animate-octet-settle' : 'opacity-65'
      } ${
        flash
          ? 'text-emerald-500 dark:text-emerald-400'
          : 'text-[#111318] dark:text-white'
      }`}
    >
      {displayed}
    </span>
  );
};

interface AnimatedIpv4DisplayProps {
  ip: string;
  isRefreshing: boolean;
  refreshCycle: number;
  onCopy: () => void;
}

const AnimatedIpv4Display: React.FC<AnimatedIpv4DisplayProps> = ({
  ip,
  isRefreshing,
  refreshCycle,
  onCopy,
}) => {
  const octets = ip.split('.');
  if (octets.length !== 4) {
    return (
      <h1
        onClick={onCopy}
        className="font-mono tabular-nums text-[30px] sm:text-[36px] font-bold tracking-tight text-[#111318] dark:text-white leading-tight break-all cursor-pointer"
      >
        {ip}
      </h1>
    );
  }

  return (
    <h1
      onClick={onCopy}
      title="Tap to copy IPv4 address"
      className="font-mono tabular-nums text-[28px] sm:text-[36px] font-bold tracking-tight leading-tight flex items-center flex-wrap cursor-pointer select-all"
    >
      {octets.map((octet, idx) => (
        <React.Fragment key={idx}>
          <SpinningOctet
            target={octet}
            index={idx}
            isRefreshing={isRefreshing}
            refreshCycle={refreshCycle}
          />
          {idx < 3 && (
            <span className="text-slate-400 dark:text-slate-500 mx-[1px]">.</span>
          )}
        </React.Fragment>
      ))}
    </h1>
  );
};

export const HomeDashboard: React.FC<HomeDashboardProps> = ({
  ipv4,
  ipv6,
  pingTargets,
  globalRegions,
  localNet,
  connectionDetails,
  cards,
  isRefreshing,
  refreshIntervalSec,
  countdownSec,
  isPingPaused,
  onRefresh,
  onUpdateRefreshInterval,
  onCopy,
  onShareSummary,
  onInspectInLookup,
  onTogglePingPause,
  onPingNow,
  onRetestRegions,
  onUpdateCards,
  onOpenPingTab,
  onOpenSignalTool,
  onOpenSpeedTool,
}) => {
  const [openMenu, setOpenMenu] = useState<CardId | null>(null);
  const [showCustomizeModal, setShowCustomizeModal] = useState(false);
  const [showTimerModal, setShowTimerModal] = useState(false);
  const [draftTimerSec, setDraftTimerSec] = useState<number>(refreshIntervalSec);

  const [refreshCycle, setRefreshCycle] = useState<number>(1);
  const wasRefreshingRef = useRef<boolean>(false);

  // Pull-to-refresh touch state
  const touchStartYRef = useRef<number | null>(null);
  const [pullDistance, setPullDistance] = useState<number>(0);
  const PULL_THRESHOLD = 64;

  useEffect(() => {
    if (isRefreshing) {
      wasRefreshingRef.current = true;
    } else if (wasRefreshingRef.current) {
      wasRefreshingRef.current = false;
      setRefreshCycle((c) => c + 1);
    }
  }, [isRefreshing]);

  const handleTouchStart = (e: React.TouchEvent) => {
    if (window.scrollY <= 2 && !isRefreshing) {
      touchStartYRef.current = e.touches[0].clientY;
    } else {
      touchStartYRef.current = null;
    }
  };

  const handleTouchMove = (e: React.TouchEvent) => {
    if (touchStartYRef.current === null || isRefreshing) return;
    if (window.scrollY > 2) {
      touchStartYRef.current = null;
      setPullDistance(0);
      return;
    }
    const delta = e.touches[0].clientY - touchStartYRef.current;
    if (delta > 0) {
      // Elastic resistance curve
      const damped = Math.min(96, delta * 0.52);
      setPullDistance(damped);
    } else {
      setPullDistance(0);
    }
  };

  const handleTouchEnd = () => {
    if (pullDistance >= PULL_THRESHOLD && !isRefreshing) {
      onRefresh();
    }
    touchStartYRef.current = null;
    setPullDistance(0);
  };

  const toggleMenu = (id: CardId) => {
    setOpenMenu((prev) => (prev === id ? null : id));
  };

  const handleToggleCardVisibility = (id: CardId) => {
    const updated = cards.map((c) => (c.id === id ? { ...c, visible: !c.visible } : c));
    onUpdateCards(updated);
  };

  const handleMoveCard = (index: number, direction: -1 | 1) => {
    const targetIdx = index + direction;
    if (targetIdx < 0 || targetIdx >= cards.length) return;
    const next = [...cards];
    const [item] = next.splice(index, 1);
    next.splice(targetIdx, 0, item);
    onUpdateCards(next);
  };

  const renderMenu = (id: CardId, items: Array<{ label: string; onClick: () => void }>) => {
    if (openMenu !== id) return null;
    return (
      <>
        <div
          className="fixed inset-0 z-20"
          onClick={() => setOpenMenu(null)}
        />
        <div className="absolute right-0 top-10 z-30 w-48 rounded-2xl bg-white dark:bg-[#1E222E] border border-slate-200 dark:border-slate-700 shadow-lg py-1.5">
          {items.map((item) => (
            <button
              key={item.label}
              type="button"
              onClick={() => {
                setOpenMenu(null);
                item.onClick();
              }}
              className="w-full text-left px-3.5 py-2 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
            >
              {item.label}
            </button>
          ))}
        </div>
      </>
    );
  };

  const renderCard = (card: DashboardCardConfig) => {
    if (!card.visible) return null;

    switch (card.id) {
      case 'hero_ipv4':
        return (
          <section
            key="hero_ipv4"
            className="pb-6 border-b border-slate-200/80 dark:border-slate-800"
          >
            {/* Top indicator pills matching user spec & Pixel reference */}
            <div className="flex items-center justify-between gap-2 mb-3">
              <div className="flex items-center gap-2 flex-wrap">
                <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-white dark:bg-[#181C26] border border-slate-200/90 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200">
                  <span className="w-1.5 h-1.5 rounded-full bg-emerald-500" />
                  <span>IPv4</span>
                </span>
                <button
                  type="button"
                  onClick={() => onOpenSignalTool?.()}
                  title="Open Signal strength monitor"
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-white dark:bg-[#181C26] border border-slate-200/90 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
                >
                  <Signal className="w-3.5 h-3.5 text-slate-500 dark:text-slate-400" />
                  <span>{localNet.connectionType}</span>
                </button>
                {ipv4.isFallback && (
                  <span className="text-xs text-amber-700 dark:text-amber-400 font-medium">
                    · Offline snapshot
                  </span>
                )}
              </div>

              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => {
                    setDraftTimerSec(refreshIntervalSec);
                    setShowTimerModal(true);
                  }}
                  title="Adjust auto-refresh timer"
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-white dark:bg-[#181C26] border border-slate-200/90 dark:border-slate-700 text-xs font-mono tabular-nums font-semibold text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
                >
                  <Timer
                    className={`w-3.5 h-3.5 ${
                      refreshIntervalSec > 0
                        ? 'text-emerald-500'
                        : 'text-slate-400 dark:text-slate-500'
                    }`}
                  />
                  <span>{refreshIntervalSec > 0 ? `${countdownSec}s` : 'Manual'}</span>
                </button>

                <button
                  type="button"
                  onClick={onRefresh}
                  disabled={isRefreshing}
                  aria-label="Refresh public IP"
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
                >
                  <RefreshCw className={`w-4 h-4 ${isRefreshing ? 'animate-spin' : ''}`} />
                </button>
              </div>
            </div>

            {/* Hero IPv4 Monospace Address with Octet Spin & Set */}
            <AnimatedIpv4Display
              ip={ipv4.ip}
              isRefreshing={isRefreshing}
              refreshCycle={refreshCycle}
              onCopy={() => onCopy(ipv4.ip, 'IPv4 address')}
            />

            {/* Country + ISP */}
            <div className="mt-2 space-y-0.5">
              <div className="flex items-center gap-2 text-[15px] font-medium text-slate-800 dark:text-slate-200">
                <span className="text-base leading-none">{countryCodeToFlag(ipv4.countryCode)}</span>
                <span>{ipv4.country}</span>
              </div>
              <p className="text-sm text-slate-500 dark:text-slate-400">
                {ipv4.isp}
              </p>
            </div>

            {/* Action Row */}
            <div className="mt-5 flex items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <button
                  type="button"
                  onClick={() => onCopy(ipv4.ip, 'IPv4 address')}
                  className="min-h-[44px] px-5 py-2.5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center gap-2 hover:opacity-90 active:scale-[0.98] transition-all whitespace-nowrap shrink-0"
                >
                  <Copy className="w-4 h-4" />
                  <span>Copy IP</span>
                </button>

                <button
                  type="button"
                  onClick={onShareSummary}
                  className="min-h-[44px] px-5 py-2.5 rounded-full bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-700 text-slate-800 dark:text-slate-100 text-sm font-medium inline-flex items-center gap-2 hover:bg-slate-50 dark:hover:bg-slate-800 active:scale-[0.98] transition-all whitespace-nowrap shrink-0"
                >
                  <Share2 className="w-4 h-4" />
                  <span>Share</span>
                </button>
              </div>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => toggleMenu('hero_ipv4')}
                  aria-label="IPv4 options"
                  className="min-h-[44px] min-w-[44px] rounded-full border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#161922] flex items-center justify-center text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {renderMenu('hero_ipv4', [
                  { label: 'Refresh public IP', onClick: onRefresh },
                  { label: 'Inspect in Lookup', onClick: () => onInspectInLookup(ipv4.ip) },
                  { label: 'Copy full summary', onClick: onShareSummary },
                ])}
              </div>
            </div>

            {/* Two-column Metadata */}
            <div className="mt-5 grid grid-cols-2 gap-4">
              <div>
                <div className="text-xs text-slate-500 dark:text-slate-400">Time zone</div>
                <div className="mt-0.5 text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {ipv4.timezone}
                </div>
              </div>
              <div>
                <div className="text-xs text-slate-500 dark:text-slate-400">Updated</div>
                <div className="mt-0.5 text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {formatRelativeTime(ipv4.updatedAt)}
                </div>
              </div>
            </div>

            <div className="mt-3 flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
              <Info className="w-3.5 h-3.5 shrink-0" />
              <span>Location is approximate and based on the IP address.</span>
            </div>
          </section>
        );

      case 'ipv6':
        return (
          <section
            key="ipv6"
            className="py-5 border-b border-slate-200/80 dark:border-slate-800"
          >
            <div className="flex items-center justify-between gap-2 mb-3">
              <div className="flex items-center gap-2 text-sm text-slate-600 dark:text-slate-300">
                <Globe className="w-4 h-4 text-slate-500 dark:text-slate-400" />
                <span className="font-medium text-slate-800 dark:text-slate-200">IPv6</span>
                <span aria-hidden="true">·</span>
                <span className="text-xs text-slate-500 dark:text-slate-400">
                  Updated {formatRelativeTime(ipv6.updatedAt).toLowerCase()}
                </span>
                {ipv6.isEstimated && (
                  <span className="text-xs text-slate-400 dark:text-slate-500">
                    (Simulated dual-stack)
                  </span>
                )}
              </div>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => toggleMenu('ipv6')}
                  aria-label="IPv6 options"
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {renderMenu('ipv6', [
                  {
                    label: 'Copy IPv6 address',
                    onClick: () => ipv6.ip && onCopy(ipv6.ip, 'IPv6 address'),
                  },
                  {
                    label: 'Inspect in Lookup',
                    onClick: () => ipv6.ip && onInspectInLookup(ipv6.ip),
                  },
                ])}
              </div>
            </div>

            <button
              type="button"
              onClick={() => ipv6.ip && onCopy(ipv6.ip, 'IPv6 address')}
              className="text-left font-mono tabular-nums text-[17px] sm:text-lg font-bold text-slate-900 dark:text-slate-100 break-all hover:opacity-80 transition-opacity"
              title="Tap to copy IPv6 address"
            >
              {ipv6.ip || 'Unavailable on current route'}
            </button>

            <div className="mt-4 grid grid-cols-2 gap-x-6 gap-y-3">
              <div>
                <div className="text-xs text-slate-500 dark:text-slate-400">Country</div>
                <div className="mt-0.5 flex items-center gap-1.5 text-sm font-medium text-slate-900 dark:text-slate-100">
                  <span>{countryCodeToFlag(ipv6.countryCode)}</span>
                  <span>{ipv6.country}</span>
                </div>
              </div>
              <div>
                <div className="text-xs text-slate-500 dark:text-slate-400">ISP</div>
                <div className="mt-0.5 text-sm font-medium text-slate-900 dark:text-slate-100 truncate">
                  {ipv6.isp}
                </div>
              </div>
              <div>
                <div className="text-xs text-slate-500 dark:text-slate-400">Area</div>
                <div className="mt-0.5 text-sm font-medium text-slate-900 dark:text-slate-100">
                  {ipv6.area}
                </div>
              </div>
              <div>
                <div className="text-xs text-slate-500 dark:text-slate-400">Time zone</div>
                <div className="mt-0.5 text-sm font-medium text-slate-900 dark:text-slate-100">
                  {ipv6.timezone}
                </div>
              </div>
            </div>
          </section>
        );

      case 'live_ping':
        return (
          <section
            key="live_ping"
            className="py-5 border-b border-slate-200/80 dark:border-slate-800"
          >
            <div className="flex items-center justify-between gap-2 mb-3">
              <div className="flex items-center gap-2">
                <Activity className="w-4 h-4 text-slate-500 dark:text-slate-400" />
                <h2 className="text-xs font-semibold tracking-wider text-slate-600 dark:text-slate-300 uppercase">
                  Live Ping
                </h2>
                {isPingPaused && (
                  <span className="text-xs text-amber-600 dark:text-amber-400 font-medium">
                    · Paused
                  </span>
                )}
              </div>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => toggleMenu('live_ping')}
                  aria-label="Live ping options"
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {renderMenu('live_ping', [
                  { label: 'Ping now', onClick: onPingNow },
                  {
                    label: isPingPaused ? 'Resume live ping' : 'Pause live ping',
                    onClick: onTogglePingPause,
                  },
                  { label: 'Open expanded Ping view', onClick: onOpenPingTab },
                ])}
              </div>
            </div>

            <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {pingTargets.slice(0, 2).map((target) => (
                <div
                  key={target.id}
                  onClick={onOpenPingTab}
                  role="button"
                  tabIndex={0}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') onOpenPingTab();
                  }}
                  className="py-3 flex items-center justify-between gap-4 cursor-pointer hover:bg-slate-50/70 dark:hover:bg-slate-800/40 -mx-2 px-2 rounded-xl transition-colors"
                >
                  <div className="min-w-0">
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {target.name}
                    </div>
                    <div className="font-mono text-xs text-slate-500 dark:text-slate-400 truncate">
                      {target.host}
                    </div>
                  </div>
                  <SparklineBars samples={target.samples} currentMs={target.currentMs} />
                </div>
              ))}
            </div>

            <p className="mt-2 text-[11px] text-slate-400 dark:text-slate-500">
              Measured via browser HTTPS/DoH round-trip requests (browsers cannot emit raw ICMP echo packets).
            </p>
          </section>
        );

      case 'global_latency':
        return (
          <section
            key="global_latency"
            className="py-5 border-b border-slate-200/80 dark:border-slate-800"
          >
            <div className="flex items-center justify-between gap-2 mb-3">
              <div className="flex items-center gap-2">
                <Globe className="w-4 h-4 text-slate-500 dark:text-slate-400" />
                <h2 className="text-xs font-semibold tracking-wider text-slate-600 dark:text-slate-300 uppercase">
                  Global Latency
                </h2>
              </div>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => toggleMenu('global_latency')}
                  aria-label="Global latency options"
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {renderMenu('global_latency', [
                  { label: 'Re-test edge regions', onClick: onRetestRegions },
                  { label: 'View all global nodes', onClick: onOpenPingTab },
                ])}
              </div>
            </div>

            <div className="grid grid-cols-5 gap-2">
              {globalRegions.slice(0, 5).map((region) => {
                const tone = getLatencyTone(region.latencyMs);
                return (
                  <div key={region.code} className="min-w-0">
                    <div className="flex items-center gap-1 text-xs font-medium text-slate-600 dark:text-slate-300">
                      <span>{countryCodeToFlag(region.countryCode)}</span>
                      <span className="truncate">{region.code}</span>
                    </div>
                    <div className={`mt-1 font-mono tabular-nums text-sm font-semibold ${tone.textClass}`}>
                      {region.latencyMs !== null ? `${region.latencyMs}` : '—'}{' '}
                      <span className="text-xs font-normal text-slate-400 dark:text-slate-500">ms</span>
                    </div>
                  </div>
                );
              })}
            </div>

            <div className="mt-3 flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
              <Info className="w-3.5 h-3.5 shrink-0" />
              <span>Latency from your device to the lookup servers (propagation-adjusted RTT).</span>
            </div>
          </section>
        );

      case 'local_network':
        return (
          <section
            key="local_network"
            className="py-5 border-b border-slate-200/80 dark:border-slate-800"
          >
            <div className="flex items-center justify-between gap-2 mb-3">
              <div className="flex items-center gap-2">
                <Router className="w-4 h-4 text-slate-500 dark:text-slate-400" />
                <h2 className="text-xs font-semibold tracking-wider text-slate-600 dark:text-slate-300 uppercase">
                  Local Network
                </h2>
                <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-slate-100 dark:bg-slate-800 text-xs font-medium text-slate-700 dark:text-slate-200">
                  <Signal className="w-3 h-3" />
                  <span>{localNet.connectionType}</span>
                </span>
              </div>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => toggleMenu('local_network')}
                  aria-label="Local network options"
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {renderMenu('local_network', [
                  ...(onOpenSignalTool ? [{ label: 'Check signal strength', onClick: onOpenSignalTool }] : []),
                  ...(onOpenSpeedTool ? [{ label: 'Run speed test', onClick: onOpenSpeedTool }] : []),
                  { label: 'Copy Local IPv4', onClick: () => onCopy(localNet.localIpv4, 'Local IPv4') },
                  { label: 'Copy DNS servers', onClick: () => onCopy(localNet.dnsServers.join(', '), 'DNS servers') },
                ])}
              </div>
            </div>

            <div className="space-y-3 text-sm">
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400 shrink-0">Local IPv4</span>
                <span className="font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100 text-right break-all">
                  {localNet.localIpv4}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400 shrink-0">Subnet mask</span>
                <span className="font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100 text-right">
                  {localNet.subnetMask}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400 shrink-0">Local IPv6</span>
                <span className="font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100 text-right break-all">
                  {localNet.localIpv6}
                </span>
              </div>
              <div className="flex items-start justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400 shrink-0">DNS servers</span>
                <div className="font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100 text-right leading-relaxed">
                  {localNet.dnsServers.map((dns) => (
                    <div key={dns}>{dns}</div>
                  ))}
                </div>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400 shrink-0">Private DNS</span>
                <span className="font-medium text-slate-900 dark:text-slate-100">
                  {localNet.privateDns}
                </span>
              </div>
            </div>

            <div className="mt-3 flex items-start gap-1.5 text-[11px] text-slate-400 dark:text-slate-500">
              <Info className="w-3.5 h-3.5 shrink-0 mt-0.5" />
              <span>
                Browser sandboxes cannot read native OS cellular subnet masks, DNS resolver lists, or Private DNS flags;{' '}
                {localNet.localIpv4Source === 'webrtc'
                  ? 'Local IPv4 discovered via WebRTC ICE; remaining interface fields are estimated.'
                  : 'simulated interface estimates are shown.'}
              </span>
            </div>
          </section>
        );

      case 'connection_details':
        return (
          <section
            key="connection_details"
            className="py-5 border-b border-slate-200/80 dark:border-slate-800"
          >
            <div className="flex items-center justify-between gap-2 mb-3">
              <div className="flex items-center gap-2">
                <ArrowLeftRight className="w-4 h-4 text-slate-500 dark:text-slate-400" />
                <h2 className="text-xs font-semibold tracking-wider text-slate-600 dark:text-slate-300 uppercase">
                  Connection to IP Finder
                </h2>
              </div>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => toggleMenu('connection_details')}
                  aria-label="Connection details options"
                  className="min-h-[36px] min-w-[36px] rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {renderMenu('connection_details', [
                  { label: 'Refresh connection trace', onClick: onRefresh },
                  {
                    label: 'Copy TLS & protocol info',
                    onClick: () =>
                      onCopy(
                        `${connectionDetails.protocol} · ${connectionDetails.encryption} · ${connectionDetails.cipher}`,
                        'Connection details',
                      ),
                  },
                ])}
              </div>
            </div>

            <div className="space-y-3 text-sm">
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400">Data center</span>
                <span className="font-medium text-slate-900 dark:text-slate-100 inline-flex items-center gap-1.5">
                  <span>{countryCodeToFlag(connectionDetails.dataCenterCountryCode)}</span>
                  <span>
                    {connectionDetails.dataCenterCountry} ({connectionDetails.dataCenterCode})
                  </span>
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400">Latency</span>
                <span className="font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100">
                  {connectionDetails.latencyMs !== null ? `${Math.round(connectionDetails.latencyMs)} ms` : '— ms'}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400">Connected over</span>
                <span className="font-medium text-slate-900 dark:text-slate-100">
                  {connectionDetails.connectedOver}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400">Protocol</span>
                <span className="font-medium text-slate-900 dark:text-slate-100">
                  {connectionDetails.protocol}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400">Encryption</span>
                <span className="font-medium text-slate-900 dark:text-slate-100">
                  {connectionDetails.encryption}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-4">
                <span className="text-slate-500 dark:text-slate-400">Cipher</span>
                <span className="font-mono text-xs sm:text-sm font-medium text-slate-900 dark:text-slate-100 text-right">
                  {connectionDetails.cipher}
                </span>
              </div>
            </div>
          </section>
        );
    }
  };

  const visibleCards = cards.filter((c) => c.visible);

  return (
    <div
      onTouchStart={handleTouchStart}
      onTouchMove={handleTouchMove}
      onTouchEnd={handleTouchEnd}
      onTouchCancel={handleTouchEnd}
    >
      {/* Pull-to-refresh spring indicator */}
      {(pullDistance > 4 || isRefreshing) && (
        <div
          className="overflow-hidden transition-all duration-200 flex items-center justify-center"
          style={{
            height: isRefreshing ? 44 : Math.round(pullDistance),
            opacity: isRefreshing ? 1 : Math.min(1, pullDistance / 48),
          }}
        >
          <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-white dark:bg-[#181C26] border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 shadow-sm">
            <RefreshCw
              className={`w-3.5 h-3.5 text-emerald-500 ${
                isRefreshing ? 'animate-spin' : 'transition-transform duration-150'
              }`}
              style={
                !isRefreshing
                  ? { transform: `rotate(${Math.min(180, (pullDistance / PULL_THRESHOLD) * 180)}deg)` }
                  : undefined
              }
            />
            <span>
              {isRefreshing
                ? 'Refreshing network route...'
                : pullDistance >= PULL_THRESHOLD
                  ? 'Release to refresh'
                  : 'Pull down to refresh'}
            </span>
          </div>
        </div>
      )}

      <div>
        {visibleCards.map((card, layerIdx) => (
          <div
            key={`${card.id}-${refreshCycle}`}
            style={{ animationDelay: `${layerIdx * 55}ms` }}
            className={`relative animate-layer-reveal transition-opacity duration-200 ${
              isRefreshing ? 'opacity-75' : 'opacity-100'
            }`}
          >
            {isRefreshing && (
              <div className="h-[2px] w-full overflow-hidden rounded-full bg-slate-200/70 dark:bg-slate-800 mb-1">
                <div className="h-full w-1/3 rounded-full bg-emerald-500/80 animate-shimmer-bar" />
              </div>
            )}
            {renderCard(card)}
          </div>
        ))}
      </div>

      {/* Centered Customize Home Footer Button */}
      <div className="pt-6 pb-2 flex justify-center">
        <button
          type="button"
          onClick={() => setShowCustomizeModal(true)}
          className="min-h-[44px] px-5 py-2.5 rounded-full text-sm font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800 inline-flex items-center gap-2 transition-colors"
        >
          <LayoutGrid className="w-4 h-4" />
          <span>Customize Home</span>
        </button>
      </div>

      {/* Customize Home Modal / Bottom Sheet */}
      {showCustomizeModal && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/50 backdrop-blur-sm sm:p-4"
          onClick={() => setShowCustomizeModal(false)}
        >
          <div
            className="w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-800 p-5 shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="w-10 h-1 bg-slate-300 dark:bg-slate-700 rounded-full mx-auto mb-4 sm:hidden" />
            <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-100 dark:border-slate-800">
              <div>
                <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  Customize Home
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Show, hide, or reorder dashboard sections
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowCustomizeModal(false)}
                className="w-9 h-9 rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="mt-3 space-y-2 max-h-[60vh] overflow-y-auto">
              {cards.map((card, index) => (
                <div
                  key={card.id}
                  className="flex items-center justify-between gap-3 p-3 rounded-2xl bg-[#F7F8FA] dark:bg-[#1E222E]"
                >
                  <button
                    type="button"
                    onClick={() => handleToggleCardVisibility(card.id)}
                    className="flex items-center gap-3 text-left flex-1 min-w-0"
                  >
                    <span
                      className={`w-8 h-8 rounded-full flex items-center justify-center shrink-0 ${
                        card.visible
                          ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111]'
                          : 'bg-slate-200 dark:bg-slate-700 text-slate-500 dark:text-slate-400'
                      }`}
                    >
                      {card.visible ? <Eye className="w-4 h-4" /> : <EyeOff className="w-4 h-4" />}
                    </span>
                    <span className="text-sm font-medium text-slate-900 dark:text-slate-100 truncate">
                      {card.label}
                    </span>
                  </button>

                  <div className="flex items-center gap-1 shrink-0">
                    <button
                      type="button"
                      disabled={index === 0}
                      onClick={() => handleMoveCard(index, -1)}
                      aria-label={`Move ${card.label} up`}
                      className="w-8 h-8 rounded-full flex items-center justify-center text-slate-600 dark:text-slate-300 hover:bg-white dark:hover:bg-slate-700 disabled:opacity-30"
                    >
                      <ArrowUp className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      disabled={index === cards.length - 1}
                      onClick={() => handleMoveCard(index, 1)}
                      aria-label={`Move ${card.label} down`}
                      className="w-8 h-8 rounded-full flex items-center justify-center text-slate-600 dark:text-slate-300 hover:bg-white dark:hover:bg-slate-700 disabled:opacity-30"
                    >
                      <ArrowDown className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>

            <div className="mt-4 pt-3 border-t border-slate-100 dark:border-slate-800 flex justify-end">
              <button
                type="button"
                onClick={() => setShowCustomizeModal(false)}
                className="min-h-[44px] px-6 py-2 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center gap-1.5"
              >
                <Check className="w-4 h-4" />
                <span>Done</span>
              </button>
            </div>
          </div>
        </div>
      )}
      {/* Auto-Refresh Timer Modal */}
      {showTimerModal && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/50 backdrop-blur-sm sm:p-4"
          onClick={() => setShowTimerModal(false)}
        >
          <div
            className="w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-800 p-5 shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="w-10 h-1 bg-slate-300 dark:bg-slate-700 rounded-full mx-auto mb-4 sm:hidden" />
            <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-100 dark:border-slate-800">
              <div>
                <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  Auto-Refresh Timer
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  {draftTimerSec === 0
                    ? 'Manual refresh only'
                    : `Automatically refresh IP & widgets every ${draftTimerSec}s`}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowTimerModal(false)}
                className="w-9 h-9 rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="mt-4 space-y-4">
              <div className="grid grid-cols-5 gap-1.5">
                {[
                  { sec: 0, label: 'Off' },
                  { sec: 15, label: '15s' },
                  { sec: 30, label: '30s' },
                  { sec: 60, label: '60s' },
                  { sec: 180, label: '3m' },
                ].map((opt) => (
                  <button
                    key={opt.sec}
                    type="button"
                    onClick={() => setDraftTimerSec(opt.sec)}
                    className={`min-h-[38px] rounded-xl border text-xs font-semibold transition-colors ${
                      draftTimerSec === opt.sec
                        ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                        : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
                    }`}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>

              <div className="space-y-2">
                <div className="flex items-center justify-between text-xs font-medium text-slate-700 dark:text-slate-300">
                  <span>Custom interval</span>
                  <span className="font-mono tabular-nums font-semibold">
                    {draftTimerSec === 0 ? 'Off' : `${draftTimerSec}s`}
                  </span>
                </div>
                <input
                  type="range"
                  min={0}
                  max={300}
                  step={5}
                  value={draftTimerSec}
                  onChange={(e) => {
                    const val = Number(e.target.value);
                    setDraftTimerSec(val > 0 && val < 5 ? 5 : val);
                  }}
                  aria-label="Custom auto-refresh interval in seconds"
                  className="w-full accent-[#111111] dark:accent-white cursor-pointer"
                />
                <div className="flex justify-between text-[11px] text-slate-400 dark:text-slate-500 font-mono">
                  <span>Off</span>
                  <span>1m</span>
                  <span>2m</span>
                  <span>3m</span>
                  <span>5m</span>
                </div>
              </div>
            </div>

            <div className="mt-5 pt-3 border-t border-slate-100 dark:border-slate-800 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowTimerModal(false)}
                className="min-h-[42px] px-4 rounded-full text-sm font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onUpdateRefreshInterval(draftTimerSec);
                  setShowTimerModal(false);
                }}
                className="min-h-[42px] px-6 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-medium inline-flex items-center gap-1.5"
              >
                <Check className="w-4 h-4" />
                <span>Apply</span>
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

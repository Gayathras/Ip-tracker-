import React, { useState } from 'react';
import { Check, Code2, Copy, Globe, RefreshCw, Signal, Sparkles, X } from 'lucide-react';
import {
  ConnectionDetails,
  IpMetadata,
  LocalNetworkInfo,
  WidgetThemeMode,
} from '../types/network';
import { countryCodeToFlag, formatRelativeTime } from '../utils/subnet';

interface WidgetPreviewProps {
  ipv4: IpMetadata;
  localNet: LocalNetworkInfo;
  connectionDetails: ConnectionDetails;
  livePingMs: number | null;
  isRefreshing: boolean;
  widgetTheme: WidgetThemeMode;
  showLatency: boolean;
  onCopyIp: (ip: string, label?: string) => void;
  onRefresh: () => void;
  onOpenAppHome: () => void;
  onToggleWidgetTheme: () => void;
}

const GLANCE_WIDGET_SNIPPET = `// Android Jetpack Glance Widgets: 1. Dark Glassmorphism & 2. Material You Light (2x1)
@Composable
private fun Compact2x1ThemedWidget(snap: WidgetSnapshot, isDarkGlass: Boolean) {
    val bgColor = if (isDarkGlass) Color(0xD91A2230) else Color(0xFFF8FAFC)
    val primaryInk = if (isDarkGlass) Color.White else Color(0xFF0F172A)
    val mutedInk = if (isDarkGlass) Color(0xB8CBD5E1) else Color(0xFF475569)
    val pillBg = if (isDarkGlass) Color(0xFF173D36) else Color(0xFFE6F7EE)
    val pillInk = if (isDarkGlass) Color(0xFF34D399) else Color(0xFF15803D)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bgColor))
            .cornerRadius(22.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isDarkGlass) "IPv4 • \${snap.connectionType}" else "🌐 IPv4 • \${snap.connectionType}")
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    modifier = GlanceModifier
                        .size(34.dp)
                        .cornerRadius(17.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (snap.isRefreshing) "…" else "↻")
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = snap.ip,
                style = TextStyle(color = ColorProvider(primaryInk), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())
            )
            Spacer(GlanceModifier.defaultWeight())
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("\${snap.country} • \${snap.isp}", modifier = GlanceModifier.defaultWeight(), maxLines = 1)
                Box(modifier = GlanceModifier.background(ColorProvider(pillBg)).cornerRadius(99.dp)) {
                    Text("\${snap.latencyMs} ms", style = TextStyle(color = ColorProvider(pillInk)))
                }
            }
        }
    }
}`;

export const WidgetPreview: React.FC<WidgetPreviewProps> = ({
  ipv4,
  localNet,
  connectionDetails,
  livePingMs,
  isRefreshing,
  widgetTheme,
  showLatency,
  onCopyIp,
  onRefresh,
  onOpenAppHome,
  onToggleWidgetTheme,
}) => {
  const [copiedStyle, setCopiedStyle] = useState<'dark' | 'light' | null>(null);
  const [showCodeModal, setShowCodeModal] = useState(false);
  const [copiedCode, setCopiedCode] = useState(false);

  const latencyDisplay = Math.round(livePingMs ?? connectionDetails.latencyMs ?? 36);
  const flag = countryCodeToFlag(ipv4.countryCode);
  const isDarkGlass = widgetTheme === 'dark-glass';
  const shortIsp = ipv4.isp.split(',')[0].trim();

  const handleWidgetIpCopy = (e: React.MouseEvent, styleKey: 'dark' | 'light') => {
    e.stopPropagation();
    onCopyIp(ipv4.ip, 'Widget IP');
    setCopiedStyle(styleKey);
    window.setTimeout(() => setCopiedStyle(null), 1600);
  };

  const handleWidgetRefresh = (e: React.MouseEvent) => {
    e.stopPropagation();
    onRefresh();
  };

  const handleCopySnippet = async () => {
    try {
      await navigator.clipboard.writeText(GLANCE_WIDGET_SNIPPET);
      setCopiedCode(true);
      window.setTimeout(() => setCopiedCode(false), 1800);
    } catch {
      // ignore
    }
  };

  const render2x1Card = (mode: 'dark' | 'light') => {
    const dark = mode === 'dark';
    return (
      <div className="space-y-2">
        <div className="text-[10px] font-bold tracking-wider uppercase text-slate-600 dark:text-slate-300 text-center">
          {dark ? '1. DARK GLASSMORPHISM' : '2. MATERIAL YOU LIGHT'}
        </div>
        <div
          role="button"
          tabIndex={0}
          onClick={onOpenAppHome}
          onKeyDown={(e) => {
            if (e.key === 'Enter' || e.key === ' ') onOpenAppHome();
          }}
          aria-label={`${dark ? 'Dark Glassmorphism' : 'Material You Light'} 2x1 Widget Preview`}
          className={`w-full rounded-[22px] px-4 py-3.5 flex flex-col justify-between gap-2 cursor-pointer transition-transform duration-150 active:scale-[0.985] ${
            dark
              ? 'bg-gradient-to-br from-[#283447] via-[#1E2738] to-[#171E2B] border border-white/15 text-white shadow-lg shadow-slate-950/30'
              : 'bg-gradient-to-br from-white to-[#F8FAFC] border border-slate-200/90 text-[#0F172A] shadow-md shadow-slate-900/5'
          }`}
        >
          {/* Top Row: Indicator + IPv4 • Connection + Working Refresh Button */}
          <div className="flex items-center justify-between gap-2">
            <span
              className={`inline-flex items-center gap-1.5 text-[11px] font-medium truncate ${
                dark ? 'text-slate-200' : 'text-slate-600'
              }`}
            >
              {dark ? (
                <span className="w-2 h-2 rounded-full bg-emerald-400 shrink-0 shadow-[0_0_8px_rgba(52,211,153,0.7)]" />
              ) : (
                <Globe className="w-3.5 h-3.5 text-slate-500 shrink-0" />
              )}
              <span className="truncate">IPv4 • {localNet.connectionType}</span>
            </span>

            <button
              type="button"
              onClick={handleWidgetRefresh}
              aria-label={`Refresh ${dark ? 'Dark Glass' : 'Material Light'} widget IP`}
              title="Refresh public IP"
              className={`w-7 h-7 -mr-1 rounded-full flex items-center justify-center transition-colors shrink-0 ${
                dark
                  ? 'bg-white/10 hover:bg-white/20 text-slate-200'
                  : 'bg-slate-900/5 hover:bg-slate-900/10 text-slate-600'
              }`}
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin' : ''}`} />
            </button>
          </div>

          {/* Center IPv4 Address */}
          <button
            type="button"
            onClick={(e) => handleWidgetIpCopy(e, mode)}
            className="text-left group focus:outline-none"
            title="Tap to copy IP address"
          >
            <div className="font-mono tabular-nums text-[19px] sm:text-[20px] font-bold tracking-tight leading-snug break-all group-hover:opacity-80 transition-opacity">
              {copiedStyle === mode ? 'Copied!' : ipv4.ip}
            </div>
          </button>

          {/* Bottom Row: Flag + Country • ISP + Tinted Latency Pill */}
          <div className="flex items-center justify-between gap-2">
            <div
              className={`flex items-center gap-1.5 text-[11px] font-medium truncate min-w-0 ${
                dark ? 'text-slate-300' : 'text-slate-600'
              }`}
            >
              <span className="shrink-0">{flag}</span>
              <span className="truncate">
                {ipv4.country} {dark ? '|' : '•'} {shortIsp}
              </span>
            </div>

            {showLatency && (
              <span
                className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full font-mono tabular-nums text-[10px] font-semibold shrink-0 ${
                  dark
                    ? 'bg-[#173D36] border border-emerald-400/25 text-[#34D399]'
                    : 'bg-[#E6F7EE] border border-emerald-600/15 text-[#15803D]'
                }`}
              >
                {!dark && <Signal className="w-2.5 h-2.5" />}
                <span>{isRefreshing ? '...' : `${latencyDisplay} ms`}</span>
              </span>
            )}
          </div>
        </div>
        <div className="text-center">
          <span className="inline-block px-2.5 py-0.5 rounded-full bg-white/80 dark:bg-slate-800/80 border border-slate-200/80 dark:border-slate-700 text-[10px] font-medium text-slate-600 dark:text-slate-300">
            {dark ? 'Frosted Dark Glass • High Contrast' : 'Adaptive Light Theme • Clean & Crisp'}
          </span>
        </div>
      </div>
    );
  };

  return (
    <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
      <div className="flex items-center justify-between gap-3 mb-4">
        <div>
          <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
            Home Screen Widgets
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Both 2×1 Compact styles + 4×1 Pill Bar · Tap ↻ to refresh
          </p>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={onToggleWidgetTheme}
            className="px-2.5 py-1.5 rounded-full text-xs font-medium border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors whitespace-nowrap"
          >
            Pill: {isDarkGlass ? 'Dark' : 'Light'}
          </button>
          <button
            type="button"
            onClick={() => setShowCodeModal(true)}
            title="View Glance widget code"
            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-full border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
          >
            <Code2 className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Wallpaper Backdrop Simulation Container */}
      <div className="relative overflow-hidden rounded-2xl p-4 bg-gradient-to-br from-[#DCE4F4] via-[#CFD9EE] to-[#E5ECF9] dark:from-[#161C29] dark:via-[#121722] dark:to-[#182030]">
        <div className="relative z-10 space-y-4">
          {/* Both 2x1 Compact Widget Styles */}
          <div className="grid grid-cols-1 gap-4">
            {render2x1Card('dark')}
            {render2x1Card('light')}
          </div>

          {/* 4x1 Wide Pill Bar */}
          <div className="pt-1">
            <span className="block text-[10px] font-bold tracking-wider uppercase text-slate-600 dark:text-slate-300 mb-1.5">
              3. 4×1 WIDE PILL BAR
            </span>
            <div
              role="button"
              tabIndex={0}
              onClick={onOpenAppHome}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') onOpenAppHome();
              }}
              aria-label="4x1 Home Screen Pill Widget Preview"
              className={`w-full rounded-full px-4 py-3 flex items-center justify-between gap-3 cursor-pointer transition-transform duration-150 active:scale-[0.99] backdrop-blur-xl ${
                isDarkGlass
                  ? 'bg-[#D91A2230] border border-white/15 text-white shadow-lg shadow-black/25'
                  : 'bg-[#F8FAFC] border border-slate-200/90 text-slate-900 shadow-md shadow-black/10'
              }`}
            >
              {/* Left Side */}
              <button
                type="button"
                onClick={(e) => handleWidgetIpCopy(e, isDarkGlass ? 'dark' : 'light')}
                className="min-w-0 text-left focus:outline-none group"
              >
                <div className="flex items-center gap-1.5">
                  <span
                    className={`w-1.5 h-1.5 rounded-full shrink-0 ${
                      isRefreshing ? 'bg-amber-400' : 'bg-emerald-400'
                    }`}
                  />
                  <span className="font-mono tabular-nums text-sm font-semibold truncate group-hover:opacity-80">
                    {ipv4.ip}
                  </span>
                </div>
                <div
                  className={`text-[11px] truncate ${
                    isDarkGlass ? 'text-white/65' : 'text-slate-600'
                  }`}
                >
                  IPv4 · {formatRelativeTime(ipv4.updatedAt)}
                </div>
              </button>

              {/* Right Side */}
              <div className="flex items-center gap-2.5 shrink-0">
                <div className="text-right leading-tight">
                  <div className="text-xs font-medium flex items-center justify-end gap-1 max-w-[130px] truncate">
                    <Signal className="w-3 h-3 shrink-0 opacity-75" />
                    <span className="truncate">
                      {ipv4.isp.split(' ')[0]} · {localNet.connectionType}
                    </span>
                  </div>
                  <div
                    className={`text-[11px] font-mono tabular-nums ${
                      isDarkGlass ? 'text-white/70' : 'text-slate-600'
                    }`}
                  >
                    {flag} {connectionDetails.dataCenterCode}
                    {showLatency ? ` · ${latencyDisplay} ms` : ''}
                  </div>
                </div>

                <button
                  type="button"
                  onClick={handleWidgetRefresh}
                  aria-label="Refresh wide widget"
                  className={`w-8 h-8 rounded-full flex items-center justify-center transition-colors ${
                    isDarkGlass
                      ? 'bg-white/10 hover:bg-white/20 text-white'
                      : 'bg-slate-900/10 hover:bg-slate-900/15 text-slate-800'
                  }`}
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin' : ''}`} />
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Widget Code Drawer / Modal */}
      {showCodeModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-sm"
          onClick={() => setShowCodeModal(false)}
        >
          <div
            className="w-full max-w-2xl rounded-3xl bg-white dark:bg-[#161922] border border-slate-200 dark:border-slate-800 p-5 shadow-2xl max-h-[85vh] flex flex-col"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between gap-3 pb-3 border-b border-slate-100 dark:border-slate-800">
              <div className="flex items-center gap-2">
                <Sparkles className="w-4 h-4 text-slate-700 dark:text-slate-300" />
                <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  Jetpack Glance 2×1 Dual-Style Widgets
                </h3>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={handleCopySnippet}
                  className="px-3 py-1.5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-slate-900 text-xs font-medium inline-flex items-center gap-1.5"
                >
                  {copiedCode ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                  {copiedCode ? 'Copied' : 'Copy Kotlin'}
                </button>
                <button
                  type="button"
                  onClick={() => setShowCodeModal(false)}
                  className="w-8 h-8 rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
            </div>
            <pre className="mt-3 p-4 rounded-2xl bg-[#131620] text-slate-100 font-mono text-xs overflow-auto leading-relaxed">
              <code>{GLANCE_WIDGET_SNIPPET}</code>
            </pre>
          </div>
        </div>
      )}
    </section>
  );
};

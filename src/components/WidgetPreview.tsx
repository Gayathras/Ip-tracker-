import React, { useState } from 'react';
import { Check, Code2, Copy, RefreshCw, Signal, Sparkles, X } from 'lucide-react';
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

const GLANCE_WIDGET_SNIPPET = `// Android Jetpack Glance Widget (2x1 Compact)
@Composable
fun Compact2x1WidgetContent(snap: WidgetSnapshot) {
    val bgColor = if (snap.darkGlass) Color(0xCC1C1E2E) else Color.White
    val primaryInk = if (snap.darkGlass) Color.White else Color(0xFF111318)
    val mutedInk = if (snap.darkGlass) Color(0xB3FFFFFF) else Color(0xFF64748B)
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bgColor))
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Text("🌐 \${snap.country}", style = TextStyle(color = ColorProvider(mutedInk), fontSize = 11.sp))
                Spacer(GlanceModifier.defaultWeight())
                Text("↻", modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()))
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = snap.ip,
                style = TextStyle(color = ColorProvider(primaryInk), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())
            )
            Spacer(GlanceModifier.height(4.dp))
            Text("\${snap.connectionType} · \${snap.latencyMs} ms", style = TextStyle(color = ColorProvider(mutedInk), fontSize = 11.sp))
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
  const [copiedWidgetIp, setCopiedWidgetIp] = useState(false);
  const [showCodeModal, setShowCodeModal] = useState(false);
  const [copiedCode, setCopiedCode] = useState(false);

  const latencyDisplay = Math.round(livePingMs ?? connectionDetails.latencyMs ?? 36);
  const flag = countryCodeToFlag(ipv4.countryCode);
  const isDarkGlass = widgetTheme === 'dark-glass';

  const handleWidgetIpCopy = (e: React.MouseEvent) => {
    e.stopPropagation();
    onCopyIp(ipv4.ip, 'Widget IP');
    setCopiedWidgetIp(true);
    window.setTimeout(() => setCopiedWidgetIp(false), 1600);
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

  return (
    <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
      <div className="flex items-center justify-between gap-3 mb-4">
        <div>
          <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
            Home Screen Widget
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Interactive 2×1 Compact &amp; 4×1 Pill previews · Tap IP to copy
          </p>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={onToggleWidgetTheme}
            className="px-2.5 py-1.5 rounded-full text-xs font-medium border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors whitespace-nowrap"
          >
            {isDarkGlass ? 'Dark Glass' : 'Light Card'}
          </button>
          <button
            type="button"
            onClick={() => setShowCodeModal(true)}
            title="View widget code"
            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-full border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
          >
            <Code2 className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Wallpaper Backdrop Simulation Container */}
      <div className={`relative overflow-hidden rounded-2xl p-4 ${
        isDarkGlass
          ? 'bg-gradient-to-br from-[#23293D] via-[#1B2335] to-[#131722]'
          : 'bg-gradient-to-br from-[#D7E0F5] via-[#CDD8EE] to-[#DEE6F8] dark:from-[#161B26] dark:via-[#121722] dark:to-[#182030]'
      }`}>
        <div className="relative z-10 space-y-4">
          {/* 2x1 Compact Card matching Android Picker Screenshot */}
          <div className="flex flex-col items-center">
            <div
              role="button"
              tabIndex={0}
              onClick={onOpenAppHome}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') onOpenAppHome();
              }}
              aria-label="2x1 Compact Widget Preview — tap background to open Home"
              className={`w-full max-w-[216px] rounded-[24px] px-4 py-3.5 flex flex-col justify-between gap-1.5 cursor-pointer transition-transform duration-150 active:scale-[0.98] backdrop-blur-xl ${
                isDarkGlass
                  ? 'bg-[#CC1C1E2E] border border-[#33FFFFFF] text-white shadow-lg shadow-black/25'
                  : 'bg-white border border-white/80 text-slate-900 shadow-sm'
              }`}
            >
              {/* Top Row: Globe + Country + Refresh */}
              <div className="flex items-center justify-between gap-2">
                <span
                  className={`inline-flex items-center gap-1.5 text-[11px] font-medium truncate ${
                    isDarkGlass ? 'text-white/75' : 'text-slate-500'
                  }`}
                >
                  <span aria-hidden="true">🌐</span>
                  <span className="truncate">{ipv4.country}</span>
                </span>

                <button
                  type="button"
                  onClick={handleWidgetRefresh}
                  aria-label="Refresh widget IP"
                  className={`w-6 h-6 -mr-1 rounded-full flex items-center justify-center transition-colors ${
                    isDarkGlass
                      ? 'hover:bg-white/15 text-white/80'
                      : 'hover:bg-slate-100 text-slate-500'
                  }`}
                >
                  <RefreshCw
                    className={`w-3 h-3 ${isRefreshing ? 'animate-spin' : ''}`}
                  />
                </button>
              </div>

              {/* Center IP (Tap to copy) */}
              <button
                type="button"
                onClick={handleWidgetIpCopy}
                className="text-left group focus:outline-none"
                title="Tap to copy IP address"
              >
                <div className="font-mono tabular-nums text-[17px] font-bold tracking-tight leading-snug break-all group-hover:opacity-80 transition-opacity">
                  {copiedWidgetIp ? 'Copied!' : ipv4.ip}
                </div>
              </button>

              {/* Bottom Row */}
              <div
                className={`flex items-center gap-1.5 text-[11px] font-medium truncate ${
                  isDarkGlass ? 'text-white/75' : 'text-slate-500'
                }`}
              >
                <span>{flag}</span>
                <span className="truncate">
                  {localNet.connectionType}
                  {showLatency ? ` · ${latencyDisplay} ms` : ''}
                </span>
              </div>
            </div>
            <div className={`mt-1.5 text-center text-[11px] font-medium leading-tight ${
              isDarkGlass ? 'text-white/70' : 'text-slate-700 dark:text-slate-300'
            }`}>
              <div>IP Finder · Compact</div>
              <div className="opacity-70">2 × 1</div>
            </div>
          </div>

          {/* 4x1 Wide Pill Bar */}
          <div>
            <span className="block text-[11px] font-medium text-white/60 mb-1.5">
              4×1 Wide Pill Bar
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
                  ? 'bg-[#CC1C1E2E] border border-[#33FFFFFF] text-white shadow-lg shadow-black/25'
                  : 'bg-[#E6FFFFFF] border border-white/60 text-slate-900 shadow-lg shadow-black/15'
              }`}
            >
              {/* Left Side */}
              <button
                type="button"
                onClick={handleWidgetIpCopy}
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
                    <span className="truncate">{ipv4.isp.split(' ')[0]} · {localNet.connectionType}</span>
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
                  <RefreshCw
                    className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin' : ''}`}
                  />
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
                  Jetpack Glance 2×2 Widget Layout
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

import React, { useState } from 'react';
import { RefreshCw, WifiOff, Wrench } from 'lucide-react';
import offlineImg from '../assets/images/offline_network_illustration_1797502537882.jpg';

interface OfflinePageProps {
  isChecking: boolean;
  lastKnownIp?: string;
  isPreview?: boolean;
  onRetry: () => void;
  onExitPreview?: () => void;
  onUseOfflineTools: () => void;
}

export const OfflinePage: React.FC<OfflinePageProps> = ({
  isChecking,
  lastKnownIp,
  isPreview = false,
  onRetry,
  onExitPreview,
  onUseOfflineTools,
}) => {
  const [imgFailed, setImgFailed] = useState(false);

  return (
    <div className="max-w-md mx-auto px-4 py-8 sm:py-12">
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-6 text-center space-y-4">
        {/* Clean Editorial Illustration with Fallback */}
        <div className="relative rounded-2xl overflow-hidden bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/70 dark:border-slate-800 aspect-[4/3] flex items-center justify-center">
          {!imgFailed ? (
            <img
              src={offlineImg}
              alt="Router and cloud disconnected offline illustration"
              referrerPolicy="no-referrer"
              onError={() => setImgFailed(true)}
              className="w-full h-full object-cover dark:brightness-90 dark:contrast-105"
            />
          ) : (
            <svg viewBox="0 0 240 160" className="w-48 h-32 text-slate-400" fill="none" aria-hidden="true">
              <rect x="34" y="96" width="76" height="28" rx="6" className="fill-slate-800 dark:fill-slate-700" />
              <circle cx="48" cy="110" r="3" fill="#EF4444" />
              <path d="M56 80 L56 96 M88 80 L88 96" stroke="currentColor" strokeWidth="3" strokeLinecap="round" />
              <path d="M114 110 H156 Q168 110 168 96 V86" stroke="currentColor" strokeWidth="2" strokeDasharray="5 5" />
              <path
                d="M150 76 C140 76 134 69 134 61 C134 54 139 48 146 47 C149 38 158 32 168 32 C180 32 190 41 191 53 C197 54 202 60 202 66 C202 72 196 76 189 76 Z"
                className="stroke-slate-400 fill-white dark:fill-slate-900"
                strokeWidth="2.5"
              />
            </svg>
          )}
        </div>

        {/* Status Text */}
        <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-rose-50 dark:bg-rose-950/50 text-xs font-semibold text-rose-600 dark:text-rose-400">
          <WifiOff className="w-3.5 h-3.5" />
          <span>{isPreview ? 'Offline Preview' : 'No Internet Connection'}</span>
        </div>

        <div className="space-y-2">
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white tracking-tight">
            You&apos;re offline
          </h1>
          <p className="text-xs sm:text-sm leading-relaxed text-slate-500 dark:text-slate-400">
            IP Finder can&apos;t reach any Wi-Fi or mobile network right now. Reconnect to the
            internet or turn off Airplane Mode to inspect your live IP and latency.
          </p>
        </div>

        {lastKnownIp && (
          <div className="rounded-2xl bg-[#F7F8FA] dark:bg-[#0E1015] border border-slate-200/80 dark:border-slate-800 px-4 py-2.5 flex items-center justify-between text-xs">
            <span className="text-slate-500 dark:text-slate-400">Last known IPv4</span>
            <span className="font-mono font-semibold text-slate-900 dark:text-slate-100">
              {lastKnownIp}
            </span>
          </div>
        )}

        <div className="pt-2 space-y-2.5">
          <button
            type="button"
            onClick={isPreview && onExitPreview ? onExitPreview : onRetry}
            disabled={isChecking}
            className="w-full min-h-[46px] px-5 rounded-full bg-[#111111] dark:bg-white text-white dark:text-[#111111] text-sm font-semibold inline-flex items-center justify-center gap-2 hover:opacity-90 disabled:opacity-60 transition-opacity"
          >
            <RefreshCw className={`w-4 h-4 ${isChecking ? 'animate-spin' : ''}`} />
            <span>
              {isPreview
                ? 'Back to Live App'
                : isChecking
                  ? 'Checking connection...'
                  : 'Try again'}
            </span>
          </button>

          <button
            type="button"
            onClick={onUseOfflineTools}
            className="w-full min-h-[44px] px-4 rounded-full border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#161922] text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 inline-flex items-center justify-center gap-2"
          >
            <Wrench className="w-3.5 h-3.5" />
            <span>Use Offline Tools (CIDR &amp; IP Log)</span>
          </button>
        </div>
      </section>
    </div>
  );
};

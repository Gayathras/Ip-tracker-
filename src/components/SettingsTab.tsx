import React from 'react';
import { Moon, RotateCcw, Sun } from 'lucide-react';
import {
  AppSettings,
  DataSourcePreference,
  RefreshIntervalSec,
  WidgetThemeMode,
} from '../types/network';

interface SettingsTabProps {
  settings: AppSettings;
  onUpdateSettings: (next: AppSettings) => void;
  onResetDefaults: () => void;
}

export const SettingsTab: React.FC<SettingsTabProps> = ({
  settings,
  onUpdateSettings,
  onResetDefaults,
}) => {
  const update = (patch: Partial<AppSettings>) => {
    onUpdateSettings({ ...settings, ...patch });
  };

  return (
    <div className="space-y-5">
      {/* Theme Section */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          Appearance
        </h2>
        <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
          Switch between clean Material You light surfaces and dark mode.
        </p>

        <div className="mt-4 grid grid-cols-2 gap-2.5">
          <button
            type="button"
            onClick={() => update({ theme: 'light' })}
            className={`min-h-[46px] px-4 rounded-2xl border text-sm font-medium inline-flex items-center justify-center gap-2 transition-colors ${
              settings.theme === 'light'
                ? 'bg-[#111111] border-[#111111] text-white'
                : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
            }`}
          >
            <Sun className="w-4 h-4" />
            <span>Light Surface</span>
          </button>

          <button
            type="button"
            onClick={() => update({ theme: 'dark' })}
            className={`min-h-[46px] px-4 rounded-2xl border text-sm font-medium inline-flex items-center justify-center gap-2 transition-colors ${
              settings.theme === 'dark'
                ? 'bg-white border-white text-[#111111]'
                : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
            }`}
          >
            <Moon className="w-4 h-4" />
            <span>Dark Mode</span>
          </button>
        </div>
      </section>

      {/* Widget Customization */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5 space-y-4">
        <div>
          <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Home Screen Widget
          </h2>
          <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
            Customize the 2×2 and 4×1 companion widgets (all styles unlocked).
          </p>
        </div>

        <div className="grid grid-cols-2 gap-2.5">
          {(
            [
              { id: 'dark-glass', label: 'Dark Glassmorphism' },
              { id: 'light-frosted', label: 'Light Frosted' },
            ] as Array<{ id: WidgetThemeMode; label: string }>
          ).map((opt) => (
            <button
              key={opt.id}
              type="button"
              onClick={() => update({ widgetTheme: opt.id })}
              className={`min-h-[44px] px-3 rounded-2xl border text-xs sm:text-sm font-medium transition-colors ${
                settings.widgetTheme === opt.id
                  ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                  : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>

        <label className="flex items-center justify-between gap-3 pt-2 cursor-pointer">
          <div>
            <div className="text-sm font-medium text-slate-900 dark:text-slate-100">
              Show latency on widgets
            </div>
            <div className="text-xs text-slate-500 dark:text-slate-400">
              Display live millisecond RTT alongside country and radio type.
            </div>
          </div>
          <input
            type="checkbox"
            checked={settings.widgetShowLatency}
            onChange={(e) => update({ widgetShowLatency: e.target.checked })}
            className="w-5 h-5 accent-[#111111] dark:accent-white rounded"
          />
        </label>
      </section>

      {/* Auto Refresh Interval */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          Public IP Refresh Interval
        </h2>
        <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
          Choose how often public IPv4/IPv6 metadata is automatically refreshed.
        </p>

        <div className="mt-4 grid grid-cols-4 gap-2">
          {(
            [
              { val: 0, label: 'Manual' },
              { val: 15, label: '15s' },
              { val: 30, label: '30s' },
              { val: 60, label: '60s' },
            ] as Array<{ val: RefreshIntervalSec; label: string }>
          ).map((item) => (
            <button
              key={item.val}
              type="button"
              onClick={() => update({ refreshIntervalSec: item.val })}
              className={`min-h-[42px] rounded-2xl border text-xs sm:text-sm font-medium transition-colors ${
                settings.refreshIntervalSec === item.val
                  ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                  : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </section>

      {/* Data Source */}
      <section className="rounded-3xl bg-white dark:bg-[#161922] border border-slate-200/80 dark:border-slate-800 p-5">
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          IP Lookup Data Source
        </h2>
        <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
          Select the CORS-friendly geolocation provider or force offline snapshot mode.
        </p>

        <div className="mt-4 space-y-2">
          {(
            [
              { id: 'auto', label: 'Auto (ipwho.is with ipapi.co fallback)' },
              { id: 'ipwho', label: 'ipwho.is (Primary)' },
              { id: 'ipapi', label: 'ipapi.co (Secondary)' },
              { id: 'fallback', label: 'Offline Demo Snapshot (Rakuten Mobile JP)' },
            ] as Array<{ id: DataSourcePreference; label: string }>
          ).map((src) => (
            <button
              key={src.id}
              type="button"
              onClick={() => update({ dataSource: src.id })}
              className={`w-full min-h-[44px] px-4 rounded-2xl border text-left text-sm font-medium transition-colors ${
                settings.dataSource === src.id
                  ? 'bg-[#111111] dark:bg-white text-white dark:text-[#111111] border-transparent'
                  : 'bg-[#F7F8FA] dark:bg-[#0E1015] border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
              }`}
            >
              {src.label}
            </button>
          ))}
        </div>
      </section>

      {/* Reset Preferences */}
      <div className="flex justify-center pt-1">
        <button
          type="button"
          onClick={onResetDefaults}
          className="min-h-[44px] px-5 rounded-full border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 inline-flex items-center gap-2"
        >
          <RotateCcw className="w-3.5 h-3.5" />
          <span>Reset All Preferences</span>
        </button>
      </div>
    </div>
  );
};

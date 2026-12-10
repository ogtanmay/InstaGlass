import React, { useState } from 'react';
import { RotateCcw } from 'lucide-react';
import {
  formatSettingValue,
  GlassValues,
  SectionId,
  SECTIONS,
  SETTINGS_CATALOG,
} from '../data/settings';

interface TuningPanelProps {
  values: GlassValues;
  onChange: (key: string, value: boolean | number) => void;
  onResetAll: () => void;
}

export const TuningPanel: React.FC<TuningPanelProps> = ({
  values,
  onChange,
  onResetAll,
}) => {
  const [activeSection, setActiveSection] = useState<SectionId>('CAPSULE');
  const currentMeta = SECTIONS.find((s) => s.id === activeSection) ?? SECTIONS[0];
  const items = SETTINGS_CATALOG.filter((s) => s.section === activeSection);

  return (
    <div className="bg-white border border-neutral-200 rounded-2xl overflow-hidden flex flex-col">
      {/* Header + Reset */}
      <div className="flex items-center justify-between gap-4 px-5 py-4 border-b border-neutral-200">
        <div>
          <h3 className="font-display font-semibold text-base text-neutral-900">
            Live Parameter Studio
          </h3>
          <p className="text-xs text-neutral-500 mt-0.5">{currentMeta.description}</p>
        </div>
        <button
          type="button"
          onClick={onResetAll}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-neutral-700 bg-neutral-100 hover:bg-neutral-200 rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
        >
          <RotateCcw className="w-3.5 h-3.5" />
          Reset all
        </button>
      </div>

      {/* Section tabs (interactive filter controls) */}
      <div className="flex items-center gap-1.5 px-5 py-3 border-b border-neutral-200 overflow-x-auto bg-neutral-50/70">
        {SECTIONS.map((sec) => {
          const active = sec.id === activeSection;
          return (
            <button
              key={sec.id}
              type="button"
              onClick={() => setActiveSection(sec.id)}
              className={`px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                active
                  ? 'bg-neutral-900 text-white'
                  : 'text-neutral-600 hover:text-neutral-900 hover:bg-neutral-200/70'
              }`}
            >
              {sec.title}
            </button>
          );
        })}
      </div>

      {/* Controls list */}
      <div className="divide-y divide-neutral-100 px-5 py-2 max-h-[540px] overflow-y-auto">
        {items.map((setting) => {
          if (setting.type === 'bool') {
            const checked = Boolean(values[setting.key]);
            return (
              <div
                key={setting.key}
                className="flex items-center justify-between gap-4 py-3.5"
              >
                <div className="min-w-0">
                  <div className="text-sm font-medium text-neutral-900">
                    {setting.title}
                  </div>
                  {(setting.summary || setting.needsRestart) && (
                    <p className="text-xs text-neutral-500 mt-0.5">
                      {[
                        setting.summary,
                        setting.needsRestart ? 'Restart or Force Stop Instagram to apply.' : null,
                      ]
                        .filter(Boolean)
                        .join(' ')}
                    </p>
                  )}
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={checked}
                  onClick={() => onChange(setting.key, !checked)}
                  className={`relative w-11 h-6 rounded-full transition-colors shrink-0 cursor-pointer ${
                    checked ? 'bg-[#E1306C]' : 'bg-neutral-300'
                  }`}
                >
                  <span
                    className={`block w-5 h-5 rounded-full bg-white shadow transition-transform ${
                      checked ? 'translate-x-5.5' : 'translate-x-0.5'
                    }`}
                  />
                </button>
              </div>
            );
          }

          const val = Number(values[setting.key]);
          const modified = Math.abs(val - setting.defaultValue) > 0.001;
          return (
            <div key={setting.key} className="py-3.5">
              <div className="flex items-center justify-between gap-3 mb-1.5">
                <div className="min-w-0">
                  <span className="text-sm font-medium text-neutral-900">
                    {setting.title}
                  </span>
                  {setting.summary && (
                    <span className="text-xs text-neutral-500 ml-2">
                      {setting.summary}
                    </span>
                  )}
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <span className="font-mono text-xs font-semibold text-[#E1306C] tabular-nums">
                    {formatSettingValue(val, setting.unit)}
                  </span>
                  {modified && (
                    <button
                      type="button"
                      onClick={() => onChange(setting.key, setting.defaultValue)}
                      className="text-xs text-neutral-500 hover:text-neutral-900 underline cursor-pointer"
                    >
                      Reset
                    </button>
                  )}
                </div>
              </div>
              <input
                type="range"
                min={setting.min}
                max={setting.max}
                step={(setting.max - setting.min) / 250}
                value={val}
                onChange={(e) => onChange(setting.key, parseFloat(e.target.value))}
                className="w-full glass-slider bg-neutral-200"
              />
            </div>
          );
        })}
      </div>
    </div>
  );
};

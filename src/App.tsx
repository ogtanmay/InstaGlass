import React, { useEffect, useState } from 'react';
import { Download, Smartphone, ShieldCheck, Wrench } from 'lucide-react';
import { PhonePreview } from './components/PhonePreview';
import { TuningPanel } from './components/TuningPanel';
import { getDefaultValues, GlassValues } from './data/settings';

const STORAGE_KEY = 'instaglass_web_preview_settings_v1';

export const App: React.FC = () => {
  const [values, setValues] = useState<GlassValues>(() => {
    const defaults = getDefaultValues();
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (!saved) return defaults;
      return { ...defaults, ...JSON.parse(saved) };
    } catch {
      return defaults;
    }
  });
  const [lightTheme, setLightTheme] = useState(false);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(values));
    } catch {
      // Ignore storage quota errors
    }
  }, [values]);

  const handleSettingChange = (key: string, value: boolean | number) => {
    setValues((prev) => ({ ...prev, [key]: value }));
  };

  const handleResetAll = () => {
    setValues(getDefaultValues());
  };

  return (
    <div className="min-h-screen flex flex-col bg-[#F6F6F8] text-[#111315]">
      {/* Strict 3-zone Top Bar Contract */}
      <header className="sticky top-0 z-30 bg-[#F6F6F8]/90 backdrop-blur-md border-b border-neutral-200">
        <div className="max-w-6xl mx-auto flex items-center justify-between gap-8 px-6 py-4">
          <a
            href="#top"
            className="font-display text-lg font-bold tracking-tight text-neutral-900 whitespace-nowrap shrink-0"
          >
            InstaGlass
          </a>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-neutral-600">
            <a
              href="#preview"
              className="hover:text-neutral-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0"
            >
              Preview
            </a>
            <a
              href="#setup"
              className="hover:text-neutral-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0"
            >
              Setup
            </a>
            <a
              href="#features"
              className="hover:text-neutral-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0"
            >
              Features
            </a>
            <a
              href="#credits"
              className="hover:text-neutral-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0"
            >
              Credits
            </a>
          </nav>

          <div className="flex items-center shrink-0">
            <a
              href="/downloads/InstaGlass-v1.0.2-release.apk"
              download="InstaGlass-v1.0.2-release.apk"
              className="inline-flex items-center gap-2 px-4 py-2 text-xs font-semibold text-white bg-[#E1306C] hover:bg-[#c8235b] rounded-lg transition-colors whitespace-nowrap shrink-0"
            >
              <Download className="w-3.5 h-3.5" />
              Download APK
            </a>
          </div>
        </div>
      </header>

      <main id="top" className="flex-1">
        {/* Hero */}
        <section className="max-w-6xl mx-auto px-6 pt-12 pb-10">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 items-center">
            <div className="lg:col-span-6 space-y-5">
              <div className="flex items-center gap-2 text-xs font-medium text-neutral-500">
                <span>Android 13+</span>
                <span aria-hidden="true">·</span>
                <span>LSPatch (Non-Root) &amp; LSPosed (Root)</span>
                <span aria-hidden="true">·</span>
                <span className="font-mono tabular-nums">v1.0.2</span>
              </div>

              <h1
                className="font-display font-bold tracking-tight text-neutral-900 leading-[1.08]"
                style={{ fontSize: 'clamp(2.25rem, 4vw, 3.35rem)', textWrap: 'balance' }}
              >
                iOS 26 liquid glass, built for Instagram on Android.
              </h1>

              <p className="text-base text-neutral-600 leading-relaxed max-w-xl">
                Adds a floating refractive glass capsule, spring-physics selection pill,
                translucent context menus, and an InstaEclipse-style in-app menu — working
                on both non-root devices via LSPatch and rooted devices via LSPosed.
              </p>

              <div className="flex flex-wrap items-center gap-3 pt-2">
                <a
                  href="/downloads/InstaGlass-v1.0.2-release.apk"
                  download="InstaGlass-v1.0.2-release.apk"
                  className="inline-flex items-center gap-2 px-5 py-2.5 text-sm font-semibold text-white bg-neutral-900 hover:bg-neutral-800 rounded-lg transition-colors whitespace-nowrap shrink-0"
                >
                  <Download className="w-4 h-4" />
                  Download Release APK (4.0 MB)
                </a>
                <a
                  href="#setup"
                  className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-neutral-700 bg-white border border-neutral-200 hover:bg-neutral-50 rounded-lg transition-colors whitespace-nowrap shrink-0"
                >
                  Non-Root Setup Guide
                </a>
              </div>
            </div>

            <div className="lg:col-span-6">
              <div className="bg-white border border-neutral-200 rounded-2xl overflow-hidden">
                <img
                  src="/media/banner.png"
                  alt="InstaGlass liquid glass showcase banner"
                  className="w-full h-auto object-cover"
                />
              </div>
            </div>
          </div>
        </section>

        {/* Interactive Studio: Android preview + Live tuning */}
        <section id="preview" className="max-w-6xl mx-auto px-6 py-10 border-t border-neutral-200">
          <div className="mb-8">
            <h2 className="font-display text-2xl font-bold text-neutral-900 tracking-tight">
              Interactive Preview &amp; In-App Menu Simulator
            </h2>
            <p className="text-sm text-neutral-600 mt-1">
              Test every capsule, pill, scroll, and menu parameter here. On your phone,
              long-press the Explore tab inside Instagram to open this same liquid glass menu live.
            </p>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            <div className="lg:col-span-5">
              <PhonePreview
                values={values}
                onChange={handleSettingChange}
                onResetAll={handleResetAll}
                lightTheme={lightTheme}
                onThemeChange={setLightTheme}
              />
            </div>

            <div className="lg:col-span-7">
              <TuningPanel
                values={values}
                onChange={handleSettingChange}
                onResetAll={handleResetAll}
              />
            </div>
          </div>
        </section>

        {/* Non-Root & Root Setup */}
        <section id="setup" className="max-w-6xl mx-auto px-6 py-12 border-t border-neutral-200">
          <div className="mb-8">
            <h2 className="font-display text-2xl font-bold text-neutral-900 tracking-tight">
              Setup Guide
            </h2>
            <p className="text-sm text-neutral-600 mt-1">
              Choose rootless patching with LSPatch or standard Xposed activation with LSPosed / Vector.
            </p>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div className="bg-white border border-neutral-200 rounded-2xl p-6 space-y-4">
              <div className="flex items-center gap-3">
                <div className="w-9 h-9 rounded-lg bg-[#E1306C]/10 text-[#E1306C] flex items-center justify-center shrink-0">
                  <Smartphone className="w-4 h-4" />
                </div>
                <div>
                  <h3 className="font-display font-semibold text-base text-neutral-900">
                    01. Non-Root Setup (LSPatch — like InstaEclipse)
                  </h3>
                  <p className="text-xs text-neutral-500">
                    No root or unlocked bootloader required
                  </p>
                </div>
              </div>

              <ol className="space-y-2.5 text-sm text-neutral-700 list-decimal list-inside leading-relaxed">
                <li>
                  Install the <span className="font-medium text-neutral-900">InstaGlass APK</span> and{' '}
                  <span className="font-medium text-neutral-900">LSPatch</span> (e.g. JingMatrix LSPatch).
                </li>
                <li>
                  In LSPatch, patch a clean Instagram APK (Local or Embedded mode, with{' '}
                  <span className="font-medium text-neutral-900">Inject loader dex</span> enabled),
                  uninstall unpatched Instagram, and install the patched APK.
                </li>
                <li>
                  In LSPatch → Apps → Instagram → Module Scope, enable{' '}
                  <span className="font-medium text-neutral-900">InstaGlass</span>.
                </li>
                <li>
                  Open Instagram and <span className="font-medium text-neutral-900">long-press Explore</span>{' '}
                  anytime for the in-app liquid glass menu, or tune in the companion app (Force Stop via
                  App Info when prompted).
                </li>
              </ol>
            </div>

            <div className="bg-white border border-neutral-200 rounded-2xl p-6 space-y-4">
              <div className="flex items-center gap-3">
                <div className="w-9 h-9 rounded-lg bg-neutral-100 text-neutral-800 flex items-center justify-center shrink-0">
                  <ShieldCheck className="w-4 h-4" />
                </div>
                <div>
                  <h3 className="font-display font-semibold text-base text-neutral-900">
                    02. Root Setup (LSPosed / Vector)
                  </h3>
                  <p className="text-xs text-neutral-500">
                    Supports XSharedPreferences and one-tap su restart
                  </p>
                </div>
              </div>

              <ol className="space-y-2.5 text-sm text-neutral-700 list-decimal list-inside leading-relaxed">
                <li>Install the InstaGlass APK on your rooted device.</li>
                <li>
                  Open <span className="font-medium text-neutral-900">LSPosed</span> or{' '}
                  <span className="font-medium text-neutral-900">Vector</span>, enable InstaGlass,
                  and select <span className="font-medium text-neutral-900">Instagram</span> in scope.
                </li>
                <li>
                  Open InstaGlass, adjust your glass parameters, and tap{' '}
                  <span className="font-medium text-neutral-900">Restart Instagram</span>.
                </li>
              </ol>

              <div className="pt-2 border-t border-neutral-100 flex items-center gap-2 text-xs text-neutral-500">
                <Wrench className="w-3.5 h-3.5 shrink-0" />
                <span>
                  Dual settings architecture: local Instagram cache, exported ContentProvider sync, and XSharedPreferences.
                </span>
              </div>
            </div>
          </div>
        </section>

        {/* Real Media Feature Demos */}
        <section id="features" className="max-w-6xl mx-auto px-6 py-12 border-t border-neutral-200">
          <div className="mb-8">
            <h2 className="font-display text-2xl font-bold text-neutral-900 tracking-tight">
              Recorded on Device
            </h2>
            <p className="text-sm text-neutral-600 mt-1">
              Captures from the native Android RuntimeShader &amp; RenderThread implementation inside Instagram.
            </p>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            {[
              {
                src: '/media/pill.gif',
                title: 'Spring-Physics Pill',
                desc: 'Moves on a dedicated compositor thread so switching tabs never stutters.',
              },
              {
                src: '/media/scroll.gif',
                title: 'Shrink on Scroll',
                desc: 'Compacts cleanly as you scroll down your feed and restores on scroll up.',
              },
              {
                src: '/media/app.gif',
                title: 'Miuix & Material 3 Companion',
                desc: 'Includes HyperOS and Material 3 Expressive styles with live preview.',
              },
            ].map((demo) => (
              <div
                key={demo.title}
                className="bg-white border border-neutral-200 rounded-2xl overflow-hidden flex flex-col"
              >
                <div className="bg-neutral-950 aspect-[9/14] overflow-hidden">
                  <img
                    src={demo.src}
                    alt={demo.title}
                    className="w-full h-full object-cover"
                  />
                </div>
                <div className="p-4">
                  <h3 className="font-display font-semibold text-sm text-neutral-900">
                    {demo.title}
                  </h3>
                  <p className="text-xs text-neutral-600 mt-1 leading-relaxed">{demo.desc}</p>
                </div>
              </div>
            ))}
          </div>
        </section>
      </main>

      {/* Quiet Footer */}
      <footer id="credits" className="border-t border-neutral-200 bg-white">
        <div className="max-w-6xl mx-auto px-6 py-8 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 text-xs text-neutral-500">
          <div>
            <span className="font-display font-semibold text-neutral-900">InstaGlass</span>
            <span className="mx-2" aria-hidden="true">·</span>
            <span>MIT License · Not affiliated with Instagram or Meta</span>
          </div>
          <div>
            <span>Glass shaders by Kyant0/backdrop · Preview photos by @mha.mahamek · Built for Android 13+</span>
          </div>
        </div>
      </footer>
    </div>
  );
};

export default App;

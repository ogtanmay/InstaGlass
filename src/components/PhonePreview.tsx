import React, { useRef, useState } from 'react';
import {
  Bookmark,
  Compass,
  Heart,
  Home,
  MessageCircle,
  MoreHorizontal,
  PlaySquare,
  RotateCcw,
  Send,
  Share2,
  SlidersHorizontal,
  User,
  X,
} from 'lucide-react';
import {
  formatSettingValue,
  GlassValues,
  PREVIEW_CREATOR,
  PREVIEW_POSTS,
  PreviewPost,
  SectionId,
  SECTIONS,
  SETTINGS_CATALOG,
} from '../data/settings';

interface PhonePreviewProps {
  values: GlassValues;
  onChange: (key: string, val: boolean | number) => void;
  onResetAll: () => void;
  lightTheme: boolean;
  onThemeChange: (light: boolean) => void;
}

interface TabDef {
  id: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}

const TABS: TabDef[] = [
  { id: 'feed_tab', label: 'Home', icon: Home },
  { id: 'clips_tab', label: 'Reels', icon: PlaySquare },
  { id: 'direct_tab', label: 'Messages', icon: Send },
  { id: 'search_tab', label: 'Explore', icon: Compass },
  { id: 'profile_tab', label: 'Profile', icon: User },
];

export const PhonePreview: React.FC<PhonePreviewProps> = ({
  values,
  onChange,
  onResetAll,
  lightTheme,
  onThemeChange,
}) => {
  const [activeTabIndex, setActiveTabIndex] = useState(0);
  const [dragTabPos, setDragTabPos] = useState<number | null>(null);
  const [barPressed, setBarPressed] = useState(false);
  const [compact, setCompact] = useState(false);
  const [likedIds, setLikedIds] = useState<Record<number, boolean>>({});
  const [inAppMenuOpen, setInAppMenuOpen] = useState(false);
  const [inAppSection, setInAppSection] = useState<SectionId>('CAPSULE');
  const [peekPost, setPeekPost] = useState<PreviewPost | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);

  const lastScrollTopRef = useRef(0);
  const scrollAccumRef = useRef(0);
  const barRef = useRef<HTMLDivElement | null>(null);
  const dragActiveRef = useRef(false);
  const startXRef = useRef(0);
  const longPressTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const floatingBar = Boolean(values.floating_bar);
  const pillDrag = Boolean(values.pill_drag);
  const compactOnScroll = Boolean(values.compact_on_scroll);
  const chromatic = Boolean(values.chromatic_aberration);
  const contextMenuGlass = Boolean(values.context_menu_glass);

  const capsuleHeight = Number(values.capsule_height ?? 54);
  const capsuleMargin = Number(values.capsule_margin ?? 21);
  const capsuleBlur = Number(values.capsule_blur ?? 8);
  const capsuleSat = Number(values.capsule_saturation ?? 1.5);
  const tintAlpha = lightTheme
    ? Number(values.capsule_tint_light ?? 0.65)
    : Number(values.capsule_tint ?? 0.4);
  const edgeAlpha = Number(values.capsule_edge ?? 0.12);
  const rimAlpha = Number(values.rim_alpha ?? 0.5);
  const pillTint = lightTheme
    ? Number(values.pill_tint_light ?? 0.1)
    : Number(values.pill_tint ?? 0.16);
  const pillInsetH = Number(values.pill_inset_h ?? 4);
  const pillInsetV = Number(values.pill_inset_v ?? 4);
  const pillLift = Number(values.pill_lift ?? 6);
  const pressScale = Number(values.press_scale ?? 0.02);
  const compactScale = Number(values.compact_scale ?? 0.86);
  const compactTrigger = Number(values.compact_trigger ?? 24);
  const menuBlur = Number(values.menu_blur ?? 10);
  const menuDim = Number(values.menu_backdrop_dim ?? 0.32);
  const menuTint = lightTheme
    ? Number(values.menu_tint_light ?? 0.24)
    : Number(values.menu_tint ?? 0.28);
  const menuRadius = Number(values.menu_corner_radius ?? 24);
  const menuRim = Number(values.menu_rim_alpha ?? 0.72);
  const peekScale = Number(values.peek_card_scale ?? 1.03);

  const showToast = (msg: string) => {
    setToastMsg(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToastMsg(null), 2200);
  };

  const clearLongPress = () => {
    if (longPressTimerRef.current !== null) {
      window.clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  const handleFeedScroll = (e: React.UIEvent<HTMLDivElement>) => {
    if (!compactOnScroll || !floatingBar) {
      if (compact) setCompact(false);
      return;
    }
    const st = e.currentTarget.scrollTop;
    const dy = st - lastScrollTopRef.current;
    lastScrollTopRef.current = st;

    if ((dy > 0 && scrollAccumRef.current < 0) || (dy < 0 && scrollAccumRef.current > 0)) {
      scrollAccumRef.current = 0;
    }
    scrollAccumRef.current += dy;

    if (scrollAccumRef.current > compactTrigger && st > 16) {
      setCompact(true);
    } else if (scrollAccumRef.current < -12 || st <= 8) {
      setCompact(false);
    }
  };

  const handleBarPointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!barRef.current) return;
    setBarPressed(true);
    startXRef.current = e.clientX;
    dragActiveRef.current = false;

    const rect = barRef.current.getBoundingClientRect();
    const relX = (e.clientX - rect.left) / rect.width;
    const hoveredIdx = Math.min(TABS.length - 1, Math.max(0, Math.floor(relX * TABS.length)));

    clearLongPress();
    if (TABS[hoveredIdx].id === 'search_tab') {
      longPressTimerRef.current = window.setTimeout(() => {
        setBarPressed(false);
        dragActiveRef.current = false;
        setDragTabPos(null);
        setInAppMenuOpen(true);
        showToast('Opened in-app liquid glass menu');
      }, 420);
    }

    if (pillDrag) {
      e.currentTarget.setPointerCapture(e.pointerId);
    }
  };

  const handleBarPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!barPressed || !barRef.current) return;
    if (Math.abs(e.clientX - startXRef.current) > 8) {
      clearLongPress();
      if (pillDrag) {
        dragActiveRef.current = true;
      }
    }
    if (dragActiveRef.current) {
      const rect = barRef.current.getBoundingClientRect();
      const rawPos = ((e.clientX - rect.left) / rect.width) * TABS.length - 0.5;
      const clamped = Math.max(-0.25, Math.min(TABS.length - 0.75, rawPos));
      setDragTabPos(clamped);
    }
  };

  const handleBarPointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    clearLongPress();
    if (barRef.current && dragActiveRef.current && dragTabPos !== null) {
      const targetIdx = Math.min(TABS.length - 1, Math.max(0, Math.round(dragTabPos)));
      setActiveTabIndex(targetIdx);
      setCompact(false);
    } else if (barRef.current && barPressed) {
      const rect = barRef.current.getBoundingClientRect();
      const relX = (e.clientX - rect.left) / rect.width;
      const idx = Math.min(TABS.length - 1, Math.max(0, Math.floor(relX * TABS.length)));
      setActiveTabIndex(idx);
      setCompact(false);
    }
    setBarPressed(false);
    dragActiveRef.current = false;
    setDragTabPos(null);
  };

  const pillIndex = dragTabPos !== null ? dragTabPos : activeTabIndex;
  const pillMoving = dragTabPos !== null;
  const currentScale =
    (compact && floatingBar ? compactScale : 1) * (barPressed ? 1 + pressScale : 1);

  const bgBase = lightTheme ? 'bg-white text-[#111315]' : 'bg-[#0B0C0E] text-white';
  const subtleBorder = lightTheme ? 'border-neutral-200' : 'border-white/10';
  const mutedText = lightTheme ? 'text-neutral-500' : 'text-neutral-400';

  const capsuleTintColor = lightTheme
    ? `rgba(255, 255, 255, ${tintAlpha})`
    : `rgba(16, 18, 22, ${tintAlpha})`;

  const pillFillColor = lightTheme
    ? `rgba(17, 19, 21, ${pillTint})`
    : `rgba(255, 255, 255, ${pillTint})`;

  const modalSurfaceColor = lightTheme
    ? `rgba(255, 255, 255, ${menuTint})`
    : `rgba(18, 20, 24, ${menuTint})`;

  const inAppItems = SETTINGS_CATALOG.filter((s) => s.section === inAppSection);

  return (
    <div className="flex flex-col items-center">
      {/* Compact simulator controls */}
      <div className="w-full max-w-[390px] flex items-center justify-between gap-3 mb-3 px-1">
        <div className="inline-flex items-center p-1 bg-neutral-200/80 rounded-lg">
          <button
            type="button"
            onClick={() => onThemeChange(false)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
              !lightTheme
                ? 'bg-white text-neutral-900 shadow-sm'
                : 'text-neutral-600 hover:text-neutral-900'
            }`}
          >
            Dark feed
          </button>
          <button
            type="button"
            onClick={() => onThemeChange(true)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
              lightTheme
                ? 'bg-white text-neutral-900 shadow-sm'
                : 'text-neutral-600 hover:text-neutral-900'
            }`}
          >
            Light feed
          </button>
        </div>

        <button
          type="button"
          onClick={() => setInAppMenuOpen((v) => !v)}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-neutral-700 bg-white border border-neutral-200 rounded-lg hover:bg-neutral-50 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          title="Simulate long-pressing Explore inside Instagram"
        >
          <SlidersHorizontal className="w-3.5 h-3.5 text-[#E1306C]" />
          {inAppMenuOpen ? 'Close in-app menu' : 'Open in-app menu'}
        </button>
      </div>

      {/* Simulated phone viewport */}
      <div
        className={`relative w-full max-w-[390px] h-[680px] rounded-[38px] border-[6px] border-neutral-900 overflow-hidden shadow-xl select-none ${bgBase}`}
      >
        {/* Top Instagram-style header */}
        <div
          className={`relative z-10 flex items-center justify-between px-5 pt-4 pb-3 border-b ${subtleBorder} ${
            lightTheme ? 'bg-white/95' : 'bg-[#0B0C0E]/95'
          }`}
        >
          <span className="font-display font-bold text-base tracking-tight">
            {TABS[activeTabIndex].label === 'Home' ? 'Instagram' : TABS[activeTabIndex].label}
          </span>
          <div className="flex items-center gap-3 text-xs">
            <span className={`${mutedText} tabular-nums`}>
              {compact && floatingBar ? 'Compact' : 'Expanded'}
            </span>
          </div>
        </div>

        {/* Scrollable content under the floating glass bar */}
        <div
          onScroll={handleFeedScroll}
          className="h-[calc(100%-52px)] overflow-y-auto pb-28 scroll-smooth"
        >
          {activeTabIndex === 1 ? (
            <div className="relative h-[580px] bg-black overflow-hidden">
              <img
                src="/media/preview_post_2.jpg"
                alt="Reels preview"
                className="w-full h-full object-cover"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-black/75 via-transparent to-black/20" />
              <div
                className="absolute left-4 right-4 text-white transition-all duration-200"
                style={{
                  bottom: values.reels_lift_ui ? `${capsuleHeight + 34}px` : '22px',
                }}
              >
                <div className="flex items-center gap-2 mb-1.5">
                  <img
                    src="/media/preview_avatar.jpg"
                    alt={PREVIEW_CREATOR}
                    className="w-7 h-7 rounded-full object-cover"
                  />
                  <span className="text-sm font-semibold">@{PREVIEW_CREATOR}</span>
                </div>
                <p className="text-xs text-white/85">
                  Reels controls automatically lift above the floating capsule.
                </p>
              </div>
            </div>
          ) : (
            <div className="divide-y divide-neutral-200/15">
              {PREVIEW_POSTS.map((post) => {
                const liked = Boolean(likedIds[post.id]);
                return (
                  <article
                    key={post.id}
                    className="pb-4"
                    onContextMenu={(e) => {
                      if (!contextMenuGlass) return;
                      e.preventDefault();
                      setPeekPost(post);
                    }}
                  >
                    <div className="flex items-center justify-between px-4 py-2.5">
                      <div className="flex items-center gap-2.5">
                        <img
                          src="/media/preview_avatar.jpg"
                          alt={PREVIEW_CREATOR}
                          className="w-8 h-8 rounded-full object-cover"
                        />
                        <div className="leading-tight">
                          <div className="text-xs font-semibold">@{PREVIEW_CREATOR}</div>
                          <div className={`text-[11px] ${mutedText}`}>{post.location}</div>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => contextMenuGlass && setPeekPost(post)}
                        className={`p-1.5 rounded-full hover:bg-neutral-500/10 cursor-pointer ${mutedText}`}
                        aria-label="Open glass context menu preview"
                        title="Preview floating glass context menu"
                      >
                        <MoreHorizontal className="w-4 h-4" />
                      </button>
                    </div>

                    <div
                      className="relative aspect-[4/3] w-full overflow-hidden bg-neutral-900 cursor-pointer"
                      onDoubleClick={() =>
                        setLikedIds((prev) => ({ ...prev, [post.id]: true }))
                      }
                    >
                      <img
                        src={post.image}
                        alt={post.caption}
                        className="w-full h-full object-cover"
                      />
                    </div>

                    <div className="px-4 pt-2.5">
                      <div className="flex items-center justify-between mb-1.5">
                        <div className="flex items-center gap-4">
                          <button
                            type="button"
                            onClick={() =>
                              setLikedIds((prev) => ({ ...prev, [post.id]: !prev[post.id] }))
                            }
                            className="cursor-pointer transition-transform active:scale-90"
                            aria-label="Like post"
                          >
                            <Heart
                              className={`w-5 h-5 ${
                                liked ? 'fill-[#E1306C] text-[#E1306C]' : ''
                              }`}
                            />
                          </button>
                          <MessageCircle className="w-5 h-5" />
                          <Send className="w-5 h-5" />
                        </div>
                        <Bookmark className="w-5 h-5" />
                      </div>
                      <div className="text-xs font-semibold tabular-nums mb-0.5">
                        {post.likes + (liked ? 1 : 0)} likes
                      </div>
                      <p className="text-xs">
                        <span className="font-semibold mr-1.5">@{PREVIEW_CREATOR}</span>
                        <span className={mutedText}>{post.caption}</span>
                      </p>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>

        {/* Floating Liquid Glass Capsule Bar */}
        <div
          className="absolute left-0 right-0 bottom-0 z-20 flex justify-center pointer-events-none"
          style={{
            paddingBottom: floatingBar ? '16px' : '0px',
            paddingLeft: floatingBar ? `${capsuleMargin}px` : '0px',
            paddingRight: floatingBar ? `${capsuleMargin}px` : '0px',
          }}
        >
          <div
            ref={barRef}
            onPointerDown={handleBarPointerDown}
            onPointerMove={handleBarPointerMove}
            onPointerUp={handleBarPointerUp}
            onPointerCancel={handleBarPointerUp}
            onContextMenu={(e) => {
              e.preventDefault();
              setInAppMenuOpen(true);
            }}
            className="relative w-full pointer-events-auto cursor-grab active:cursor-grabbing touch-none transition-transform duration-200"
            style={{
              height: `${floatingBar ? capsuleHeight : 52}px`,
              borderRadius: floatingBar ? '999px' : '0px',
              transform: `scale(${currentScale}) translateY(${compact && floatingBar ? 3 : 0}px)`,
              backgroundColor: floatingBar
                ? capsuleTintColor
                : lightTheme
                ? '#FFFFFF'
                : '#0B0C0E',
              backdropFilter: floatingBar
                ? `blur(${capsuleBlur}px) saturate(${capsuleSat})`
                : undefined,
              WebkitBackdropFilter: floatingBar
                ? `blur(${capsuleBlur}px) saturate(${capsuleSat})`
                : undefined,
              boxShadow: floatingBar
                ? `inset 0 0 0 1px rgba(255,255,255,${edgeAlpha}), inset 0 1px 0 rgba(255,255,255,${
                    rimAlpha * 0.45
                  }), 0 10px 28px rgba(0,0,0,${lightTheme ? 0.14 : 0.45})${
                    chromatic
                      ? ', -1px 0 0 rgba(255, 65, 108, 0.18), 1px 0 0 rgba(56, 189, 248, 0.18)'
                      : ''
                  }`
                : `0 -1px 0 rgba(128,128,128,0.2)`,
            }}
          >
            {/* Selection Pill */}
            <div
              className="absolute pointer-events-none transition-all duration-200 ease-out"
              style={{
                left: `calc(${(pillIndex / TABS.length) * 100}% + ${pillInsetH}px)`,
                width: `calc(${100 / TABS.length}% - ${pillInsetH * 2}px)`,
                top: `${Math.max(2, pillInsetV - (pillMoving ? pillLift * 0.4 : 0))}px`,
                bottom: `${Math.max(2, pillInsetV - (pillMoving ? pillLift * 0.4 : 0))}px`,
                borderRadius: '999px',
                backgroundColor: pillFillColor,
                boxShadow: pillMoving
                  ? `inset 0 0 0 1px rgba(255,255,255,${rimAlpha * 0.5})`
                  : undefined,
              }}
            />

            {/* 5 Instagram Tabs */}
            <div className="relative z-10 grid grid-cols-5 h-full items-center">
              {TABS.map((tab, idx) => {
                const IconComp = tab.icon;
                const active = idx === activeTabIndex;
                return (
                  <div
                    key={tab.id}
                    className="flex flex-col items-center justify-center h-full"
                    title={
                      tab.id === 'search_tab'
                        ? 'Long-press or right-click Explore to open the in-app menu'
                        : tab.label
                    }
                  >
                    <IconComp
                      className={`w-5 h-5 transition-transform duration-150 ${
                        active ? 'scale-105' : 'opacity-65'
                      }`}
                    />
                  </div>
                );
              })}
            </div>
          </div>
        </div>

        {/* Floating Context Menu & Peek Card Overlay */}
        {peekPost && (
          <div
            className="absolute inset-0 z-30 flex flex-col items-center justify-center px-6"
            style={{
              backgroundColor: `rgba(0,0,0,${menuDim})`,
              backdropFilter: `blur(${Number(values.menu_backdrop_blur ?? 4)}px)`,
            }}
            onClick={() => setPeekPost(null)}
          >
            <div
              className="w-full max-w-[270px] overflow-hidden rounded-2xl shadow-2xl mb-3 transition-transform"
              style={{ transform: `scale(${peekScale})` }}
              onClick={(e) => e.stopPropagation()}
            >
              <img
                src={peekPost.image}
                alt={peekPost.caption}
                className="w-full aspect-[4/3] object-cover"
              />
            </div>

            <div
              className="w-full max-w-[240px] overflow-hidden"
              style={{
                borderRadius: `${menuRadius}px`,
                backgroundColor: modalSurfaceColor,
                backdropFilter: `blur(${menuBlur}px) saturate(1.75)`,
                WebkitBackdropFilter: `blur(${menuBlur}px) saturate(1.75)`,
                boxShadow: `${
                  lightTheme
                    ? `inset 0 0 0 1px rgba(0,0,0,0.08), inset 0 1px 0 rgba(255,255,255,${Math.min(
                        0.95,
                        menuRim * 0.9,
                      )}), 0 16px 36px rgba(0,0,0,0.22)`
                    : `inset 0 0 0 1px rgba(255,255,255,${menuRim * 0.45}), inset 0 1px 0 rgba(255,255,255,${
                        menuRim * 0.65
                      }), 0 18px 40px rgba(0,0,0,0.48)`
                }${
                  chromatic
                    ? ', -1px 0 0 rgba(255, 65, 108, 0.2), 1px 0 0 rgba(56, 189, 248, 0.2)'
                    : ''
                }`,
              }}
              onClick={(e) => e.stopPropagation()}
            >
              {[
                { label: 'Like post', icon: Heart },
                { label: 'Share', icon: Share2 },
                { label: 'Save to collection', icon: Bookmark },
              ].map((item, i) => (
                <button
                  key={item.label}
                  type="button"
                  onClick={() => {
                    setPeekPost(null);
                    showToast(item.label);
                  }}
                  className={`w-full flex items-center justify-between px-4 py-3 text-xs font-medium cursor-pointer transition-colors ${
                    lightTheme ? 'hover:bg-black/5' : 'hover:bg-white/10'
                  } ${
                    i > 0
                      ? lightTheme
                        ? 'border-t border-black/10'
                        : 'border-t border-white/10'
                      : ''
                  }`}
                >
                  <span>{item.label}</span>
                  <item.icon className="w-3.5 h-3.5 opacity-80" />
                </button>
              ))}
            </div>
          </div>
        )}

        {/* In-App Liquid Glass Menu Overlay (mirrors InAppSettingsOverlay.kt) */}
        {inAppMenuOpen && (
          <div
            className="absolute inset-0 z-40 flex items-center justify-center p-4 bg-black/50"
            onClick={() => setInAppMenuOpen(false)}
          >
            <div
              className="w-full max-h-[82%] flex flex-col overflow-hidden"
              style={{
                borderRadius: `${menuRadius}px`,
                backgroundColor: modalSurfaceColor,
                backdropFilter: `blur(${menuBlur}px) saturate(1.75)`,
                WebkitBackdropFilter: `blur(${menuBlur}px) saturate(1.75)`,
                boxShadow: lightTheme
                  ? `inset 0 0 0 1px rgba(0,0,0,0.08), inset 0 1px 0 rgba(255,255,255,${Math.min(
                      0.95,
                      menuRim * 0.9,
                    )}), 0 18px 40px rgba(0,0,0,0.25)`
                  : `inset 0 0 0 1px rgba(255,255,255,${menuRim * 0.42}), 0 20px 44px rgba(0,0,0,0.5)`,
              }}
              onClick={(e) => e.stopPropagation()}
            >
              <div className="flex items-center justify-between px-4 pt-4 pb-2.5">
                <div>
                  <div className="font-display font-bold text-sm">InstaGlass</div>
                  <div className={`text-[11px] ${mutedText}`}>
                    In-app menu · Long-press Explore
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setInAppMenuOpen(false)}
                  className={`w-7 h-7 rounded-full flex items-center justify-center cursor-pointer ${
                    lightTheme
                      ? 'bg-black/10 hover:bg-black/15'
                      : 'bg-white/15 hover:bg-white/25'
                  }`}
                  aria-label="Close in-app menu"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>

              <div className="flex items-center gap-1.5 px-4 pb-2.5 overflow-x-auto">
                {SECTIONS.map((sec) => {
                  const active = sec.id === inAppSection;
                  return (
                    <button
                      key={sec.id}
                      type="button"
                      onClick={() => setInAppSection(sec.id)}
                      className={`px-2.5 py-1 text-[11px] font-semibold rounded-full whitespace-nowrap shrink-0 cursor-pointer transition-colors ${
                        active
                          ? 'bg-[#E1306C] text-white'
                          : lightTheme
                          ? 'bg-black/10 text-neutral-800'
                          : 'bg-white/10 text-neutral-200'
                      }`}
                    >
                      {sec.title}
                    </button>
                  );
                })}
              </div>

              <div className={`border-t ${subtleBorder} flex-1 overflow-y-auto px-4 py-2 space-y-3`}>
                {inAppItems.map((setting) =>
                  setting.type === 'bool' ? (
                    <label
                      key={setting.key}
                      className="flex items-center justify-between gap-3 py-1 cursor-pointer"
                    >
                      <div>
                        <div className="text-xs font-medium">{setting.title}</div>
                        {setting.summary && (
                          <div className={`text-[10.5px] ${mutedText}`}>{setting.summary}</div>
                        )}
                      </div>
                      <input
                        type="checkbox"
                        checked={Boolean(values[setting.key])}
                        onChange={(e) => onChange(setting.key, e.target.checked)}
                        className="accent-[#E1306C] w-4 h-4 shrink-0 cursor-pointer"
                      />
                    </label>
                  ) : (
                    <div key={setting.key} className="py-1">
                      <div className="flex items-center justify-between text-xs mb-1">
                        <span className="font-medium">{setting.title}</span>
                        <span className="font-mono text-[11px] text-[#E1306C] tabular-nums">
                          {formatSettingValue(Number(values[setting.key]), setting.unit)}
                        </span>
                      </div>
                      <input
                        type="range"
                        min={setting.min}
                        max={setting.max}
                        step={(setting.max - setting.min) / 200}
                        value={Number(values[setting.key])}
                        onChange={(e) => onChange(setting.key, parseFloat(e.target.value))}
                        className="w-full glass-slider bg-neutral-400/40"
                      />
                    </div>
                  )
                )}
              </div>

              <div
                className={`border-t ${subtleBorder} flex items-center justify-between px-4 py-2.5`}
              >
                <button
                  type="button"
                  onClick={() => {
                    onResetAll();
                    showToast('Defaults restored');
                  }}
                  className="inline-flex items-center gap-1 text-[11px] font-semibold text-red-400 hover:text-red-300 cursor-pointer"
                >
                  <RotateCcw className="w-3 h-3" />
                  Reset defaults
                </button>
                <button
                  type="button"
                  onClick={() => setInAppMenuOpen(false)}
                  className="px-3.5 py-1 text-xs font-semibold rounded-full bg-[#E1306C] text-white cursor-pointer"
                >
                  Done
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Transient status toast inside simulator */}
        {toastMsg && (
          <div className="absolute top-16 left-1/2 -translate-x-1/2 z-50 px-3 py-1.5 rounded-lg bg-neutral-900/90 text-white text-xs shadow-lg whitespace-nowrap">
            {toastMsg}
          </div>
        )}
      </div>

      <p className="mt-3 text-xs text-neutral-500 text-center max-w-[360px]">
        Scroll the feed to shrink the capsule, drag across the bar to switch tabs, or long-press Explore to open the in-app menu.
      </p>
    </div>
  );
};

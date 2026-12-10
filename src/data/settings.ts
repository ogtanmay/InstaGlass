export type SectionId =
  | 'FEATURES'
  | 'CAPSULE'
  | 'PILL'
  | 'TOUCH'
  | 'SCROLL'
  | 'TABLET'
  | 'MENUS';

export interface SectionInfo {
  id: SectionId;
  title: string;
  description: string;
}

export const SECTIONS: SectionInfo[] = [
  { id: 'FEATURES', title: 'Features', description: 'Turn each effect on or off' },
  { id: 'CAPSULE', title: 'Capsule', description: 'Size, blur, tint and lens of the glass' },
  { id: 'PILL', title: 'Pill', description: 'The selection pill and how it moves' },
  { id: 'TOUCH', title: 'Touch', description: 'Press, glow and stretch' },
  { id: 'SCROLL', title: 'Scrolling', description: 'Shrinking while you scroll' },
  { id: 'TABLET', title: 'Tablet', description: 'The side rail on tablets' },
  { id: 'MENUS', title: 'Menus & Modals', description: 'Peek cards, context menus and glass modals' },
];

export type SettingUnit = 'dp' | '%' | '×' | '';

export interface BoolSetting {
  type: 'bool';
  key: string;
  title: string;
  section: SectionId;
  summary?: string;
  needsRestart?: boolean;
  defaultValue: boolean;
}

export interface NumberSetting {
  type: 'number';
  key: string;
  title: string;
  section: SectionId;
  summary?: string;
  needsRestart?: boolean;
  defaultValue: number;
  min: number;
  max: number;
  unit: SettingUnit;
}

export type SettingDef = BoolSetting | NumberSetting;

export const SETTINGS_CATALOG: SettingDef[] = [
  // Features
  {
    type: 'bool',
    key: 'floating_bar',
    title: 'Floating bar',
    section: 'FEATURES',
    summary: 'Content scrolls underneath a glass capsule.',
    needsRestart: true,
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'pill_drag',
    title: 'Drag the pill',
    section: 'FEATURES',
    summary: 'Slide your finger along the bar to switch tabs.',
    needsRestart: true,
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'compact_on_scroll',
    title: 'Shrink on scroll',
    section: 'FEATURES',
    summary: 'The bar shrinks when scrolling down and comes back when scrolling up.',
    needsRestart: true,
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'reels_lift_ui',
    title: 'Reels: buttons above the capsule',
    section: 'FEATURES',
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'reels_fill_video',
    title: 'Full-screen Reels',
    section: 'FEATURES',
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'pill_off_thread',
    title: 'Pill on its own thread',
    section: 'FEATURES',
    summary: 'Keeps moving while Instagram is busy opening a tab.',
    needsRestart: true,
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'press_release_rt',
    title: 'Bounce on the RenderThread',
    section: 'FEATURES',
    summary: 'The bar springs back even while Instagram is busy.',
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'rail_glass',
    title: 'Glass side rail',
    section: 'FEATURES',
    summary: 'Tablets and wide windows.',
    needsRestart: true,
    defaultValue: true,
  },

  // Capsule
  {
    type: 'bool',
    key: 'chromatic_aberration',
    title: 'Chromatic aberration',
    section: 'CAPSULE',
    summary: 'Splits colors slightly at the edge of the lens.',
    defaultValue: true,
  },
  {
    type: 'number',
    key: 'capsule_height',
    title: 'Height',
    section: 'CAPSULE',
    needsRestart: true,
    defaultValue: 54,
    min: 40,
    max: 72,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'capsule_margin',
    title: 'Side margin',
    section: 'CAPSULE',
    defaultValue: 21,
    min: 0,
    max: 48,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'capsule_blur',
    title: 'Blur',
    section: 'CAPSULE',
    defaultValue: 8,
    min: 0,
    max: 24,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'capsule_saturation',
    title: 'Saturation',
    section: 'CAPSULE',
    defaultValue: 1.5,
    min: 0,
    max: 2.5,
    unit: '×',
  },
  {
    type: 'number',
    key: 'capsule_lens_height',
    title: 'Lens width',
    section: 'CAPSULE',
    summary: 'How much of the edge bends light.',
    defaultValue: 18,
    min: 0,
    max: 48,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'capsule_lens_amount',
    title: 'Lens strength',
    section: 'CAPSULE',
    defaultValue: 16,
    min: 0,
    max: 48,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'capsule_tint',
    title: 'Tint (dark theme)',
    section: 'CAPSULE',
    defaultValue: 0.4,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'capsule_tint_light',
    title: 'Tint (light theme)',
    section: 'CAPSULE',
    defaultValue: 0.65,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'capsule_edge',
    title: 'Outline',
    section: 'CAPSULE',
    defaultValue: 0.12,
    min: 0,
    max: 0.5,
    unit: '%',
  },
  {
    type: 'number',
    key: 'rim_alpha',
    title: 'Rim highlight',
    section: 'CAPSULE',
    defaultValue: 0.5,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'video_blur',
    title: 'Blur over videos',
    section: 'CAPSULE',
    summary: '0 = off.',
    defaultValue: 16,
    min: 0,
    max: 40,
    unit: 'dp',
  },

  // Pill
  {
    type: 'number',
    key: 'pill_tint',
    title: 'Fill (dark theme)',
    section: 'PILL',
    defaultValue: 0.16,
    min: 0,
    max: 0.5,
    unit: '%',
  },
  {
    type: 'number',
    key: 'pill_tint_light',
    title: 'Fill (light theme)',
    section: 'PILL',
    defaultValue: 0.1,
    min: 0,
    max: 0.5,
    unit: '%',
  },
  {
    type: 'number',
    key: 'pill_inset_h',
    title: 'Side inset',
    section: 'PILL',
    defaultValue: 4,
    min: 0,
    max: 16,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'pill_inset_v',
    title: 'Top and bottom inset',
    section: 'PILL',
    defaultValue: 4,
    min: 0,
    max: 16,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'pill_lift',
    title: 'Growth while moving',
    section: 'PILL',
    defaultValue: 6,
    min: 0,
    max: 16,
    unit: 'dp',
  },

  // Touch
  {
    type: 'number',
    key: 'press_scale',
    title: 'Grow on press',
    section: 'TOUCH',
    defaultValue: 0.02,
    min: 0,
    max: 0.08,
    unit: '%',
  },
  {
    type: 'number',
    key: 'press_glow',
    title: 'Glow under finger',
    section: 'TOUCH',
    defaultValue: 0.25,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'press_glow_radius',
    title: 'Glow size',
    section: 'TOUCH',
    defaultValue: 64,
    min: 16,
    max: 160,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'press_stretch',
    title: 'Stretch while dragging',
    section: 'TOUCH',
    defaultValue: 0.015,
    min: 0,
    max: 0.05,
    unit: '%',
  },

  // Scroll
  {
    type: 'number',
    key: 'compact_scale',
    title: 'Shrunk size',
    section: 'SCROLL',
    defaultValue: 0.86,
    min: 0.6,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'compact_trigger',
    title: 'Scroll distance to shrink',
    section: 'SCROLL',
    defaultValue: 24,
    min: 4,
    max: 96,
    unit: 'dp',
  },

  // Tablet
  {
    type: 'number',
    key: 'rail_margin',
    title: 'Rail capsule margin',
    section: 'TABLET',
    defaultValue: 6,
    min: 0,
    max: 24,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'rail_pill_inset',
    title: 'Rail pill inset',
    section: 'TABLET',
    defaultValue: 10,
    min: 0,
    max: 24,
    unit: 'dp',
  },

  // Menus & Modals
  {
    type: 'bool',
    key: 'context_menu_glass',
    title: 'Floating context menus',
    section: 'MENUS',
    summary: 'Long-press posts or grid items for an iOS-style peek card and glass menu.',
    needsRestart: true,
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'modal_glass',
    title: 'Translucent modals & sheets',
    section: 'MENUS',
    summary: 'Dialogs, pop-up menus and bottom sheets use liquid glass.',
    defaultValue: true,
  },
  {
    type: 'bool',
    key: 'menu_drag_select',
    title: 'Drag to select',
    section: 'MENUS',
    summary: 'Slide your finger straight into the menu and release to pick an action.',
    defaultValue: true,
  },
  {
    type: 'number',
    key: 'menu_blur',
    title: 'Glass blur',
    section: 'MENUS',
    defaultValue: 10,
    min: 0,
    max: 32,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'menu_backdrop_blur',
    title: 'Backdrop blur',
    section: 'MENUS',
    summary: 'Blur behind the peek card when a context menu opens.',
    defaultValue: 4,
    min: 0,
    max: 32,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'menu_backdrop_dim',
    title: 'Backdrop dim',
    section: 'MENUS',
    defaultValue: 0.32,
    min: 0,
    max: 0.8,
    unit: '%',
  },
  {
    type: 'number',
    key: 'menu_tint',
    title: 'Tint (dark theme)',
    section: 'MENUS',
    defaultValue: 0.28,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'menu_tint_light',
    title: 'Tint (light theme)',
    section: 'MENUS',
    defaultValue: 0.24,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'menu_corner_radius',
    title: 'Corner radius',
    section: 'MENUS',
    defaultValue: 24,
    min: 8,
    max: 32,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'menu_rim_alpha',
    title: 'Specular border',
    section: 'MENUS',
    defaultValue: 0.72,
    min: 0,
    max: 1,
    unit: '%',
  },
  {
    type: 'number',
    key: 'menu_lens_amount',
    title: 'Lens strength',
    section: 'MENUS',
    defaultValue: 18,
    min: 0,
    max: 24,
    unit: 'dp',
  },
  {
    type: 'number',
    key: 'peek_card_scale',
    title: 'Peek card scale',
    section: 'MENUS',
    defaultValue: 1.03,
    min: 1.0,
    max: 1.1,
    unit: '×',
  },
];

export type GlassValues = Record<string, boolean | number>;

export function getDefaultValues(): GlassValues {
  const out: GlassValues = {};
  for (const item of SETTINGS_CATALOG) {
    out[item.key] = item.defaultValue;
  }
  return out;
}

export function formatSettingValue(value: number, unit: SettingUnit): string {
  switch (unit) {
    case '%':
      return `${Math.round(value * 100)} %`;
    case 'dp':
      return Math.abs(value % 1) < 0.05 ? `${Math.round(value)} dp` : `${value.toFixed(1)} dp`;
    case '×':
      return `${value.toFixed(2)}×`;
    default:
      return value.toFixed(2);
  }
}

export interface PreviewPost {
  id: number;
  image: string;
  caption: string;
  likes: number;
  location: string;
}

export const PREVIEW_CREATOR = 'mha.mahamek';

export const PREVIEW_POSTS: PreviewPost[] = [
  {
    id: 0,
    image: '/media/preview_post_0.jpg',
    caption: 'Warm light through the courtyard arches.',
    likes: 418,
    location: 'Cairo',
  },
  {
    id: 1,
    image: '/media/preview_post_1.jpg',
    caption: 'Afternoon shadows and stone textures.',
    likes: 329,
    location: 'Alexandria',
  },
  {
    id: 2,
    image: '/media/preview_post_2.jpg',
    caption: 'Golden hour over the waterfront.',
    likes: 512,
    location: 'Giza',
  },
  {
    id: 3,
    image: '/media/preview_post_3.jpg',
    caption: 'Quiet corners just before sunset.',
    likes: 284,
    location: 'Luxor',
  },
];

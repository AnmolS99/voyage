// Builds one store-screenshot set in Figma: a Section holding one frame per
// scene, each with its eyebrow, headline, subline and an empty "screen" slot
// that upload_assets fills with the captured app screen afterwards.
//
// Run through use_figma with CONFIG prepended (see SKILL.md, step 3):
//   const CONFIG = { version, set, scenes, shotAspect };
// It is self-contained Plugin API code: top-level await, returns node IDs.

// Voyage design-system tokens (https://claude.ai/artifact/3jrQLK8zhLqB26NEFQUFYm,
// project/tokens.json). Restated here only because Figma can't read the system;
// keep in step with it.
const T = {
  light: { bgTop: '#faf5ed', bgBottom: '#f2e8de', text: '#33261a', text2: '#66594c' },
  dark: { bgTop: '#262633', bgBottom: '#1a1a1f', text: '#ffffff', text2: '#b2b2bf' },
  ocean: '#2f86a6', accent: '#d98c59', accentLabel: '#33261a',
  track: { light: '#e6e0d9', dark: '#40404c' },
};
// The iPhone bezel the old set used (an image already in this file), and where
// it sits relative to the screen it frames.
const IPHONE_BEZEL = { hash: '85a8d4cb5dd8334894f69f8c4156fea900e1fc9a', x: -0.0597, y: -0.02632, w: 1.1194, h: 1.05264, radius: 0.0656 };

const rgb = (hex) => ({ r: parseInt(hex.slice(1, 3), 16) / 255, g: parseInt(hex.slice(3, 5), 16) / 255, b: parseInt(hex.slice(5, 7), 16) / 255 });
const solid = (hex, opacity = 1) => ({ type: 'SOLID', color: rgb(hex), opacity });
const vGradient = (top, bottom) => ({
  type: 'GRADIENT_LINEAR', gradientTransform: [[0, 1, 0], [-1, 0, 1]],
  gradientStops: [{ position: 0, color: { ...rgb(top), a: 1 } }, { position: 1, color: { ...rgb(bottom), a: 1 } }],
});

const FONTS = {
  display: { family: 'Newsreader', style: 'Medium' },
  text: { family: 'Schibsted Grotesk', style: 'Regular' },
  label: { family: 'Schibsted Grotesk', style: 'SemiBold' },
};
await Promise.all(Object.values(FONTS).map((f) => figma.loadFontAsync(f)));

const { version, set, scenes, shotAspect } = CONFIG;
const W = set.width, H = set.height;
const isTablet = set.chrome !== 'iphone' && W / H > 0.6;
const GAP = Math.round(W * 0.08);

// Every version shares one page (the Starter plan allows 3 pages): each gets a
// Section titled with the version, a column right of the newest one, and its
// sets stack down that column in the order they are built.
const PAGE = 'Store screenshots', PAD = 400, COLUMN_GAP = 2000;
const page = figma.root.children.find((p) => p.name === PAGE);
if (!page) throw new Error(`No "${PAGE}" page`);
await figma.setCurrentPageAsync(page);
let column = page.children.find((n) => n.type === 'SECTION' && n.name === version);
if (!column) {
  const others = [...page.children];
  column = figma.createSection();
  column.name = version;
  page.appendChild(column);
  column.x = others.length ? Math.max(...others.map((n) => n.x + n.width)) + COLUMN_GAP : 0;
  column.y = 0;
}
const kids = [...column.children];
const originX = PAD;
const originY = kids.length ? Math.max(...kids.map((n) => n.y + n.height)) + 400 : PAD;

const section = figma.createSection();
section.name = set.label;
column.appendChild(section);

function placeSection(w, h) {
  section.resizeWithoutConstraints(w, h);
  section.x = originX; section.y = originY;
  const sets = column.children;
  column.resizeWithoutConstraints(
    Math.max(...sets.map((n) => n.x + n.width)) + PAD,
    Math.max(...sets.map((n) => n.y + n.height)) + PAD,
  );
}

function text(chars, font, size, color, { lineHeight, tracking = 0, width }) {
  const t = figma.createText();
  t.fontName = font;
  t.characters = chars;
  t.fontSize = size;
  t.fills = [solid(color)];
  t.textAlignHorizontal = 'CENTER';
  if (lineHeight) t.lineHeight = { unit: 'PERCENT', value: lineHeight * 100 };
  t.letterSpacing = { unit: 'PERCENT', value: tracking };
  if (width) { t.resize(width, t.height); t.textAutoResize = 'HEIGHT'; }
  return t;
}

// Deterministic star field for dark frames: the app's night-travel backdrop.
function stars(frame, seed) {
  let s = seed * 9301 + 49297;
  const rand = () => ((s = (s * 9301 + 49297) % 233280) / 233280);
  for (let i = 0; i < 70; i++) {
    const d = W * (0.002 + rand() * 0.004);
    const e = figma.createEllipse();
    e.resize(d, d);
    e.x = rand() * W; e.y = rand() * H * 0.75;
    e.fills = [solid('#ffffff', 0.25 + rand() * 0.55)];
    frame.appendChild(e);
  }
}

// A capture slot at (x, y, w, h) in the given chrome: the iPhone bezel image
// over it, a drawn iPad body under it, or a bare rounded screen for Play.
function addScreen(f, chrome, x, y, w, h, sceneId, frameTheme) {
  if (chrome === 'ipad') {
    const b = Math.round(w * 0.03);
    const body = figma.createRectangle();
    body.name = 'bezel';
    body.resize(w + 2 * b, h + 2 * b);
    body.x = x - b; body.y = y - b;
    body.cornerRadius = w * 0.045 + b;
    body.fills = [solid('#1c1c1e')];
    body.strokes = [solid('#3a3a3c')]; body.strokeWeight = Math.max(2, b * 0.12);
    body.effects = [shadow(w)];
    f.appendChild(body);
  }

  const screen = figma.createRectangle();
  screen.name = `screen:${sceneId}`;
  screen.resize(w, h);
  screen.x = x; screen.y = y;
  screen.cornerRadius = w * (chrome === 'iphone' ? IPHONE_BEZEL.radius : chrome === 'ipad' ? 0.045 : 0.06);
  screen.fills = [solid(T.track[frameTheme])];
  // Play discourages device frames: a rounded screen with the overlay shadow.
  if (chrome === 'android') screen.effects = [shadow(w)];
  f.appendChild(screen);

  if (chrome === 'iphone') {
    const bezel = figma.createRectangle();
    bezel.name = 'bezel';
    bezel.resize(w * IPHONE_BEZEL.w, h * IPHONE_BEZEL.h);
    bezel.x = x + IPHONE_BEZEL.x * w; bezel.y = y + IPHONE_BEZEL.y * h;
    bezel.fills = [{ type: 'IMAGE', imageHash: IPHONE_BEZEL.hash, scaleMode: 'FILL' }];
    f.appendChild(bezel);
  }
  return screen;
}

// Sized to the device, not the frame, so a phone casts the same shadow in a
// portrait screenshot and a 21:9 header.
function shadow(w) {
  return { type: 'DROP_SHADOW', color: { r: 0, g: 0, b: 0, a: 0.3 }, offset: { x: 0, y: w * 0.026 }, radius: w * 0.066, spread: 0, visible: true, blendMode: 'NORMAL' };
}

// The night backdrop every frame shares: wash, stars, and the ocean horizon.
function backdrop(f, frameTheme, seed, horizonY) {
  const theme = T[frameTheme];
  f.fills = [vGradient(theme.bgTop, theme.bgBottom)];
  if (frameTheme === 'dark') stars(f, seed);
  const horizon = figma.createEllipse();
  horizon.name = 'horizon';
  const D = Math.max(W, H) * 1.5;
  horizon.resize(D, D);
  horizon.x = (W - D) / 2; horizon.y = horizonY;
  horizon.fills = [solid(T.ocean, frameTheme === 'dark' ? 0.9 : 1)];
  f.appendChild(horizon);
}

function eyebrowPill(label, size) {
  const pill = figma.createAutoLayout('HORIZONTAL', { name: 'eyebrow', cornerRadius: 9999 });
  pill.paddingLeft = pill.paddingRight = Math.round(size * 0.88);
  pill.paddingTop = pill.paddingBottom = Math.round(size * 0.35);
  pill.fills = [solid(T.accent)];
  pill.appendChild(text(label, FONTS.label, size, T.accentLabel, { tracking: 2 }));
  return pill;
}

// App Store creative assets (product page header, search results): one frame
// with a row of iPhones, the middle one larger, rising from the bottom edge;
// key content stays central, where Apple's templates keep their safe area.
if (set.kind === 'creative') {
  const f = figma.createFrame();
  f.name = `${set.id}/01-${set.id.replace(/^ios-/, '')}`;
  f.resize(W, H);
  f.clipsContent = true;
  section.appendChild(f);
  backdrop(f, set.frame, 7, H * 0.62);

  let top = Math.round(H * 0.1);
  if (set.headline) {
    const copy = figma.createAutoLayout('VERTICAL', { name: 'copy', itemSpacing: Math.round(H * 0.025), counterAxisAlignItems: 'CENTER' });
    copy.fills = [];
    f.appendChild(copy);
    copy.appendChild(eyebrowPill(set.eyebrow, Math.round(H * 0.024)));
    copy.appendChild(text(set.headline, FONTS.display, Math.round(H * 0.07), T[set.frame].text, { lineHeight: 1.08, tracking: -1.5, width: Math.round(W * 0.6) }));
    copy.x = (W - copy.width) / 2; copy.y = Math.round(H * 0.07);
    top = copy.y + copy.height + Math.round(H * 0.06);
  }

  // Centre phone fills the space below the copy and runs off the bottom edge.
  const ch = (H - top) / (1 - 0.1), cw = ch / shotAspect;
  const side = 0.84, gap = cw * 0.2;
  const slots = [
    { x: W / 2 - cw / 2 - gap - cw * side, y: top + ch * 0.1, w: cw * side },
    { x: W / 2 - cw / 2, y: top, w: cw },
    { x: W / 2 + cw / 2 + gap, y: top + ch * 0.1, w: cw * side },
  ];
  const ids = set.shots.map((sceneId, i) => {
    const s = slots[i];
    return addScreen(f, 'iphone', s.x, s.y - IPHONE_BEZEL.y * s.w * shotAspect, s.w, s.w * shotAspect, sceneId, set.frame).id;
  });
  placeSection(W, H);
  return { pageId: page.id, versionId: column.id, sectionId: section.id, frameIds: [f.id], screenIds: ids, sceneIds: set.shots };
}

const frames = [], screens = [];
scenes.forEach((scene, i) => {
  const theme = T[scene.frame];
  const f = figma.createFrame();
  f.name = `${set.id}/${String(i + 1).padStart(2, '0')}-${scene.id}`;
  f.resize(W, H);
  f.clipsContent = true;
  section.appendChild(f);
  f.x = i * (W + GAP); f.y = 0;
  // A globe rising from the bottom edge: ocean is Voyage's identity colour #1.
  backdrop(f, scene.frame, i + 1, H * 0.70);

  // Copy block: accent pill eyebrow, Newsreader headline, Grotesk subline.
  const copy = figma.createAutoLayout('VERTICAL', { name: 'copy', itemSpacing: Math.round(W * 0.028), counterAxisAlignItems: 'CENTER' });
  copy.fills = [];
  f.appendChild(copy);
  const textW = Math.round(W * (isTablet ? 0.72 : 0.86));

  copy.appendChild(eyebrowPill(scene.eyebrow, Math.round(W * 0.034)));
  copy.appendChild(text(scene.headline, FONTS.display, Math.round(W * (isTablet ? 0.066 : 0.084)), theme.text, { lineHeight: 1.08, tracking: -1.5, width: textW }));
  copy.appendChild(text(scene.subline, FONTS.text, Math.round(W * (isTablet ? 0.03 : 0.038)), theme.text2, { lineHeight: 1.35, width: Math.round(textW * 0.92) }));
  copy.x = (W - copy.width) / 2;
  copy.y = Math.round(W * (isTablet ? 0.06 : 0.09));
  frames.push(f);
});

// Device: as wide as fits, running a little off the bottom edge, and at the
// same height in every frame — below the tallest copy block — so a one-line
// headline doesn't lift its device above its neighbours'.
const top = Math.max(...frames.map((f) => { const c = f.findOne((n) => n.name === 'copy'); return c.y + c.height; })) + Math.round(W * 0.06);
const bleed = 0.08;
const outer = set.chrome === 'iphone' ? { w: IPHONE_BEZEL.w, h: IPHONE_BEZEL.h } : { w: 1, h: 1 };
const sw = Math.min(W * (isTablet ? 0.78 : 0.76) / outer.w, (H - top) / (shotAspect * outer.h * (1 - bleed)));
const sh = sw * shotAspect;
const sx = (W - sw) / 2, sy = top + (set.chrome === 'iphone' ? -IPHONE_BEZEL.y * sh : 0);

frames.forEach((f, i) => screens.push(addScreen(f, set.chrome, sx, sy, sw, sh, scenes[i].id, scenes[i].frame).id));

placeSection(scenes.length * (W + GAP) - GAP, H);
return { pageId: page.id, versionId: column.id, sectionId: section.id, frameIds: frames.map((f) => f.id), screenIds: screens, sceneIds: scenes.map((s) => s.id) };

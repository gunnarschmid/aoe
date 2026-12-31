# Design System

> Theme, component usage, and visual standards. Reference this when building or reviewing UI.

---

## 1. Theme

- **Base theme:** Vaadin Aura
- **Custom CSS:** `src/main/resources/META-INF/resources/styles.css`
- **Look:** a starship's command console, **dark only** (`color-scheme: dark`). Deep-space navy
  behind everything with a still starfield and a faint nebula; the content sits on a solid console
  deck (the `.public-page-column`), so stars never show behind text. Console cyan marks actions,
  focus and selection; signal amber marks what needs the player's attention (orders due, warnings).
- **Theme tokens** (top of `styles.css`, on `html`); Aura computes everything else from them:

  | Token | Value | Role |
  |-------|-------|------|
  | `--aoe-void` | `#070c15` | Space: page background, the galaxy map canvas |
  | `--aoe-hull` | `#0d1522` | Console deck; `--aura-background-color-dark` |
  | `--aoe-console` | `#3ecfc7` | Console cyan; `--aura-accent-color-dark` |
  | `--aoe-signal` | `#f2a63b` | Signal amber; `--aura-orange` |
  | `--aoe-readout` | `#d6e3ee` | Main text; `--aura-neutral-dark` |

  `--aura-contrast-level: 1.5` and `--aura-base-radius: 2` (tighter, engineered corners).
- **Typefaces:** **Oxanium** (`--aoe-font-display`, self-hosted under `fonts/`, SIL OFL) for the
  brand, headings, dialog titles and readout numbers; Aura's Instrument Sans for running text.
- **Galaxy map:** the empire colours are the dark-surface steps of the validated categorical
  palette (all clear 3:1 on the deck), with dark ink for the planet numbers.

**Aura and Lumo are two different, incompatible design systems.** This project uses **Aura**. Do not use `--lumo-*` CSS variables — they belong to the Lumo theme and must not be mixed with Aura. Use `--aura-*` variables for Aura-specific properties (typography, shadows) and `--vaadin-*` variables for base properties shared across all themes (spacing, radius, colors).

**Always use Aura theme variables instead of hard-coded values** (e.g., `--aura-font-size-xs` through `--aura-font-size-xl` for font sizes). Do not use hardcoded `px`, `rem`, or `em` values when an Aura variable exists. This ensures consistency with the Vaadin Aura theme and allows global adjustments through theme customization.

---

## 2. Color Palette

Aura computes all color variations automatically from a small set of base properties. Override these instead of hard-coding hex values.

| Token | Default | Usage |
|-------|---------|-------|
| `--aura-accent-color-light` | Blue | Primary actions, focus rings, selection highlights (light mode) |
| `--aura-accent-color-dark` | Blue | Primary actions, focus rings, selection highlights (dark mode) |
| `--aura-neutral` / `-light` / `-dark` | Dark gray / off-white | Text, borders, default UI chrome |
| `--aura-red` | Red | Error states, destructive actions |
| `--aura-orange` | Orange | Warnings |
| `--aura-green` | Green | Success states, confirmations |
| `--aura-blue` | Blue | Informational, links |
| `--aura-yellow` | Yellow | Caution, highlights |
| `--aura-purple` | Purple | Decorative accents |

Derived read-only tokens (do not override directly):
- `--aura-accent-contrast-color` — high-contrast text on accent backgrounds
- `--aura-accent-text-color` — accent-derived text color with good contrast
- `--aura-accent-border-color` — border tinted with accent color
- `--aura-accent-surface` — surface tinted with accent color
- `--aura-red-text`, `--aura-green-text`, etc. — palette text variants with better contrast

Base style tokens (shared across all themes):
- `--vaadin-text-color` — main text color
- `--vaadin-text-color-secondary` — secondary/muted text
- `--vaadin-text-color-disabled` — disabled state text
- `--vaadin-border-color` — prominent borders (3:1 contrast)
- `--vaadin-border-color-secondary` — subtle, non-essential borders
- `--vaadin-background-color` — base content background
- `--vaadin-background-container` — buttons, toolbars, highlighted areas
- `--vaadin-background-container-strong` — more prominent container background

Use accent class names (e.g. `.aura-accent-purple`) on `<html>` or individual components to swap accent color contextually.

---

## 3. Typography

Aura uses the **Instrument Sans** web font by default (`--aura-font-family-instrument-sans`), falling back to the system font stack.

| Token | Purpose |
|-------|---------|
| `--aura-font-family` | App-wide font family (set on `<body>`) |
| `--aura-base-font-size` | Base size (unitless number, represents M size in px) |
| `--aura-font-size-xs` through `-xl` | Computed font sizes (rem, rounded to nearest px) |
| `--aura-base-line-height` | Base line height (unitless, relative to font size) |
| `--aura-line-height-xs` through `-xl` | Computed line heights (rem, rounded to nearest 2px) |
| `--aura-font-weight-regular` | Normal body text |
| `--aura-font-weight-medium` | Emphasis, subheadings |
| `--aura-font-weight-semibold` | Headings, strong emphasis |
| `--aura-font-smoothing` | Set to `auto` to disable grayscale anti-aliasing |

Use Aura font-size tokens (`--aura-font-size-s`, etc.) instead of hard-coded `px`/`rem` values.

---

## 4. Spacing & Layout

Aura computes gap and padding from `--aura-base-size` (unitless, range 12–24). Use the resulting base style tokens:

| Token | Purpose |
|-------|---------|
| `--vaadin-gap-xs` through `-xl` | Space between elements in flex/grid layouts |
| `--vaadin-padding-xs` through `-xl` | Internal padding for containers and content areas |
| `--vaadin-padding-inline-container` | Horizontal padding for single-line containers (buttons, inputs) |
| `--vaadin-padding-block-container` | Vertical padding for single-line containers |

**Border radius** (computed from `--aura-base-radius`, unitless, range 0–10):

| Token | Purpose |
|-------|---------|
| `--vaadin-radius-s` | Small controls (should not become circles) |
| `--vaadin-radius-m` | Default component radius |
| `--vaadin-radius-l` | Large containers, cards, dialogs |

**Shadows** (Aura-specific):

| Token | Purpose |
|-------|---------|
| `--aura-shadow-xs` | Subtle elevation — buttons, inputs, checkboxes |
| `--aura-shadow-s` | Slight elevation — primary buttons, selected controls, cards |
| `--aura-shadow-m` | Clear elevation — overlays, notifications, dialogs |

**Surface colors** for visual hierarchy (read-only, computed):
- `--aura-surface-color` — semi-transparent elevated background
- `--aura-surface-color-solid` — opaque version
- Control with `--aura-surface-level` (number, higher = more elevation) and `--aura-surface-opacity` (default 0.5)

**Layout approach:** Use Vaadin `VerticalLayout` / `HorizontalLayout` (Flow) or flexbox/grid with `--vaadin-gap-*` / `--vaadin-padding-*` tokens. No hard-coded spacing values.

---

## 5. Component Standards

> Preferred Vaadin components and usage patterns. List components actually used or planned.

| Component | When to Use | Notes |
|-----------|-------------|-------|
| [e.g., `Button`] | [Primary and secondary actions] | [Use primary variant for main CTA] |
| [e.g., `Grid`] | [Tabular data display] | [Always enable column sorting] |
| [e.g., `Notification`] | [User feedback] | [Use appropriate position and duration] |

---

## 6. Responsive Behavior

- **Mobile** (< 640px): Single column, stacked layouts, full-width cards
- **Tablet** (640–1024px): Two-column grid, side-by-side content
- **Desktop** (> 1024px): Multi-column grid, admin grid+form side by side


## 7. Icon

The app icon repeats the brand mark beside "Ashes of Empire" on every page: a console-cyan
(`#3ecfc7`) world in its ring on the hull tone (`#0d1522`), with a signal-amber (`#f2a63b`)
moon, the colour of "orders due". The rounded square keeps it readable on light and dark
browser tabs down to 16 px.

| File (`META-INF/resources`) | Use |
|------|-----|
| `favicon.ico` | 16, 32 and 48 px: Safari, and browsers that fetch it on their own |
| `icons/favicon.svg` | Browser tab in browsers with SVG icons, any size (the source of the others) |
| `icons/apple-touch-icon.png` | Home screens, 180 × 180, square (iOS rounds it) |

`Application.configurePage` links them, the ICO first with `sizes="32x32"` (Safari may not show
SVG icons and does not fall back from them), with `theme-color` set to the space tone (`#070c15`).
Safari keeps icons in a cache of its own per domain, ignoring the port: after a change on
`localhost`, empty `~/Library/Safari/Favicon Cache/` or check in a private window.
The files are public (`SecurityConfiguration.BROWSER_ICONS`), so the login page shows the icon
too. When the SVG changes, render the PNGs and the ICO from it again.

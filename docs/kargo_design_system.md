---
name: "KARGO — Logistics Operations Design System"
description: "Light, refined, editorial-grade enterprise design system for KARGO logistics management (waybills, trips, COD, receivables, and payroll)."
---

## Overview

KARGO is a B2B logistics operations platform managing waybills, fleet trips, COD reconciliation, accounts receivable, and driver payroll. The interface is **light, clean, quietly refined, and strictly professional**—never flashy or ornamental.

It pairs an editorial serif voice (**Newsreader**) for major page and section titles with a crisp neo-grotesque sans (**Be Vietnam Pro**) for dense operational UI, and a technical monospace (**Source Code Pro**) for waybill IDs, license plates, and financial figures. Restraint is the core principle: cool slate-tinted neutrals establish calm hierarchy, **Sapphire** (`#1e40c8`) anchors primary actions and active states, and **Brass** (`#b48a3c`) is reserved exclusively for subtle structural accents—avatar rings, fine rule lines, and signature 45° chamfered KPI card corners.

All UI copy is written in **English**.

## Colors

The palette is built on cool-neutral slate surfaces (`#f3f5f8` canvas, `#ffffff` cards) with high-contrast navy-slate ink (`#14213a`). Saturated color is used sparingly and purposefully:

- **Primary Action (Sapphire):** `#1e40c8` for primary buttons, active navigation indicators, links, and info states (`hover: #1834a6`, `active: #132a86`, `soft: #e9eefc`).
- **Accent (Brass):** `#b48a3c` is strictly reserved for avatar rings, thin accent rules, and chamfered card corner strokes. When brass appears as text, use `#7f5f24` to guarantee accessible contrast.
- **Status:** Semantic status badges and alerts pair deep legible text with soft tinted backgrounds (`success` `#17724c` / `#e1f3ea`, `warning` `#92560a` / `#fbf0db`, `danger` `#b4281e` / `#fce8e6`, `neutral` `#44516a` / `#eceff4`). Info reuses Sapphire (`#1e40c8` / `#e9eefc`).

```yaml
colors:
  page-bg: "#f3f5f8"
  surface-alt: "#e9edf3"
  surface: "#ffffff"
  on-surface: "#14213a"
  surface-secondary: "#f1f4f8"
  surface-hover: "#f7f9fc"
  text-primary: "#14213a"
  text-secondary: "#5b6880"
  placeholder: "#8a95a7"
  border-subtle: "#e1e6ee"
  border-strong: "#c9d1dd"
  primary: "#1e40c8"
  on-primary: "#ffffff"
  primary-hover: "#1834a6"
  primary-active: "#132a86"
  primary-soft: "#e9eefc"
  brass: "#b48a3c"
  brass-text: "#7f5f24"
  success: "#17724c"
  on-success: "#ffffff"
  success-bg: "#e1f3ea"
  warning: "#92560a"
  on-warning: "#ffffff"
  warning-bg: "#fbf0db"
  danger: "#b4281e"
  on-danger: "#ffffff"
  danger-bg: "#fce8e6"
  neutral: "#44516a"
  on-neutral: "#ffffff"
  neutral-bg: "#eceff4"
  info: "#1e40c8"
  on-info: "#ffffff"
  info-bg: "#e9eefc"
```

## Typography

Typography: a single typeface, Inter (fallback Roboto, system-ui), no serif and no monospace.
- H1 30px / weight 600 / line-height 1.25: page titles
- H2 22px / weight 600: section titles
- H3 17px / weight 600: card titles
- Body 15px / weight 400 / line-height 1.5: body copy, navigation, form controls
- Label/button 14px / weight 500
- Small 13px: secondary labels. Caption 12px: captions, table meta
  Waybill numbers (KGO-2026-88412), vehicle plates, timestamps and COD/payroll amounts use Inter with
  font-variant-numeric: tabular-nums so numeric columns align. Amounts are right-aligned in tables.

**Icons:** 1.5px thin-stroke line icons (`Material Symbols Outlined` configured at `wght: 300, FILL: 0`).

```yaml
typography:
  headline-lg:
    fontFamily: "Newsreader"
    fontSize: 30px
    fontWeight: 500
    lineHeight: 38px
    letterSpacing: -0.3px
  headline-md:
    fontFamily: "Newsreader"
    fontSize: 22px
    fontWeight: 500
    lineHeight: 28px
    letterSpacing: -0.2px
  headline-sm:
    fontFamily: "Be Vietnam Pro"
    fontSize: 17px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Be Vietnam Pro"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Be Vietnam Pro"
    fontSize: 15px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Be Vietnam Pro"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0px
  label-sm:
    fontFamily: "Be Vietnam Pro"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0.1px
  caption:
    fontFamily: "Be Vietnam Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0px
  mono-sm:
    fontFamily: "Source Code Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

The application shell uses a **fixed 260px white sidebar** on the left, a **sticky 64px top header**, and a centered main content container with a **1280px max-width** and **32px** outer padding on `#f3f5f8` page background. Alternating table rows or section bands use `#e9edf3` for gentle visual separation without heavy dividers.

All spacing follows a strict **4px base scale** (`4 / 8 / 12 / 16 / 24 / 32 / 48 / 64`). Interactive controls are standardized at **40px height** (`32px` for compact/small variants).

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  2xl: 32px
  3xl: 48px
  4xl: 64px
```

## Elevation & Depth

KARGO relies on **crisp 1px borders (`#e1e6ee`) and tonal surface separation** rather than heavy drop shadows. Shadows are ultra-subtle (`0 1px 2px rgba(20, 33, 58, 0.04)`) and used only to lift cards and dropdowns slightly above the `#f3f5f8` canvas.

Keyboard focus uses a **dual-ring focus indicator**: a `2px` white inner ring (`#ffffff`) surrounded by a `2px` Sapphire outer ring (`#1e40c8`), ensuring crisp visibility on both light and dark-filled controls.

## Shapes

Corners are restrained and architectural:
- **Controls (buttons, inputs, selects):** `6px`
- **Cards, panels, and modals:** `10px`
- **Badges and status pills:** `999px`
- **Signature KPI / Summary Cards:** Standard `10px` corners on three sides with a **22px 45° chamfered cut** on the top-right corner, accented by a thin **1px Brass (`#b48a3c`)** diagonal rule or corner line.

```yaml
rounded:
  control: 6px
  card: 10px
  pill: 999px
  full: 9999px
```

## Motion & Micro-interaction

Transitions are brisk, mechanical, and understated—never bouncy. Interactive hover/active/focus states settle in `120ms`, while drawers and modals enter in `200ms` with smooth deceleration.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 140ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Language:** English throughout the UI.
- **Tone:** Direct, operational, and calm. Use clear logistics terminology (*Waybill*, *Trip*, *COD Reconciliation*, *Receivables*, *Driver Payroll*).
- **Capitalization:** Sentence case for headings, buttons, form labels, and table headers (`Create waybill`, `Pending COD`).
- **Numbers & Codes:** Always render tracking IDs, currency amounts, and weights in `Source Code Pro` with `tabular-nums`.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`

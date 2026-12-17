---
name: "Apparel ERP — Design System"
description: "High-density, flat Material Design 3 (Vuetify 3) design system for a Traditional Chinese apparel e-commerce ERP dashboard."
---

## Overview

A crisp, high-density operational ERP design system tailored for e-commerce apparel retail teams in Traditional Chinese (繁體中文). Built around a flat Material Design 3 (Vuetify 3) aesthetic in light mode, it eliminates decorative gradients and heavy shadows in favor of structured 1px borders, high-contrast Slate typography, and immediate semantic status signaling for inventory shortages, pending returns, bank transfers, and fulfilled orders.

## Colors

The palette anchors on a cool Slate canvas (`#F8FAFC`) and pure white card surfaces (`#FFFFFF`) separated by crisp 1px `#E2E8F0` borders. Slate (`#334155`) grounds navigation, headings, and neutral data series, while Royal Blue (`#2563EB`) highlights active navigation states and primary actions. Semantic colors—Shortage Red (`#DC2626`), Pending Amber (`#D97706`), and Completed Green (`#16A34A`)—are reserved strictly for operational alerts and financial/order statuses.

```yaml
colors:
  primary: "#2563EB"
  on-primary: "#FFFFFF"
  primary-container: "#EFF6FF"
  on-primary-container: "#1E40AF"
  secondary: "#334155"
  on-secondary: "#FFFFFF"
  secondary-container: "#F1F5F9"
  on-secondary-container: "#1E293B"
  surface: "#F8FAFC"
  surface-container-lowest: "#FFFFFF"
  surface-container-low: "#F1F5F9"
  surface-container: "#E2E8F0"
  on-surface: "#334155"
  on-surface-strong: "#0F172A"
  on-surface-variant: "#64748B"
  outline: "#CBD5E1"
  outline-variant: "#E2E8F0"
  error: "#DC2626"
  on-error: "#FFFFFF"
  error-container: "#FEF2F2"
  on-error-container: "#991B1B"
  warning: "#D97706"
  on-warning: "#0F172A"
  warning-container: "#FFFBEB"
  on-warning-container: "#92400E"
  success: "#16A34A"
  on-success: "#052E16"
  success-container: "#F0FDF4"
  on-success-container: "#166534"
```

## Typography

Typography pairs **Wix Madefor Display** for KPI figures and section headings with **Instrument Sans** for dense UI labels and **Spline Sans Mono** for SKU codes, currency amounts, and tabular metrics, falling back cleanly to system Traditional Chinese fonts (`Noto Sans TC`, `PingFang TC`, `Microsoft JhengHei`). All numeric metrics and SKU identifiers enforce `tabular-nums` for vertical alignment.

```yaml
typography:
  display-md:
    fontFamily: "Wix Madefor Display"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.5px
  headline-md:
    fontFamily: "Wix Madefor Display"
    fontSize: 20px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.25px
  title-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.1px
  label-sm:
    fontFamily: "Spline Sans Mono"
    fontSize: 11px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
```

## Layout & Spacing

Designed for a compact **1440px Desktop Web** viewport with a collapsible left navigation rail (`220px` expanded, `64px` collapsed) and a `48px` top app bar. Content sits on a fluid 12-column CSS Grid with `16px` gutters and `16px`–`20px` outer padding, maximizing above-the-fold data visibility without vertical bloat.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 20px
  section: 24px
  page-margin: 16px
```

## Elevation & Depth

Strictly flat Material Design 3 (Vuetify 3 `variant="outlined"` / `elevation="0"`). Hierarchy is established through surface contrast (`#F8FAFC` canvas vs. `#FFFFFF` cards) and crisp `1px solid #E2E8F0` borders. Gradients, glassmorphism, backdrop blurs, and heavy drop shadows are prohibited; interactive hover states use subtle border darkening or tonal container tints.

## Shapes

Compact, utilitarian corner radii keep high-density cards and controls crisp without feeling boxy. Cards use `8px`, buttons and sidebar active pills use `6px`, and status badges or chart bars use `4px` or `2px`.

```yaml
rounded:
  xs: 2px
  sm: 4px
  DEFAULT: 6px
  md: 8px
  lg: 12px
  full: 9999px
```

## Motion & Micro-interaction

Interactions are immediate and mechanical, matching high-speed back-office workflows. Hover and focus transitions resolve in `100ms` using `ease-out`, while sidebar collapse/expand transitions complete in `180ms`. No decorative looping animations.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  drawer-toggle:
    duration: 180ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

All copy is written in concise, operational **Traditional Chinese (繁體中文)** tailored to Taiwan apparel e-commerce ERP workflows:
- **Tone:** Direct, factual, action-oriented (e.g., 「點擊前往庫存缺口清單」, 「待廠商確認入帳」).
- **Formatting:** Currency uses `NT$` prefix with comma-separated integers (`NT$ 142,850`), counts use `筆` or `SKU`, and all numeric values use `tabular-nums`.
- **Terminology:** Consistent domain terms across navigation and cards: 營運儀表板, 商品與映射, 庫存管理, 採購與帳務, 銷售管理, 淨銷量, 毛利.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`

# audy Design System

A single, cross-platform visual language shared across the **audy** landing page, the **Arch Linux / Noctalia** plugin, and upcoming native apps for **Android**, **iOS**, **Windows**, and **macOS**.

## Principles

1. **System-first typography**: Zero custom font downloads. Every platform uses its native UI sans-serif and monospace stack (`system-ui` / San Francisco / Segoe UI / Roboto / Inter/Cantarell).
2. **Semantic surface hierarchy**: `background` → `surface` → `surface_container` → `surface_container_high`, matching Noctalia's native token roles (`surface_container_high`, `on_surface`, `on_surface_variant`, `primary`).
3. **High-contrast dual theme**: Crisp obsidian dark (`#07090D` / `#22D3EE` cyan) and clean slate light (`#F8FAFC` / `#0891B2` cyan), meeting WCAG AA+ contrast.
4. **Consistent geometry**: `12px` (`md`) control/card radius, `8px` (`sm`) inner button radius, `16px` (`lg`) container radius, and `4px` base spacing grid.

## Platform Targets

| Platform | Token File | Notes |
| --- | --- | --- |
| Canonical (W3C) | [tokens.json](./tokens.json) | Source of truth for all platforms |
| Web / Landing | [web/tokens.css](./web/tokens.css) | CSS custom properties with `data-theme` & `prefers-color-scheme` |
| Arch Linux (Noctalia) | [../noctalia/widget.luau](../noctalia/widget.luau) | Uses `surface_container_high`, `primary`, `on_surface`, `radius = 12` |
| Android (Compose) | [android/AudyTokens.kt](./android/AudyTokens.kt) | Material 3 color & dp radius tokens |
| iOS & macOS (SwiftUI) | [apple/AudyTokens.swift](./apple/AudyTokens.swift) | SwiftUI semantic Color, Radius, and Spacing |
| Windows (WinUI 3) | [windows/AudyTokens.xaml](./windows/AudyTokens.xaml) | ThemeDictionaries for Light & Dark |

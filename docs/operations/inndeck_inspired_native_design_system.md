# InnDeck-inspired native design system

## Intent

Stolen Guard now translates the qualities of InnDeck's interface into native Android components. It does not copy hotel workflows. It adopts the same controlled density, architectural surfaces, restrained metallic accent and progressive hierarchy.

## Core tokens

- **Nocturne canvas:** Obsidian `#1C2129` with elevated graphite `#262C36`.
- **Daylight canvas:** Parchment `#F7F4EE` with white elevated surfaces.
- **Accent:** Champagne brass, used for the primary action and active navigation only.
- **Typography:** Fraunces for display hierarchy, Manrope for interface copy and JetBrains Mono for codes and security metadata.
- **Borders:** One-pixel architectural dividers instead of heavy shadows.
- **Radii:** 4–10dp for controls and panels; full pills are reserved for compact status indicators.
- **Motion:** Existing page and disclosure motion continues to use `cubic-bezier(0.16, 1, 0.3, 1)` equivalents.

## Native component set

- Architectural card and hero surface
- Brass primary action
- Quiet bordered secondary action
- Borderless action row
- Security input field
- Segmented track and selected tab
- Ready/warning status chip
- Brass and success notice rails
- Branded modal surface
- Vector bottom navigation with synchronized active tint

New screens should reuse these resources before introducing local shapes or colours.

This remains an **Internal Test Only** interface until device-size and light/dark verification passes.

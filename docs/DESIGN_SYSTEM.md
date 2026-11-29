# ProcureX Design System: Warm Precision Liquid Glass

## 1. Overview & Aesthetic Direction
ProcureX adheres to the **Warm Precision Liquid Glass** enterprise procurement design philosophy. It avoids cold generic palettes, harsh borders, or generic neon tech styling in favor of:
- **Warm Canvas & Surfaces**: Deep warm beige and soft ivory surfaces that reduce eye strain during intensive procurement workflows.
- **Deep Pine & Charcoal Navigation**: Grounded, high-contrast navigation rail providing clear orientation and role signaling.
- **Liquid Glass Layering**: Subtle translucent elevations with backdrop blurs (`backdrop-filter: blur(12px)`) for top bars, dialogs, and sticky action headers.
- **Restrained Accents**: Lapis blue for interactive affordances and copper/amber for high-priority alerts.
- **High Data Density & Legibility**: Strict typographical hierarchy, monospace financial alignment, and resilient responsive layouts without text clipping.

---

## 2. Legal System Typography
Proprietary Apple fonts are **not bundled** into the application assets. Instead, a legal, high-performance system font stack is enforced:

```css
font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "SF Pro Text", "Inter", "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
```

### Type Scale
| Token | Font Size | Line Height | Weight | Usage |
| :--- | :--- | :--- | :--- | :--- |
| `font-size-xs` | 0.75rem (12px) | 1.33 | 500 / 600 | Badges, metadata, timestamp, captions |
| `font-size-sm` | 0.8125rem (13px) | 1.4 | 400 / 500 | Table headers, secondary descriptions |
| `font-size-base` | 0.875rem (14px) | 1.5 | 400 / 500 | Body text, form inputs, table cells |
| `font-size-md` | 1.0rem (16px) | 1.5 | 500 / 600 | Card titles, modal headers, subsection titles |
| `font-size-lg` | 1.25rem (20px) | 1.4 | 600 | Page subheadings, key metrics |
| `font-size-xl` | 1.5rem (24px) | 1.3 | 700 | Primary page titles (H1), control strip titles |
| `font-family-mono` | 0.85rem | 1.4 | 600 | Reference numbers, currency amounts, timestamps |

---

## 3. Color Palette & Design Tokens

### Surface & Canvas Tokens
```css
--px-canvas-oat: #F2EEE6;           /* Base application canvas background */
--px-surface-content: #FBFAF7;      /* Primary card and panel surface */
--px-surface-elevated: rgba(255, 255, 255, 0.85); /* Glass topbars & floating headers */
--px-surface-modal: #FFFFFF;         /* Modal dialogs & off-canvas menus */
--px-nav-dark: #1A1D1A;             /* Navigation rail background */
--px-nav-dark-border: rgba(255, 255, 255, 0.08); /* Rail inner border */
```

### Brand & Interactive Tokens
```css
--px-pine-primary: #195C4A;         /* Primary brand color, primary buttons, active links */
--px-pine-hover: #14493B;           /* Darkened pine hover state */
--px-pine-soft-bg: #E2EEE9;         /* Soft badge & indicator background */
--px-cobalt-action: #3559A8;        /* Interactive accent, focus outlines */
--px-ink-primary: #20231F;          /* High contrast primary text */
--px-ink-secondary: #5F645D;        /* Secondary supporting text */
--px-ink-muted: #8F958D;            /* Subtle hints, placeholder text */
--px-border: rgba(51, 55, 49, 0.14);/* Structural dividers and borders */
--px-border-subtle: rgba(51, 55, 49, 0.08); /* Table row dividers */
```

### Semantic Status Tokens
Every status badge couples color with an explicit semantic icon and text label (never relying on color alone):
- **Draft**: `#475569` (Slate) on `#E2E8F0` with `FileEdit` icon.
- **Submitted / In Review**: `#2563EB` (Blue) on `#EFF6FF` with `Clock` icon.
- **Approved**: `#059669` (Emerald) on `#ECFDF5` with `CheckCircle` icon.
- **Rejected**: `#DC2626` (Red) on `#FEF2F2` with `XCircle` icon.
- **Returned**: `#D97706` (Amber) on `#FFFBEB` with `AlertCircle` icon.

---

## 4. Spacing Scale & Layout Grid
ProcureX uses a 4px/8px modular spacing grid:
- `space-1`: 0.25rem (4px)
- `space-2`: 0.5rem (8px)
- `space-3`: 0.75rem (12px)
- `space-4`: 1.0rem (16px)
- `space-6`: 1.5rem (24px)
- `space-8`: 2.0rem (32px)
- `space-12`: 3.0rem (48px)

---

## 5. Radii & Elevations (Liquid Glass)

### Border Radii
- `radius-sm`: 4px (Badges, small tags)
- `radius-md`: 6px (Buttons, text inputs, dropdowns)
- `radius-lg`: 10px (Cards, content containers)
- `radius-xl`: 14px (Modals, drawers)
- `radius-pill`: 9999px (Status pills, role indicators)

### Liquid Glass Layering
```css
.glass-topbar {
  background: var(--px-surface-elevated, rgba(255, 255, 255, 0.85));
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--px-border);
}

.glass-modal {
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(16px);
  box-shadow: 0 16px 40px -8px rgba(26, 29, 26, 0.24);
  border: 1px solid var(--px-border);
}
```

---

## 6. Components & States

### 1. Buttons
- **Primary**: Background `#195C4A`, text `#FFFFFF`, hover `#14493B`.
- **Secondary**: Background `#FBFAF7`, border `1px solid rgba(51, 55, 49, 0.18)`, text `#20231F`.
- **Destructive**: Background `#DC2626`, text `#FFFFFF`, hover `#B91C1C`.
- **Ghost**: Background `transparent`, text `#5F645D`, hover `rgba(0, 0, 0, 0.05)`.
- **States**:
  - *Focus*: Visible `2px solid #3559A8` outline with `2px` offset (`:focus-visible`).
  - *Disabled*: `opacity: 0.5; cursor: not-allowed; pointer-events: none;`.
  - *Loading*: Displays inline spinner with text label (e.g., "Submitting...").

### 2. Form Controls
- Persistent `<label className="form-label fw-medium">` associated via `htmlFor`.
- Required fields highlighted with visual indicators and `aria-required="true"`.
- Real-time field-level validation errors rendered with `invalid-feedback text-danger small`.
- Accessible error summary alerts rendered above form submissions when multiple errors occur.

### 3. Data Tables & Financial Alignment
- Financial amounts right-aligned in monospace font (`.money-cell`).
- Sticky headers with `position: sticky; top: 0; background-color: #F8FAFC`.
- Enclosed inside `.table-responsive` containers to ensure clean horizontal panning without viewport distortion.

### 4. Modals & Dialogs
- Semantics: `role="dialog"`, `aria-modal="true"`, `aria-labelledby`.
- Keyboard accessibility: Escape key closes modal safely.
- Focus trap and initial focus placed on the primary interactive element.

---

## 7. Responsive Breakpoints & Viewport Verification
The layout is tested across four verified target viewports:

| Device Category | Target Viewport | Navigation Behavior | Table & Content Behavior |
| :--- | :--- | :--- | :--- |
| **Desktop** | 1440 × 900 | Static 250px Navigation Rail | Full multi-column data grid, sidebar details |
| **Laptop** | 1280 × 800 | Static 250px Navigation Rail | Standard density, responsive padding |
| **Tablet** | 768 × 1024 | Collapsible Drawer / Static Rail | Offcanvas drawer enabled on demand |
| **Mobile** | 390 × 844 | Off-canvas Drawer (`.mobile-open`) | Full-width cards, scrollable data tables |

### Mobile Safety Rules (390px Viewport)
1. Page root has `max-width: 100vw; overflow-x: hidden`.
2. Tables reside strictly in `.table-responsive` with touch scrolling.
3. Form action footers collapse from inline flex rows to stacked full-width button columns.
4. TopBar tenant picker text truncates cleanly with ellipses to avoid breaking topbar height.

---

## 8. Motion & Reduced Motion
- Transitions animate **only explicit properties** (`transform`, `opacity`, `background-color`, `border-color`).
- Generic `transition: all` is prohibited.
- Default duration: `0.15s` to `0.25s` with `cubic-bezier(0.16, 1, 0.3, 1)`.
- **Reduced Motion Support**:
```css
@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
```

---

## 9. Accessibility Compliance (WCAG 2.2 AA)
1. **Contrast Ratio**: Normal text achieves >= 4.5:1 against canvas and card surfaces. Large text achieves >= 3.0:1.
2. **Keyboard Navigation**: All interactive elements are reachable via `Tab` / `Shift+Tab` and triggerable via `Enter` / `Space`.
3. **No Reliance on Color Alone**: Badges and status pills combine textual labels with iconography.
4. **Accessible Names**: All icon-only buttons include descriptive `aria-label` or `title` attributes.
5. **Axe Violations**: Zero critical or serious accessibility violations across all primary screens.

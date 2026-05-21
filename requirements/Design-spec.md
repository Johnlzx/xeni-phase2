# Robolab X - Design Specification

> Version: 1.0.0 | Status: Draft
> Style System: Neobrutalism | Component Base: neobrutalism.dev + shadcn/ui
> Compliance: WCAG 2.2 AA, COPPA (Children Under 13)

---

## Table of Contents

1. [Design Philosophy](#1-design-philosophy)
2. [Design Principles](#2-design-principles)
3. [Design Tokens](#3-design-tokens)
   - 3.1 Color System
   - 3.2 Typography
   - 3.3 Spacing & Layout
   - 3.4 Borders
   - 3.5 Shadows
   - 3.6 Border Radius
   - 3.7 Motion & Animation
4. [Semantic Token Mapping](#4-semantic-token-mapping)
5. [Component Specification](#5-component-specification)
6. [Interaction Patterns](#6-interaction-patterns)
7. [Iconography & Illustration](#7-iconography--illustration)
8. [Accessibility (WCAG 2.2 AA)](#8-accessibility-wcag-22-aa)
9. [Child Safety & COPPA Compliance](#9-child-safety--coppa-compliance)
10. [Responsive Breakpoints](#10-responsive-breakpoints)
11. [Dark Mode](#11-dark-mode)
12. [Voice & Tone](#12-voice--tone)

---

## 1. Design Philosophy

Robolab X adopts **Neobrutalism** — a design language that blends the raw honesty of web brutalism with modern typographic and illustrative standards. Neobrutalism rejects the overly polished, homogeneous aesthetic of conventional SaaS products. Instead, it uses bold colors, hard shadows, thick borders, and unapologetic geometry to create interfaces that feel tangible, direct, and playful.

For a product serving children under 13 in an educational context, neobrutalism is uniquely suited:

- **Visual clarity.** Thick borders and high-contrast colors make UI elements unambiguous. Children know exactly where to tap, type, and read.
- **Playful boldness.** The style naturally feels fun and inviting without relying on excessive decoration or cartoon aesthetics.
- **Tactile feedback.** The signature "press down" hover interaction gives physical metaphor to digital actions — buttons feel like buttons.

### What Neobrutalism Is

| Attribute | Expression |
|---|---|
| Borders | 2px solid black on all interactive elements |
| Shadows | Hard, flat, offset — zero blur |
| Colors | Bold, saturated, high contrast against black borders |
| Corners | Subtly rounded (5px) — not sharp, not circular |
| Typography | Strong weight hierarchy — headings bold, body medium |
| Layout | Deliberate, geometric, grid-aligned |

### What Neobrutalism Is Not

- Not "ugly on purpose" — every choice serves clarity
- Not a lack of design — it is an intentional, rigorous aesthetic
- Not inaccessible — high contrast and bold elements improve readability

---

## 2. Design Principles

These principles guide every design decision. When in doubt, resolve conflicts in priority order (P1 highest).

| Priority | Principle | Description |
|---|---|---|
| P1 | **Child Safety First** | No UI state should expose children to harmful content. Error states, empty states, and edge cases must all be safe by default. |
| P2 | **Clarity Over Cleverness** | Every element must be immediately understandable to a child aged 8–13. Avoid ambiguity, hidden affordances, and abstract icons. |
| P3 | **Accessible by Default** | Meet WCAG 2.2 AA at minimum. All interactive elements must be keyboard navigable, screen-reader compatible, and have sufficient color contrast (4.5:1 for text, 3:1 for large text/UI). |
| P4 | **Tactile & Responsive** | Interactions must provide immediate visual feedback. Buttons press down, inputs acknowledge focus, loading states are always visible. |
| P5 | **Honest & Direct** | The interface never misleads. If the AI is processing, show it. If a message is blocked, explain why in age-appropriate language. |
| P6 | **Minimal & Focused** | The chat experience is the product. Remove anything that doesn't serve the core conversation flow. |

---

## 3. Design Tokens

All tokens follow the [W3C Design Tokens Format Module (2025.10)](https://www.designtokens.org/tr/drafts/format/) naming conventions and use the **OKLCH** color space for perceptual uniformity.

### 3.1 Color System

#### 3.1.1 Core Palette

| Token | Light Mode | Dark Mode | Usage |
|---|---|---|---|
| `--background` | `oklch(93.46% 0.02 254.32)` | `oklch(29.12% 0.04 270.86)` | Page background |
| `--secondary-background` | `oklch(100% 0 0)` | `oklch(23.93% 0 0)` | Card / input surfaces |
| `--foreground` | `oklch(0% 0 0)` | `oklch(92.49% 0 0)` | Primary text |
| `--main` | `oklch(67.47% 0.11 259.61)` | `oklch(67.47% 0.11 259.61)` | Primary accent (brand blue) |
| `--main-foreground` | `oklch(0% 0 0)` | `oklch(0% 0 0)` | Text on accent surfaces |
| `--border` | `oklch(0% 0 0)` | `oklch(0% 0 0)` | All borders (black) |
| `--ring` | `oklch(0% 0 0)` | `oklch(100% 0 0)` | Focus ring |
| `--overlay` | `oklch(0% 0 0 / 0.8)` | `oklch(0% 0 0 / 0.8)` | Modal overlay |

#### 3.1.2 Semantic Colors

| Token | Value | Usage |
|---|---|---|
| `--color-success` | `oklch(79.76% 0.2044 153.08)` | Guardian pass / safe indicators |
| `--color-warning` | `oklch(86.03% 0.176 92.36)` | Caution states |
| `--color-danger` | `oklch(67.28% 0.2147 24.22)` | Guardian block / error states |
| `--color-info` | `oklch(67.47% 0.11 259.49)` | Informational states |

#### 3.1.3 Extended Theme Palette

Neobrutalism provides 17 theme colors. The project default is **blue**. Alternate themes may be offered per-school for branding.

| Color | Main | Background |
|---|---|---|
| Blue (default) | `oklch(67.47% 0.11 259.49)` | `oklch(93.46% 0.02 255.11)` |
| Red | `oklch(67.28% 0.2147 24.22)` | `oklch(93.3% 0.0339 17.77)` |
| Orange | `oklch(72.27% 0.1894 50.19)` | `oklch(95.38% 0.0357 72.89)` |
| Yellow | `oklch(86.03% 0.176 92.36)` | `oklch(96.79% 0.0654 102.26)` |
| Green | `oklch(79.76% 0.2044 153.08)` | `oklch(96.47% 0.0401 157.79)` |
| Teal | `oklch(78.57% 0.1422 180.36)` | `oklch(95.08% 0.0481 184.07)` |
| Purple | `oklch(71.9% 0.198 310.03)` | `oklch(94.11% 0.036556 308.03)` |
| Pink | `oklch(71.5% 0.197 354.23)` | `oklch(95.16% 0.0242 343.23)` |

#### 3.1.4 Chart / Data Visualization Colors

| Token | Value | Recommended For |
|---|---|---|
| `--chart-1` | `oklch(67.47% 0.11 259.49)` | Primary data series |
| `--chart-2` | `oklch(67.28% 0.2147 24.22)` | Secondary data series |
| `--chart-3` | `oklch(86.03% 0.176 92.36)` | Tertiary data series |
| `--chart-4` | `oklch(79.76% 0.2044 153.08)` | Quaternary data series |
| `--chart-5` | `oklch(66.34% 0.12 277.2)` | Quinary data series |

### 3.2 Typography

**Primary Font Family:** DM Sans (Google Fonts)

**Fallback Stack:** `'DM Sans', 'Public Sans', 'Inter', system-ui, -apple-system, sans-serif`

#### 3.2.1 Weight Scale

| Token | Value | Tailwind Class | Usage |
|---|---|---|---|
| `--font-weight-base` | `500` | `font-base` | Body text, labels, inputs |
| `--font-weight-heading` | `700` | `font-heading` | Headings, buttons, emphasis |

#### 3.2.2 Type Scale

Based on a **1.250 Major Third** scale for readability by younger audiences. Minimum body text size is **16px** (never smaller for child-facing content).

| Level | Size | Line Height | Weight | Usage |
|---|---|---|---|---|
| Display | `36px` / `2.25rem` | `1.2` | 700 | Hero / splash screens |
| H1 | `30px` / `1.875rem` | `1.25` | 700 | Page titles |
| H2 | `24px` / `1.5rem` | `1.3` | 700 | Section headings |
| H3 | `20px` / `1.25rem` | `1.35` | 700 | Subsection headings |
| Body Large | `18px` / `1.125rem` | `1.6` | 500 | Chat messages, primary content |
| Body | `16px` / `1rem` | `1.6` | 500 | General UI text |
| Caption | `14px` / `0.875rem` | `1.5` | 500 | Timestamps, metadata |
| Overline | `12px` / `0.75rem` | `1.5` | 700 | Labels, badges (uppercase) |

> **Child safety note:** Body text in the chat interface MUST use Body Large (18px) minimum. Caption (14px) is permitted only for non-essential metadata like timestamps.

#### 3.2.3 Alternative Font Options

For schools that want a different personality while maintaining neobrutalism compatibility:

- Public Sans — Neutral, government-grade clarity
- Archivo — Slightly condensed, modern feel
- Montserrat — Geometric, warm
- Work Sans — Optimized for screens
- Red Hat Text — Distinctive, friendly

### 3.3 Spacing & Layout

#### 3.3.1 Spacing Scale

Based on a **4px base unit** for consistent rhythm.

| Token | Value | Usage |
|---|---|---|
| `--space-1` | `4px` | Tight internal padding |
| `--space-2` | `8px` | Icon gaps, compact padding |
| `--space-3` | `12px` | Input padding, small gaps |
| `--space-4` | `16px` | Standard padding, element gaps |
| `--space-5` | `20px` | Card padding |
| `--space-6` | `24px` | Section padding |
| `--space-8` | `32px` | Large section gaps |
| `--space-10` | `40px` | Page section separation |
| `--space-12` | `48px` | Major layout sections |
| `--space-16` | `64px` | Page-level vertical rhythm |

#### 3.3.2 Layout Constraints

| Token | Value | Usage |
|---|---|---|
| `--container-max` | `1300px` | Maximum content width |
| `--chat-max` | `800px` | Maximum chat column width |
| `--sidebar-width` | `280px` | Conversation sidebar |
| `--input-area-max` | `720px` | Chat input area max width |

#### 3.3.3 Touch Targets

Per WCAG 2.2 SC 2.5.8 (Target Size) and child usability research:

| Element | Minimum Size | Recommended Size |
|---|---|---|
| Buttons | `44px × 44px` | `48px × 48px` |
| Icon buttons | `44px × 44px` | `48px × 48px` |
| Chat send button | `48px × 48px` | `56px × 56px` |
| Touch spacing | `8px` gap minimum | `12px` gap recommended |

### 3.4 Borders

| Token | Value | Usage |
|---|---|---|
| `--border-width` | `2px` | All interactive elements, cards, inputs |
| `--border-style` | `solid` | Consistent across all elements |
| `--border-color` | `var(--border)` | Black in both light and dark mode |

**Rule:** Every interactive element and every content container MUST have a `2px solid` border using `--border`. This is the foundational neobrutalism constraint. No borderless cards, no borderless inputs, no borderless buttons.

### 3.5 Shadows

Neobrutalism uses **hard, flat shadows** — zero blur, zero spread. The shadow is a solid offset rectangle of the border color.

| Token | Value | Tailwind | Usage |
|---|---|---|---|
| `--box-shadow-x` | `4px` | — | Horizontal shadow offset |
| `--box-shadow-y` | `4px` | — | Vertical shadow offset |
| `--shadow` | `4px 4px 0px 0px var(--border)` | `shadow-shadow` | Standard component shadow |
| `--shadow-nav` | `4px 4px 0px 0px var(--border)` | `shadow-nav` | Navigation shadow |
| `--reverse-shadow-x` | `-4px` | — | Reverse hover direction |
| `--reverse-shadow-y` | `-4px` | — | Reverse hover direction |

**Rule:** Shadows are NEVER blurred. `blur-radius` and `spread-radius` are always `0`. This is non-negotiable in neobrutalism.

### 3.6 Border Radius

| Token | Value | Tailwind | Usage |
|---|---|---|---|
| `--border-radius` | `5px` | `rounded-base` | All components |

**Rule:** Use `rounded-base` (5px) universally. Do not use `rounded-full` except for avatars and toggle thumb elements. Do not use `rounded-none`. The 5px radius softens geometry just enough to feel approachable for children without losing the brutalist character.

### 3.7 Motion & Animation

#### 3.7.1 Transition Defaults

| Property | Duration | Easing | Usage |
|---|---|---|---|
| Color / background | `150ms` | `ease-in-out` | Hover states, focus states |
| Transform (translate) | `0ms` (instant) | `linear` | Button press (shadow removal) |
| Opacity | `200ms` | `ease-out` | Fade in/out |
| Layout (height, width) | `200ms` | `ease-in-out` | Expand/collapse |

#### 3.7.2 Chat-Specific Animations

| Animation | Duration | Easing | Description |
|---|---|---|---|
| Message appear | `300ms` | `ease-out` | New messages slide up and fade in |
| Typing indicator | `1.2s` loop | `ease-in-out` | Three dots pulsing sequentially |
| Guardian review | `400ms` | `ease-in-out` | Subtle shimmer while message is being checked |
| Block notification | `200ms` | `ease-out` | Slide in from top of chat area |

#### 3.7.3 Motion Accessibility

All animations MUST respect `prefers-reduced-motion: reduce`. When reduced motion is active:
- Replace all slide/bounce animations with simple opacity fades
- Reduce all durations to 0ms or use `display` toggling
- Typing indicator switches to static "AI is typing..." text

---

## 4. Semantic Token Mapping

Mapping design tokens to Tailwind CSS utility classes for implementation.

```css
@theme inline {
  /* Colors */
  --color-main:                  var(--main);
  --color-background:            var(--background);
  --color-secondary-background:  var(--secondary-background);
  --color-foreground:            var(--foreground);
  --color-main-foreground:       var(--main-foreground);
  --color-border:                var(--border);
  --color-overlay:               var(--overlay);
  --color-ring:                  var(--ring);

  /* Semantic */
  --color-success:               var(--success);
  --color-warning:               var(--warning);
  --color-danger:                var(--danger);
  --color-info:                  var(--info);

  /* Spacing (shadow offsets for hover translate) */
  --spacing-boxShadowX:          var(--box-shadow-x);
  --spacing-boxShadowY:          var(--box-shadow-y);
  --spacing-reverseBoxShadowX:   var(--reverse-box-shadow-x);
  --spacing-reverseBoxShadowY:   var(--reverse-box-shadow-y);

  /* Border Radius */
  --radius-base:                 var(--border-radius);

  /* Shadows */
  --shadow-shadow:               var(--shadow);
  --shadow-nav:                  4px 4px 0px 0px var(--border);

  /* Font Weights */
  --font-weight-base:            var(--base-font-weight);
  --font-weight-heading:         var(--heading-font-weight);
}
```

---

## 5. Component Specification

### 5.1 Component Architecture

All components are built on [Radix UI](https://www.radix-ui.com/) primitives with [shadcn/ui](https://ui.shadcn.com/) structure, restyled with neobrutalism tokens. This guarantees:

- WAI-ARIA compliance out of the box
- Keyboard navigation support
- Screen reader compatibility
- Focus management

### 5.2 Core Component Library

#### Tier 1 — Chat MVP (Required)

| Component | Variants | Description |
|---|---|---|
| **Button** | `default`, `noShadow`, `neutral`, `reverse` × sizes `sm`, `default`, `lg`, `icon` | Primary interaction element |
| **Input** | Single-line text input | Chat message input |
| **Textarea** | Auto-resizing variant | Multi-line chat input |
| **Card** | Standard | Chat message bubble container |
| **Avatar** | Image + fallback | User / AI avatar |
| **Badge** | `default`, `neutral` | Guardian status indicators |
| **Alert** | `default`, `destructive` | Guardian block notifications |
| **Dialog** | Modal | Confirmation dialogs |
| **Scroll Area** | Vertical | Chat message scroll container |
| **Skeleton** | Pulse | Loading states |
| **Tooltip** | Standard | Help text on hover |

#### Tier 2 — Auth & Navigation

| Component | Variants | Description |
|---|---|---|
| **Form** | With validation | Login form |
| **Label** | Standard | Form field labels |
| **Sidebar** | Collapsible | Conversation history |
| **Navigation Menu** | Horizontal | Top-level navigation |
| **Dropdown Menu** | Standard | User account menu |
| **Sheet** | Side drawer | Mobile navigation |

#### Tier 3 — Admin & Audit (Post-MVP)

| Component | Variants | Description |
|---|---|---|
| **Data Table** | Sortable, filterable | Audit log viewer |
| **Tabs** | Standard | Dashboard sections |
| **Pagination** | Standard | Audit log pagination |
| **Select** | Standard | Filter controls |
| **Calendar** | Date picker | Date range filtering |
| **Chart** | Bar, Line | Usage analytics |

### 5.3 Component Pattern Reference

#### Button

```
┌─────────────────────────────────┐─ ─ ─┐
│  Send Message                   │     │ ← shadow (4px offset)
└─────────────────────────────────┘     │
  └ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─┘

On hover → element translates +4px/+4px, shadow disappears (pressed effect)
```

Base classes:
```
border-2 border-border rounded-base font-heading
```

| Variant | Classes |
|---|---|
| `default` | `bg-main text-main-foreground shadow-shadow hover:translate-x-boxShadowX hover:translate-y-boxShadowY hover:shadow-none` |
| `neutral` | `bg-secondary-background text-foreground shadow-shadow hover:translate-x-boxShadowX hover:translate-y-boxShadowY hover:shadow-none` |
| `noShadow` | `bg-main text-main-foreground` |
| `reverse` | `bg-main text-main-foreground hover:translate-x-reverseBoxShadowX hover:translate-y-reverseBoxShadowY hover:shadow-shadow` |

Sizes:
| Size | Classes |
|---|---|
| `sm` | `h-9 px-3 text-sm` |
| `default` | `h-10 px-4 py-2` |
| `lg` | `h-11 px-8 text-lg` |
| `icon` | `size-10` |

#### Input

```
┌──────────────────────────────────────┐
│ Type your message...                 │
└──────────────────────────────────────┘
```

```
flex h-10 w-full rounded-base border-2 border-border
bg-secondary-background px-3 py-2 text-sm font-base text-foreground
placeholder:text-foreground/50
selection:bg-main selection:text-main-foreground
focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2
```

#### Card (Chat Message Bubble)

```
┌──────────────────────────────┐─ ─ ┐
│ ┌──┐                         │    │
│ │🤖│  AI response text here  │    │ ← shadow
│ └──┘                         │    │
│                    12:34 PM  │    │
└──────────────────────────────┘    │
  └ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─┘
```

```
rounded-base border-2 border-border bg-secondary-background
text-foreground font-base shadow-shadow flex flex-col gap-6 py-6
```

#### Alert (Guardian Block)

```
┌──────────────────────────────────────┐─ ─ ┐
│ ⚠  Sorry, I can't help with that.   │    │
│    Try asking something else!        │    │
└──────────────────────────────────────┘    │
  └ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─┘
```

| Variant | Classes |
|---|---|
| `default` | `bg-main text-main-foreground rounded-base border-2 border-border shadow-shadow` |
| `destructive` | `bg-black text-white rounded-base border-2 border-border shadow-shadow` |

#### Badge (Guardian Status)

```
┌─────────┐       ┌──────────┐
│  Safe ✓ │       │ Blocked ✗│
└─────────┘       └──────────┘
```

```
rounded-base border-2 border-border px-2.5 py-0.5 text-xs font-base
```

#### Switch (Settings Toggle)

```
Track: h-6 w-12 rounded-full border-2 border-border
  OFF:  bg-secondary-background
  ON:   bg-main

Thumb: h-4 w-4 rounded-full border-2 border-border bg-white
  ON:   translate-x-6
```

---

## 6. Interaction Patterns

### 6.1 The Neobrutalism Press

The signature interaction — when hovering an elevated element, it "presses into" the page:

```
Resting state:       Hover/Active state:
┌────────┐░░         ┌────────┐
│ Button │░░   →     │ Button │
└────────┘░░         └────────┘
  ░░░░░░░░░░
```

Implementation:
```css
/* Resting */
shadow: 4px 4px 0 0 black;
transform: translate(0, 0);

/* Hover */
shadow: none;
transform: translate(4px, 4px);
```

### 6.2 Focus States

All interactive elements MUST display a visible focus indicator for keyboard navigation:

```css
focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2
```

The focus ring is:
- **2px** width
- Offset **2px** from the element
- Black in light mode, white in dark mode
- Only visible on keyboard focus (`:focus-visible`), not on click

### 6.3 Chat Flow Interactions

| State | Visual Treatment |
|---|---|
| **User typing** | Input field has active border highlight |
| **Message sent** | Message appears instantly in chat, input clears |
| **Guardian reviewing (input)** | Subtle shimmer overlay on sent message |
| **Guardian passed (input)** | Shimmer resolves, message stays |
| **Guardian blocked (input)** | Message marked with destructive Alert replacing content |
| **AI thinking** | Typing indicator (three animated dots) in AI message area |
| **Guardian reviewing (output)** | AI message shows skeleton loading |
| **Guardian passed (output)** | Skeleton resolves to AI response |
| **Guardian blocked (output)** | Skeleton resolves to safe fallback message in Alert |

### 6.4 Disabled States

```css
opacity: 0.5;
pointer-events: none;
cursor: not-allowed;
```

Disabled elements retain their border and background but lose shadow and reduce to 50% opacity.

### 6.5 Loading States

Use Skeleton components with the neobrutalism border:

```
┌──────────────────────────────┐
│ ████████████████░░░░░░░░░░░░ │  ← pulse animation
│ ██████████░░░░░░░░░░░░░░░░░░ │
└──────────────────────────────┘
```

---

## 7. Iconography & Illustration

### 7.1 Icon System

- **Library:** Lucide Icons (consistent with shadcn/ui ecosystem)
- **Default size:** `20px` for inline, `24px` for buttons
- **Stroke width:** `2px` (matches border weight)
- **Color:** `currentColor` (inherits from parent text color)

### 7.2 Icon Usage in Chat

| Context | Icon | Size |
|---|---|---|
| Send message | `Send` | `20px` |
| New conversation | `Plus` | `20px` |
| User avatar fallback | `User` | `24px` |
| AI avatar | Custom branded | `24px` |
| Guardian pass | `ShieldCheck` | `16px` |
| Guardian block | `ShieldAlert` | `16px` |
| Settings | `Settings` | `20px` |
| Logout | `LogOut` | `20px` |

### 7.3 Illustration Style

If illustrations are used (onboarding, empty states, error pages):

- **Line weight:** 2px (matching borders)
- **Colors:** Use theme palette only (`--main`, `--foreground`, `--background`)
- **Style:** Flat, geometric, no gradients, no 3D effects
- **Hard shadows on illustration elements** to match UI shadow system

---

## 8. Accessibility (WCAG 2.2 AA)

### 8.1 Color Contrast Requirements

| Element | Minimum Ratio | Standard |
|---|---|---|
| Body text on background | **4.5:1** | WCAG 2.2 SC 1.4.3 |
| Large text (≥18px bold or ≥24px) on background | **3:1** | WCAG 2.2 SC 1.4.3 |
| UI components (borders, icons) | **3:1** | WCAG 2.2 SC 1.4.11 |
| Focus indicators | **3:1** against adjacent colors | WCAG 2.2 SC 1.4.11 |

The neobrutalism black borders (`oklch(0% 0 0)`) on colored backgrounds inherently satisfy contrast requirements. Every color in the palette MUST be verified against `--foreground` and `--main-foreground` before use.

### 8.2 Keyboard Navigation

- All interactive elements reachable via `Tab`
- Logical tab order follows visual layout (left-to-right, top-to-bottom)
- `Enter` / `Space` activates buttons
- `Escape` closes modals, dropdowns, popovers
- Arrow keys navigate within composite widgets (menus, radio groups)
- Chat message list navigable with arrow keys for screen readers

### 8.3 Screen Reader Support

- All images have `alt` text
- Form inputs have associated `<label>` elements
- ARIA roles on custom widgets (Radix handles this)
- Live regions (`aria-live="polite"`) for:
  - New chat messages
  - Guardian block notifications
  - Loading state announcements
- `aria-busy="true"` on chat area during AI response generation

### 8.4 Additional Accommodations

- **Text resizing:** UI must remain functional up to 200% zoom
- **Reflow:** Content reflows at 320px viewport width (no horizontal scrolling)
- **Target size:** All interactive targets ≥ 44×44px (see Section 3.3.3)
- **Error identification:** Form errors identified by icon + text, not color alone

---

## 9. Child Safety & COPPA Compliance

### 9.1 Age-Appropriate Design

| Guideline | Implementation |
|---|---|
| Simple language | All UI copy at or below 5th-grade reading level |
| No dark patterns | No countdown timers, no urgency language, no hidden options |
| Clear consequences | "This message won't be sent" — not vague or threatening |
| Safe defaults | All safety features ON by default, no opt-out for students |
| Minimal data display | Chat shows only the current session by default |

### 9.2 Guardian Block UI Guidelines

When content is blocked by the safety agent, the UI MUST:

1. **Never show the blocked content** — not even partially, not even blurred
2. **Provide a clear, kind explanation** — e.g., "I can't help with that topic. Try asking something about your schoolwork!"
3. **Not feel punitive** — the tone is redirective, not disciplinary
4. **Log the event** — the blocked content is recorded in the audit trail but never shown to the student
5. **Use the `Alert` component** with the `default` variant (not `destructive` — which feels too harsh for children)

### 9.3 Neutral Age Verification

Per COPPA 2025 amendments, if age verification is required:

- Ask "What is your date of birth?" — not "Are you over 13?"
- Do not default to any age
- Use a neutral date input (not a dropdown pre-set to an adult year)
- Do not retain the date of birth after verification

### 9.4 Data Minimization in UI

- Chat input has no autocomplete from previous sessions
- No search history suggestions
- No "recently contacted" or "trending topics" features
- Session metadata (timestamps) displayed only in audit views, not to students

### 9.5 Audit Interface (Admin Only)

The audit trail is visible only to authorized school administrators. It displays:

| Field | Description |
|---|---|
| Timestamp | UTC time of message |
| Student ID | Anonymized or pseudonymized identifier |
| Direction | Student → AI or AI → Student |
| Content | Full message text |
| Guardian Decision | `passed` / `blocked` |
| Block Reason | Category of safety concern (if blocked) |
| Session ID | Groups messages into conversations |

---

## 10. Responsive Breakpoints

| Token | Value | Description |
|---|---|---|
| `--bp-mobile` | `< 640px` | Single column, full-width chat |
| `--bp-tablet` | `640px – 1023px` | Chat with collapsible sidebar |
| `--bp-desktop` | `1024px – 1299px` | Chat with persistent sidebar |
| `--bp-wide` | `≥ 1300px` | Constrained to `--container-max` |

### Layout Behavior

| Breakpoint | Sidebar | Chat Width | Input Position |
|---|---|---|---|
| Mobile | Hidden (Sheet overlay) | `100vw` | Fixed bottom |
| Tablet | Collapsible (Sheet) | `100vw - sidebar` | Fixed bottom |
| Desktop | Persistent | `min(800px, 100%)` | Fixed bottom |
| Wide | Persistent | `800px` centered | Fixed bottom |

---

## 11. Dark Mode

Dark mode is supported as a system preference (`prefers-color-scheme: dark`) and manual toggle.

### Token Overrides in Dark Mode

| Token | Light | Dark |
|---|---|---|
| `--background` | Light blue-gray | Dark blue-purple |
| `--secondary-background` | White | Near-black |
| `--foreground` | Black | Light gray |
| `--ring` | Black | White |
| `--border` | Black | Black (unchanged) |
| `--main` | Blue (unchanged) | Blue (unchanged) |

**Key rule:** Borders remain black in dark mode. This is a deliberate neobrutalism choice — the hard black borders persist across themes, maintaining the visual language.

### Scrollbar Styling

| Mode | Track | Thumb |
|---|---|---|
| Light | `#ffffff` | `#000000` |
| Dark | `#1f1f1f` | `#e6e6e6` |

---

## 12. Voice & Tone

### 12.1 UI Copy Principles

| Principle | Example |
|---|---|
| **Friendly, not childish** | "What would you like to learn about?" — not "Hey buddy! What's up??" |
| **Clear, not verbose** | "Send" — not "Click here to send your message" |
| **Encouraging, not pressuring** | "Try asking something else!" — not "You must change your question" |
| **Honest, not scary** | "I can't help with that topic." — not "WARNING: Content violation detected" |

### 12.2 Standard UI Strings

| Context | Text |
|---|---|
| Chat placeholder | "Ask me anything..." |
| Empty state | "Start a conversation to begin learning!" |
| AI typing | "Thinking..." |
| Input blocked | "I can't help with that topic. Try asking about something else!" |
| Output blocked | "Let me try a different way to answer that." |
| Network error | "Something went wrong. Please try again." |
| Session expired | "Your session has ended. Please log in again." |
| Login greeting | "Welcome back, [first name]!" |

### 12.3 Guardian Block Messages

Block messages should vary to feel natural. Maintain a pool of 3-5 variants per block category:

```
General:
- "I can't help with that topic. Try asking about something else!"
- "That's not something I can discuss. What else are you curious about?"
- "Let's talk about something different. What are you studying today?"

Redirect:
- "I'm best at helping with schoolwork and learning. What subject are you working on?"
- "How about we explore a fun topic? I know a lot about science, history, and math!"
```

---

## Appendix A: CSS Variable Reference

Complete `globals.css` variable block for implementation:

```css
:root {
  /* Geometry */
  --border-radius: 5px;
  --box-shadow-x: 4px;
  --box-shadow-y: 4px;
  --reverse-box-shadow-x: -4px;
  --reverse-box-shadow-y: -4px;
  --shadow: var(--box-shadow-x) var(--box-shadow-y) 0px 0px var(--border);

  /* Typography */
  --heading-font-weight: 700;
  --base-font-weight: 500;

  /* Layout */
  --spacing-container: 1300px;

  /* Colors — Light */
  --background: oklch(93.46% 0.02 254.32);
  --secondary-background: oklch(100% 0 0);
  --foreground: oklch(0% 0 0);
  --main: oklch(67.47% 0.11 259.61);
  --main-foreground: oklch(0% 0 0);
  --border: oklch(0% 0 0);
  --ring: oklch(0% 0 0);
  --overlay: oklch(0% 0 0 / 0.8);

  /* Semantic */
  --success: oklch(79.76% 0.2044 153.08);
  --warning: oklch(86.03% 0.176 92.36);
  --danger: oklch(67.28% 0.2147 24.22);
  --info: oklch(67.47% 0.11 259.49);
}

.dark {
  --background: oklch(29.12% 0.04 270.86);
  --secondary-background: oklch(23.93% 0 0);
  --foreground: oklch(92.49% 0 0);
  --main-foreground: oklch(0% 0 0);
  --border: oklch(0% 0 0);
  --ring: oklch(100% 0 0);
}
```

---

## Appendix B: Component Checklist

Pre-launch verification for every component:

- [ ] Uses `border-2 border-border` on all interactive/container elements
- [ ] Uses `rounded-base` (5px) for border radius
- [ ] Uses `shadow-shadow` where specified
- [ ] Implements hover press interaction where specified
- [ ] Uses `font-base` (500) for body text, `font-heading` (700) for headings
- [ ] Has `focus-visible` ring style for keyboard users
- [ ] Meets WCAG 2.2 AA contrast ratios
- [ ] Touch targets ≥ 44×44px
- [ ] Works at 200% zoom without overflow
- [ ] Respects `prefers-reduced-motion`
- [ ] Dark mode tokens applied correctly
- [ ] Screen reader tested (VoiceOver / NVDA)
- [ ] No blocked content leaks through in any state

---

## Appendix C: References

- [neobrutalism.dev](https://www.neobrutalism.dev/) — Component library
- [W3C Design Tokens Format Module 2025.10](https://www.designtokens.org/tr/drafts/format/) — Token specification
- [WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/) — Accessibility guidelines
- [FTC COPPA Rule (2025 Amendment)](https://www.ftc.gov/business-guidance/resources/complying-coppa-frequently-asked-questions) — Child privacy compliance
- [Radix UI](https://www.radix-ui.com/) — Accessible component primitives
- [shadcn/ui](https://ui.shadcn.com/) — Component architecture base
- [Lucide Icons](https://lucide.dev/) — Icon system
- [DM Sans](https://fonts.google.com/specimen/DM+Sans) — Primary typeface

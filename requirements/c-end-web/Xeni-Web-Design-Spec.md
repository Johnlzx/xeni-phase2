# Xeni Web — Design Specification

> Version: 1.0.0 | Status: Draft
> Style System: Warm Minimal — Manus-inspired AI-native interface
> Component Base: shadcn/ui + Tailwind CSS v4
> Compliance: WCAG 2.2 AA | GDPR-aware UI patterns
> Companion: [[c-end-web-strategy.md]] | [[Xeni-User-Stories-Complete.md]]

---

## Table of Contents

1. [Design Philosophy](#1-design-philosophy)
2. [Design Principles](#2-design-principles)
3. [Design Tokens](#3-design-tokens)
   - 3.1 Color System
   - 3.2 Typography
   - 3.3 Spacing & Layout
   - 3.4 Borders & Dividers
   - 3.5 Shadows & Elevation
   - 3.6 Border Radius
   - 3.7 Motion & Animation
4. [Semantic Token Mapping](#4-semantic-token-mapping)
5. [Information Architecture](#5-information-architecture)
6. [Page Specification](#6-page-specification)
7. [Component Specification](#7-component-specification)
8. [Interaction Patterns](#8-interaction-patterns)
9. [Iconography & Illustration](#9-iconography--illustration)
10. [Accessibility (WCAG 2.2 AA)](#10-accessibility-wcag-22-aa)
11. [Responsive Breakpoints](#11-responsive-breakpoints)
12. [Dark Mode](#12-dark-mode)
13. [Voice & Tone](#13-voice--tone)

---

## 1. Design Philosophy

### 1.1 Style Definition: Warm Minimal

Xeni Web adopts **Warm Minimal** — a design language rooted in the contemporary AI-native interface aesthetic (ref: Manus, ChatGPT, Notion), adapted with Xeni's brand warmth. It is defined by:

- **Extreme restraint.** Near-monochromatic warm neutrals with a single brand accent. No decoration for decoration's sake.
- **Conversational centrality.** The AI chat prompt is the hero — the interface exists to serve the conversation.
- **Generous breathing.** Abundant whitespace, centered layouts, and low information density create focus and calm.
- **Flat with borders.** Elevation communicated through subtle 1px borders, not shadows. Shadows reserved for floating elements only.
- **Professional warmth.** Warm grays (`#F5F5F2` not `#F0F0F0`) and amber accents prevent clinical coldness without sacrificing authority.

### 1.2 What This Is

| Attribute | Expression |
|---|---|
| Backgrounds | Warm off-white `#F5F5F2` + pure white `#FFFFFF` cards |
| Borders | 1px solid, light warm gray — separation without weight |
| Colors | Near-monochromatic neutrals + single amber accent |
| Corners | Generously rounded (12-16px cards, full-round pills) |
| Typography | Clean sans-serif, light hero headings, medium body |
| Layout | Centered single-column with narrow icon sidebar |
| Density | Low — one idea per viewport fold |

### 1.3 What This Is Not

- Not neobrutalist — no thick black borders, no hard shadows, no heavy press interactions
- Not glassmorphic — no frosted blur, no translucency
- Not data-dense — this is an immigrant's companion, not a solicitor's dashboard
- Not cold — warm grays and amber prevent the sterile feeling of pure white minimal

### 1.4 Relationship to Mobile App Design

| Dimension | Mobile App (Tripsy-inspired) | Web (Manus-inspired) |
|---|---|---|
| Layout model | Tab bar, full-width cards, gesture navigation | Centered column, icon sidebar, scroll navigation |
| Color system | Deep Navy `#0E4369` + Warm Amber `#D4883C` | Shared — same brand colors, adapted for web surfaces |
| Information density | iOS card stacks, moderate density | Lower density, more breathing room |
| Interaction | Touch-first, swipe, drag | Click/keyboard, hover states |
| Chat paradigm | Floating overlay | First-class centered experience |

The brand palette and semantic colors are **shared** between mobile and web. The layout, interaction patterns, and density are platform-native.

---

## 2. Design Principles

| Priority | Principle | Description |
|---|---|---|
| P1 | **Trust & Safety First** | Immigration data is deeply personal. Every pixel should communicate "your data is safe." Encryption badges, privacy copy, and calm colors over alarm colors. |
| P2 | **Conversation as Interface** | The AI chat is the primary interaction. Dashboard is secondary. Prompt area is always the visual hero. |
| P3 | **Zero-Friction Entry** | Free tools require zero registration. Progressive disclosure — provide value before asking for commitment. |
| P4 | **Clarity Over Cleverness** | Immigration terms are already confusing. UI copy in plain language. No jargon without explanation. |
| P5 | **Calm Urgency** | Visa deadlines are real, but the UI should guide, not alarm. Blue countdowns, not red alarms. Only escalate visual urgency at critical thresholds. |
| P6 | **Bilingual by Default** | Chinese-English dual display for immigration terminology. Body copy follows user language preference. |

---

## 3. Design Tokens

### 3.1 Color System

#### 3.1.1 Core Palette

| Token | Light Mode | Dark Mode | Usage |
|---|---|---|---|
| `--background` | `#F5F5F2` | `#1A1A1E` | Page background (warm off-white) |
| `--surface` | `#FFFFFF` | `#242428` | Card / input / panel surfaces |
| `--surface-secondary` | `#F9F9F7` | `#2A2A2E` | Subtle card variants, sample prompt cards |
| `--sidebar-bg` | `#F0F0EC` | `#1E1E22` | Sidebar background (slightly darker warm gray) |
| `--foreground` | `#1A1A1A` | `#EBEBEB` | Primary text |
| `--foreground-secondary` | `#6B7280` | `#9CA3AF` | Secondary text, timestamps, labels |
| `--foreground-tertiary` | `#9CA3AF` | `#6B7280` | Placeholders, disabled text, metadata |
| `--border` | `#E5E5E0` | `#3A3A3E` | Default border color |
| `--border-subtle` | `#EBEBEB` | `#333338` | Lighter border for nested elements |
| `--ring` | `#0E4369` | `#5BA3D9` | Focus ring |
| `--overlay` | `rgba(0,0,0,0.5)` | `rgba(0,0,0,0.7)` | Modal overlay |

#### 3.1.2 Brand Colors

Inherited from Xeni brand system (shared with mobile).

| Token | Value | Usage |
|---|---|---|
| `--brand-primary` | `#0E4369` (Deep Navy) | Primary CTA, selected states, links, focus rings |
| `--brand-primary-hover` | `#1A5A8A` | Primary hover state |
| `--brand-primary-light` | `#EBF3FA` | Primary tint backgrounds (selected pill bg, info card bg) |
| `--brand-secondary` | `#D4883C` (Warm Amber) | Send button, milestone celebrations, warm CTAs |
| `--brand-secondary-hover` | `#E6A45C` | Secondary hover state |
| `--brand-secondary-light` | `#FEF3E7` | Secondary tint background |

#### 3.1.3 Status Colors

| Token | Value | Usage |
|---|---|---|
| `--color-safe` | `#22C55E` | Requirement met, visa valid, documents verified |
| `--color-caution` | `#F59E0B` | Approaching threshold, expiring soon |
| `--color-alert` | `#EF4444` | Expired, critical threshold, urgent (used sparingly) |
| `--color-info` | `#3B82F6` | In progress, informational |
| `--color-muted` | `#D1D5DB` | Inactive, future steps, disabled |

#### 3.1.4 Color Usage Ratio

| Ratio | Color | Usage |
|---|---|---|
| 70% | `#FFFFFF` / `#F5F5F2` (Warm Neutrals) | Backgrounds, surfaces, whitespace |
| 20% | `#1A1A1A` / `#6B7280` (Text Grays) | Text hierarchy, borders, icons |
| 7% | `#0E4369` (Deep Navy) | Primary actions, selected states, links |
| 3% | `#D4883C` (Warm Amber) | Send button, celebrations, accent highlights |

### 3.2 Typography

**Primary Font Family:** Inter

**Fallback Stack:** `'Inter', system-ui, -apple-system, 'Segoe UI', sans-serif`

**CJK Stack:** `'Inter', 'PingFang SC', 'Microsoft YaHei', sans-serif`

#### 3.2.1 Type Scale

| Level | Size | Line Height | Weight | Usage |
|---|---|---|---|---|
| Hero | `40px` / `2.5rem` | `1.2` | 300 (Light) | Landing hero heading — "What can I help with?" |
| H1 | `30px` / `1.875rem` | `1.25` | 600 (Semibold) | Page titles |
| H2 | `22px` / `1.375rem` | `1.3` | 600 (Semibold) | Section headings |
| H3 | `18px` / `1.125rem` | `1.35` | 600 (Semibold) | Card titles, subsection headings |
| Body | `15px` / `0.9375rem` | `1.6` | 400 (Regular) | Default body text, chat messages |
| Body Emphasis | `15px` / `0.9375rem` | `1.6` | 500 (Medium) | Emphasized text, labels |
| Small | `14px` / `0.875rem` | `1.5` | 400 (Regular) | Section labels, card descriptions |
| Small Emphasis | `14px` / `0.875rem` | `1.5` | 600 (Semibold) | Section title labels ("Sample prompts") |
| Caption | `13px` / `0.8125rem` | `1.5` | 400 (Regular) | Timestamps, metadata |
| Overline | `12px` / `0.75rem` | `1.5` | 500 (Medium) | Badge text, tag text, status labels |

#### 3.2.2 Key Typographic Decisions

- **Hero heading uses Light (300) weight** — this creates the signature Manus-like elegance, where the heading feels open and breathable rather than bold and commanding
- **Body text at 15px** — one step above browser default 16px readability while maintaining the refined, slightly compact feel of the reference
- **Section labels use Semibold Small** at reduced opacity or secondary color — quiet hierarchy

### 3.3 Spacing & Layout

#### 3.3.1 Spacing Scale

Based on a **4px base unit**.

| Token | Value | Usage |
|---|---|---|
| `--space-1` | `4px` | Tight internal gaps |
| `--space-2` | `8px` | Icon gaps, compact padding |
| `--space-3` | `12px` | Input internal padding, small gaps |
| `--space-4` | `16px` | Card internal padding, element gaps |
| `--space-5` | `20px` | Standard section padding |
| `--space-6` | `24px` | Card padding (large), section spacing |
| `--space-8` | `32px` | Section separation |
| `--space-10` | `40px` | Major section gaps |
| `--space-12` | `48px` | Hero-to-content spacing |
| `--space-16` | `64px` | Page-level vertical rhythm |
| `--space-20` | `80px` | Hero top padding |

#### 3.3.2 Layout Constraints

| Token | Value | Usage |
|---|---|---|
| `--container-max` | `1200px` | Maximum content width |
| `--content-max` | `720px` | Centered content column (prompt, dashboard) |
| `--sidebar-width` | `52px` | Icon-only sidebar (collapsed) |
| `--sidebar-width-expanded` | `260px` | Expanded sidebar (conversation history) |
| `--chat-input-max` | `680px` | Chat input area max width |
| `--topbar-height` | `56px` | Top navigation bar |

#### 3.3.3 Layout Pattern

```
┌──────────────────────────────────────────────────────┐
│ [≡] ──────────────── Xeni ──── [✦ Credits] [Avatar] │ ← Topbar (56px)
├──┬───────────────────────────────────────────────────┤
│  │                                                    │
│ 🏠│           ┌──────────────────────┐                │
│ 💬│           │                      │                │
│ 📊│           │   Content Column     │                │
│ 📁│           │   (max-720px)        │                │
│  │           │   centered           │                │
│  │           │                      │                │
│  │           └──────────────────────┘                │
│ ⚙│                                                    │
├──┴───────────────────────────────────────────────────┤
│           ← Sidebar (52px, icon-only)                 │
└──────────────────────────────────────────────────────┘
```

### 3.4 Borders & Dividers

| Token | Value | Usage |
|---|---|---|
| `--border-width` | `1px` | All borders — no 2px, no thick lines |
| `--border-style` | `solid` | Consistent |
| `--border-color` | `var(--border)` | Default warm gray |
| `--divider` | `1px solid var(--border)` | Section dividers, sidebar separator |

**Rule:** Borders are the primary means of visual separation. They are thin (1px), warm gray, and unobtrusive. Borders should feel like gentle suggestions, not walls.

### 3.5 Shadows & Elevation

Shadows are minimal — used only for floating/overlay elements, never for resting cards.

| Token | Value | Usage |
|---|---|---|
| `--shadow-none` | `none` | Resting cards (border-only) |
| `--shadow-sm` | `0 1px 2px rgba(0,0,0,0.04)` | Input fields (subtle depth hint) |
| `--shadow-md` | `0 4px 12px rgba(0,0,0,0.08)` | Dropdowns, popovers, floating chat |
| `--shadow-lg` | `0 8px 24px rgba(0,0,0,0.12)` | Modals, dialogs |
| `--shadow-xl` | `0 12px 40px rgba(0,0,0,0.16)` | Full-screen overlays |

**Rule:** Resting cards and surfaces use `border` only, never shadow. Shadow appears only when an element floats above the surface (dropdowns, modals, tooltips).

### 3.6 Border Radius

| Token | Value | Tailwind | Usage |
|---|---|---|---|
| `--radius-sm` | `8px` | `rounded-lg` | Small elements, thumbnails, image crops |
| `--radius-md` | `12px` | `rounded-xl` | Buttons, inputs, small cards |
| `--radius-lg` | `16px` | `rounded-2xl` | Content cards, dialogs, panels |
| `--radius-pill` | `9999px` | `rounded-full` | Pills, tags, status badges |
| `--radius-circle` | `50%` | `rounded-full` | Avatars, send button, icon buttons |

**Rule:** Generously rounded. No sharp corners on any interactive or container element. The warm roundedness reinforces the approachable personality.

### 3.7 Motion & Animation

#### 3.7.1 Transition Defaults

| Property | Duration | Easing | Usage |
|---|---|---|---|
| Color / background | `150ms` | `ease-out` | Hover states, focus states |
| Opacity | `200ms` | `ease-out` | Fade in/out |
| Transform | `200ms` | `cubic-bezier(0.4, 0, 0.2, 1)` | Slide transitions |
| Layout (height) | `250ms` | `ease-in-out` | Expand/collapse |

#### 3.7.2 Chat Animations

| Animation | Duration | Easing | Description |
|---|---|---|---|
| Message appear | `300ms` | `ease-out` | Fade up (translateY: 8px → 0, opacity: 0 → 1) |
| Typing indicator | `1.4s` loop | `ease-in-out` | Three dots, sequential pulse |
| Streaming text | per-character | `linear` | Token-by-token text reveal |
| Sidebar expand | `200ms` | `ease-in-out` | Width transition 52px → 260px |

#### 3.7.3 Page Transitions

| Transition | Duration | Effect |
|---|---|---|
| Route change | `200ms` | Crossfade (opacity) |
| Tool → Dashboard | `300ms` | Slide up + fade |
| Modal open | `250ms` | Scale(0.96 → 1) + fade |
| Modal close | `150ms` | Fade out (faster close than open) |

#### 3.7.4 Motion Accessibility

All animations MUST respect `prefers-reduced-motion: reduce`:
- Replace slide/scale with simple opacity
- Reduce all durations to ≤50ms or use instant toggle
- Typing indicator becomes static "Thinking..." text

---

## 4. Semantic Token Mapping

```css
@theme inline {
  /* Surfaces */
  --color-background:           var(--background);
  --color-surface:              var(--surface);
  --color-surface-secondary:    var(--surface-secondary);
  --color-sidebar:              var(--sidebar-bg);

  /* Text */
  --color-foreground:           var(--foreground);
  --color-foreground-secondary: var(--foreground-secondary);
  --color-foreground-tertiary:  var(--foreground-tertiary);

  /* Brand */
  --color-primary:              var(--brand-primary);
  --color-primary-hover:        var(--brand-primary-hover);
  --color-primary-light:        var(--brand-primary-light);
  --color-secondary:            var(--brand-secondary);
  --color-secondary-hover:      var(--brand-secondary-hover);
  --color-secondary-light:      var(--brand-secondary-light);

  /* Borders */
  --color-border:               var(--border);
  --color-border-subtle:        var(--border-subtle);
  --color-ring:                 var(--ring);
  --color-overlay:              var(--overlay);

  /* Status */
  --color-safe:                 var(--color-safe);
  --color-caution:              var(--color-caution);
  --color-alert:                var(--color-alert);
  --color-info:                 var(--color-info);
  --color-muted:                var(--color-muted);

  /* Shadows */
  --shadow-sm:                  var(--shadow-sm);
  --shadow-md:                  var(--shadow-md);
  --shadow-lg:                  var(--shadow-lg);

  /* Radius */
  --radius-sm:                  8px;
  --radius-md:                  12px;
  --radius-lg:                  16px;
}
```

---

## 5. Information Architecture

### 5.1 Sitemap

```
Xeni Web
│
├── 🌐 Public (no auth)
│   ├── / ─────────────── Landing + Hero
│   ├── /countdown ────── Visa Countdown Calculator
│   ├── /calculator ───── Absence Day Calculator
│   └── /ask ──────────── Ask Xeni (AI Immigration Q&A)
│
├── 🔐 Authenticated
│   ├── /chat ─────────── Xeni AI (full-screen conversational)
│   │   └── Onboarding conversation (first-time)
│   ├── /dashboard ────── Status Overview
│   │   ├── Visa Status Card
│   │   ├── Absence Day Tracker
│   │   ├── Action Items
│   │   └── Evidence Grid (P1)
│   ├── /journey ──────── Pathway Visualization (P1)
│   ├── /vault ────────── Document Vault (P1)
│   └── /profile ──────── Personal Settings
│
└── 🧭 Navigation
    ├── Sidebar (icon-only, left)
    ├── Topbar (brand + user)
    └── Floating Chat Button (on non-chat pages)
```

### 5.2 Navigation Model

**Sidebar (Left, Icon-only, 52px)**

```
┌──┐
│🏠│ ← Landing / Dashboard
│💬│ ← Chat
│📊│ ← Journey (P1)
│📁│ ← Vault (P1)
│  │
│  │ (spacer)
│  │
│⚙ │ ← Settings / Profile
└──┘
```

- Icons only — no text labels (hover tooltip for accessibility)
- Active state: icon color changes to `--brand-primary`, subtle left border accent
- Icons: `20px`, Lucide icon set, `1.5px` stroke
- The sidebar can expand to `260px` on hover/click to show conversation history (chat section)

**Topbar (Top, 56px)**

```
┌──────────────────────────────────────────────────┐
│ [≡ Sidebar toggle]   ✨ Xeni    [🔔] [Avatar ▾] │
└──────────────────────────────────────────────────┘
```

- Left: Sidebar toggle (mobile) or empty (desktop — sidebar always visible)
- Center: "Xeni" logotype + sparkle icon
- Right: Notification bell + User avatar (circular, `32px`, `--brand-secondary` background with white initial)

---

## 6. Page Specification

### 6.1 Landing Page (`/`)

The unauthenticated home page — serves as the entry point and gateway to free tools.

```
┌──────────────────────────────────────────────────────┐
│                    ✨ Xeni                            │
│                                                       │
│                                                       │
│                                                       │
│         What can I help with your                     │
│              immigration journey?                     │
│                                                       │
│    ┌──────────────────────────────────────────┐       │
│    │ Ask me anything about UK immigration...  │       │
│    │                                          │       │
│    │ [📎] [⚙]           [Slides ▾] [🔶 Send] │       │
│    └──────────────────────────────────────────┘       │
│                                                       │
│    Sample questions                                   │
│    ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐  │
│    │ Skilled  │ │ ILR     │ │ Absence │ │ Visa    │  │
│    │ Worker   │ │ require-│ │ day     │ │ expiry  │  │
│    │ salary?  │ │ ments?  │ │ limit?  │ │ rules?  │  │
│    └─────────┘ └─────────┘ └─────────┘ └─────────┘  │
│                                                       │
│    Free tools                                         │
│    ┌───────────────────┐ ┌───────────────────┐        │
│    │ 🛂 Visa Countdown │ │ ✈️  Absence Day   │        │
│    │    Calculator     │ │    Calculator     │        │
│    └───────────────────┘ └───────────────────┘        │
│                                                       │
│    ────────────────────────────────────────────        │
│    🔒 Your data is encrypted. We never share          │
│    your information.              [Sign up free →]    │
└──────────────────────────────────────────────────────┘
```

**Key specs:**
- Hero heading: `font-size: 40px; font-weight: 300;` — light, elegant
- Prompt card: `border: 1px solid var(--border); border-radius: 16px; background: var(--surface);`
- Sample question cards: `background: var(--surface-secondary); border: 1px solid var(--border-subtle); border-radius: 12px;`
- Tool cards: Same pattern, with icon + title + brief description
- Bottom trust bar: Lock icon + privacy message + CTA
- Send button: Circle, `36px`, `background: var(--brand-secondary);`, white arrow icon

### 6.2 Ask Xeni (`/ask`)

Full-screen AI Q&A — the primary acquisition funnel. Available without login.

```
┌──────────────────────────────────────────────────────┐
│ ✨ Xeni                                  [Sign in]   │
├──────────────────────────────────────────────────────┤
│                                                       │
│    ┌──────────────────────────────────────────┐       │
│    │ 🤖 Based on SOC Code 2134 (Software     │       │
│    │    Developer), the minimum salary for    │       │
│    │    Skilled Worker visa is:               │       │
│    │                                          │       │
│    │    General: £42,100/yr                   │       │
│    │    New Entrant (70%): £29,470/yr         │       │
│    │                                          │       │
│    │    Source: Immigration Rules Appendix     │       │
│    │    Skilled Worker (Feb 2026)             │       │
│    │    ⚖️  This is not legal advice          │       │
│    └──────────────────────────────────────────┘       │
│                                                       │
│    ┌──────────────────────────────────────────┐       │
│    │ 👤 Can I apply for ILR with this salary? │       │
│    └──────────────────────────────────────────┘       │
│                                                       │
│    ┌──────────────────────────────────────────┐       │
│    │ 🤖 To give you a personalised answer,    │       │
│    │    I'd need to know more about your      │       │
│    │    situation — visa start date, absence   │       │
│    │    days, etc.                            │       │
│    │                                          │       │
│    │    ⚡ Sign up free to track your status   │       │
│    │    and get personalised guidance.         │       │
│    │    [Create Free Account →]               │       │
│    └──────────────────────────────────────────┘       │
│                                                       │
│  ┌────────────────────────────────────────────────┐   │
│  │ Ask a follow-up question...         [🔶 Send]  │   │
│  └────────────────────────────────────────────────┘   │
│                                                       │
│  🔒 Anonymous. No login required. 3 free questions.   │
└──────────────────────────────────────────────────────┘
```

**Key specs:**
- AI messages: `background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 20px;`
- User messages: `background: var(--brand-primary); color: white; border-radius: 16px; padding: 16px; float: right;`
- Legal disclaimer: `font-size: 13px; color: var(--foreground-tertiary);` with ⚖️ prefix
- Conversion CTA card: Blue tint background `var(--brand-primary-light)`, embedded within AI response
- Free question limit: Shown in footer as subtle counter (e.g., "2 of 3 free questions used")
- Input area: Fixed to bottom, `max-width: var(--chat-input-max)`, centered

### 6.3 Visa Countdown (`/countdown`)

```
┌──────────────────────────────────────────────────────┐
│                                                       │
│         🛂 UK Visa Countdown                          │
│                                                       │
│    ┌──────────────────────────────────────────┐       │
│    │                                          │       │
│    │  Visa type                               │       │
│    │  ┌──────────────────────────────────┐    │       │
│    │  │ Skilled Worker Visa          [▾] │    │       │
│    │  └──────────────────────────────────┘    │       │
│    │                                          │       │
│    │  Expiry date                             │       │
│    │  ┌────┐  ┌────┐  ┌──────┐               │       │
│    │  │ 14 │  │ 06 │  │ 2027 │               │       │
│    │  └────┘  └────┘  └──────┘               │       │
│    │                                          │       │
│    │          ┌─────────────────┐             │       │
│    │          │                 │             │       │
│    │          │    462 days     │             │       │
│    │          │    remaining    │             │       │
│    │          │                 │             │       │
│    │          └─────────────────┘             │       │
│    │                                          │       │
│    │  ━━━━━━━━━━━━━━━░░░░░░░  62%            │       │
│    │                                          │       │
│    │  ⚡ Get smart reminders at 6mo, 3mo,     │       │
│    │     and 30 days before expiry            │       │
│    │  [Create Free Account →]                 │       │
│    │                                          │       │
│    └──────────────────────────────────────────┘       │
│                                                       │
└──────────────────────────────────────────────────────┘
```

**Key specs:**
- Days remaining: `font-size: 48px; font-weight: 700; color: var(--brand-primary);`
- Progress bar: `height: 6px; border-radius: 3px; background: var(--border);` track, `background: var(--brand-primary);` fill
- Select input: `border: 1px solid var(--border); border-radius: 12px; height: 44px;`
- CTA section: Subtle divider above, lightning bolt emoji, brand-primary-light background

### 6.4 Dashboard (`/dashboard`)

Post-login overview. Centered column, card-based.

```
┌──┬───────────────────────────────────────────────────┐
│  │                                                    │
│🏠│    Good morning, Zhongxin 👋                       │
│💬│    Your immigration journey is on track.            │
│📊│                                                    │
│📁│    ┌──────────────────────────────────────┐        │
│  │    │ 🛂 Skilled Worker Visa               │        │
│  │    │                                      │        │
│  │    │    462 days remaining                │        │
│  │    │    ━━━━━━━━━━━━░░░░░  62%            │        │
│  │    │                                      │        │
│  │    │    Expires: 14 Jun 2027              │        │
│  │    └──────────────────────────────────────┘        │
│  │                                                    │
│  │    ┌──────────────────────────────────────┐        │
│  │    │ ✈️  Absence Days (rolling 12 months)  │        │
│  │    │                                      │        │
│  │    │    36 / 180 days used                │        │
│  │    │    ━━━░░░░░░░░░░░░░  20%  ✅ Safe    │        │
│  │    │                                      │        │
│  │    │    [+ Log a trip]                    │        │
│  │    └──────────────────────────────────────┘        │
│  │                                                    │
│  │    Action Items                                    │
│  │    ┌──────────────────────────────────────┐        │
│  │    │ ⚠️  Upload English test certificate   │        │
│  │    │ 📋  Confirm current salary            │        │
│  │    └──────────────────────────────────────┘        │
│  │                                                    │
│⚙ │    💬 Ask Xeni anything...            [🔶 Send]   │
└──┴───────────────────────────────────────────────────┘
```

**Key specs:**
- Greeting: `font-size: 22px; font-weight: 600;` with wave emoji
- Status cards: `background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 24px;`
- No shadows on cards — border-only separation
- Action items: Left colored bar (4px, status color) + text
- Floating chat input: Fixed to bottom of viewport, same style as landing page prompt

---

## 7. Component Specification

### 7.1 Component Architecture

Built on [Radix UI](https://www.radix-ui.com/) primitives + [shadcn/ui](https://ui.shadcn.com/) structure, styled with Warm Minimal tokens.

### 7.2 Core Components

#### Prompt Input Card

The hero component — used on landing, /ask, and as floating input on dashboard.

```
┌──────────────────────────────────────────────────────┐
│ Ask me anything about UK immigration...               │
│                                                       │
│ [📎 Attach] [⚙ Tools]              [Model ▾] [🔶 ↑] │
└──────────────────────────────────────────────────────┘
```

```css
border: 1px solid var(--border);
border-radius: var(--radius-lg);   /* 16px */
background: var(--surface);
padding: 16px 20px;
min-height: 56px;
max-width: var(--chat-input-max);  /* 680px */
```

- Textarea: Auto-resizing, no visible border (border on outer card only)
- Toolbar: Bottom row, space-between layout
- Send button: `width: 36px; height: 36px; border-radius: 50%; background: var(--brand-secondary);` with white `↑` icon
- Placeholder: `color: var(--foreground-tertiary); font-size: 15px;`

#### Chat Message Bubble

**AI Message:**
```css
background: var(--surface);
border: 1px solid var(--border);
border-radius: var(--radius-lg);
padding: 20px;
max-width: 85%;
```

**User Message:**
```css
background: var(--brand-primary);
color: white;
border-radius: var(--radius-lg);
padding: 16px 20px;
max-width: 75%;
margin-left: auto;  /* right-aligned */
```

#### Status Card

```css
background: var(--surface);
border: 1px solid var(--border);
border-radius: var(--radius-lg);
padding: 24px;
/* NO shadow — border only */
```

Inner progress bar:
```css
.track { height: 6px; border-radius: 3px; background: var(--border); }
.fill  { height: 6px; border-radius: 3px; background: var(--brand-primary); }
```

#### Sample Prompt Card

```css
background: var(--surface-secondary);
border: 1px solid var(--border-subtle);
border-radius: var(--radius-md);  /* 12px */
padding: 16px;
cursor: pointer;
transition: border-color 150ms ease-out;
```
```css
:hover { border-color: var(--brand-primary); }
```

#### Pill / Tag

```css
/* Default */
border: 1px solid var(--border);
border-radius: var(--radius-pill);
padding: 4px 12px;
font-size: 13px;
font-weight: 500;
background: var(--surface);

/* Selected / Active */
border-color: var(--brand-primary);
background: var(--brand-primary-light);
color: var(--brand-primary);
```

#### Button

| Variant | Background | Border | Text | Hover |
|---|---|---|---|---|
| Primary | `--brand-primary` | none | white | `--brand-primary-hover` |
| Secondary | `--surface` | `1px solid --border` | `--foreground` | `--surface-secondary` bg |
| Ghost | transparent | none | `--foreground-secondary` | `--surface-secondary` bg |
| CTA (Amber) | `--brand-secondary` | none | white | `--brand-secondary-hover` |

All buttons: `border-radius: var(--radius-md); height: 40px; padding: 0 16px; font-weight: 500;`

#### Action Item

```
┌───┬──────────────────────────────────────────┐
│ ⚠ │ Upload English test certificate          │
│ ░ │ Required for ILR application             │
└───┴──────────────────────────────────────────┘
```

- Left bar: `width: 4px; border-radius: 2px;` with status color
- Icon: Status icon in matching color
- Title: `font-size: 15px; font-weight: 500;`
- Description: `font-size: 14px; color: var(--foreground-secondary);`

#### Avatar

```css
width: 32px;
height: 32px;
border-radius: 50%;
background: var(--brand-secondary);
color: white;
font-size: 14px;
font-weight: 600;
display: flex;
align-items: center;
justify-content: center;
```

### 7.3 Legal Disclaimer Component

Appears after every AI response.

```css
font-size: 13px;
color: var(--foreground-tertiary);
margin-top: 8px;
```

Content: `⚖️ This is not legal advice. For personalised guidance, consult a qualified immigration solicitor.`

---

## 8. Interaction Patterns

### 8.1 Hover States

- **Cards**: `border-color` transition to `--brand-primary` (150ms ease-out)
- **Buttons**: Background color shift (150ms ease-out)
- **Links**: Color shift + underline appear
- **No press/translate interactions** — this is not neobrutalism

### 8.2 Focus States

```css
:focus-visible {
  outline: 2px solid var(--ring);
  outline-offset: 2px;
}
```

### 8.3 Prompt Input Flow

1. User types in prompt area → textarea auto-expands
2. Send button activates (amber fill) when input is non-empty
3. On send → user message appears right-aligned → typing indicator appears
4. AI response streams token-by-token → disclaimer appends at end
5. If response suggests registration → inline CTA card in AI message

### 8.4 Free Tool → Registration Flow

```
User arrives at /countdown or /calculator or /ask
  → Uses tool freely (no login wall)
  → CTA appears contextually:
     - Countdown: "Get reminders before expiry"
     - Calculator: "Track automatically with your account"
     - Ask Xeni: "Sign up for personalised answers"
  → Click CTA → Modal sign-up (email/Google/Apple)
  → Post-signup → /chat for conversational Onboarding
  → Onboarding complete → /dashboard
```

### 8.5 Floating Chat Button

On non-chat pages (/dashboard, /journey, /vault), a floating button provides quick chat access:

```css
position: fixed;
bottom: 24px;
right: 24px;
width: 48px;
height: 48px;
border-radius: 50%;
background: var(--brand-primary);
color: white;
box-shadow: var(--shadow-md);
```

Click → expands to floating chat panel (400px wide, anchored bottom-right) or navigates to /chat on mobile.

### 8.6 Sidebar Expand/Collapse

- Default: 52px, icon-only
- Hover (desktop): Expands to 260px, shows labels + conversation history
- Click on icon: Navigates to page
- Mobile: Sidebar hidden, accessible via hamburger in topbar

---

## 9. Iconography & Illustration

### 9.1 Icon System

- **Library:** Lucide Icons
- **Default size:** `20px` inline, `24px` standalone
- **Stroke width:** `1.5px` — thinner than default for elegance
- **Color:** `currentColor`

### 9.2 Key Icons

| Context | Icon (Lucide) | Size |
|---|---|---|
| Home / Dashboard | `Home` | `20px` |
| Chat | `MessageCircle` | `20px` |
| Journey | `Route` or `Map` | `20px` |
| Vault / Documents | `FolderLock` | `20px` |
| Settings | `Settings` | `20px` |
| Send message | `ArrowUp` | `16px` |
| Attach file | `Paperclip` | `16px` |
| Notification | `Bell` | `20px` |
| Lock / Security | `Shield` | `16px` |
| Visa | `CreditCard` or `FileCheck` | `20px` |
| Travel / Absence | `Plane` | `20px` |
| Safe status | `CircleCheck` | `16px` |
| Warning status | `AlertTriangle` | `16px` |
| External link | `ArrowUpRight` | `14px` |

### 9.3 Illustration Style

For empty states, onboarding, and error pages:

- **Style:** Flat, geometric, minimal line illustrations
- **Color:** Use only brand palette (`--brand-primary`, `--brand-secondary`, `--foreground-tertiary`)
- **Weight:** Consistent 1.5px stroke to match icon system
- **Mood:** Reassuring, warm — a person with a suitcase, a pathway, a shield
- No shadows on illustrations, no gradients, no 3D

---

## 10. Accessibility (WCAG 2.2 AA)

### 10.1 Color Contrast

| Element | Minimum Ratio | Verification |
|---|---|---|
| Body text on `--background` | 4.5:1 | `#1A1A1A` on `#F5F5F2` → 13.9:1 ✅ |
| Body text on `--surface` | 4.5:1 | `#1A1A1A` on `#FFFFFF` → 16.9:1 ✅ |
| Secondary text on `--surface` | 4.5:1 | `#6B7280` on `#FFFFFF` → 5.2:1 ✅ |
| Brand primary on white | 4.5:1 | `#0E4369` on `#FFFFFF` → 10.2:1 ✅ |
| White on brand primary | 4.5:1 | `#FFFFFF` on `#0E4369` → 10.2:1 ✅ |
| White on brand secondary | 3:1 (large) | `#FFFFFF` on `#D4883C` → 3.1:1 ✅ (large text/icon only) |

### 10.2 Keyboard Navigation

- Full tab navigation for all interactive elements
- Logical tab order: topbar → sidebar → main content → floating chat
- `Enter` / `Space` for buttons
- `Escape` for modals, dropdowns, floating chat
- Arrow keys for sidebar navigation, dropdown menus
- `Cmd/Ctrl + Enter` to send chat message

### 10.3 Screen Reader

- All images have descriptive `alt` text
- Form inputs have associated `<label>`
- ARIA live regions for:
  - New chat messages (`aria-live="polite"`)
  - Status changes (visa countdown updates)
  - Error states
- `aria-busy="true"` during AI response streaming
- Sidebar icons have `aria-label` descriptions

### 10.4 Text & Layout

- UI functional at 200% zoom without horizontal scroll
- Content reflows at 320px viewport width
- All touch/click targets ≥ 44×44px
- Error states identified by icon + text, never color alone

---

## 11. Responsive Breakpoints

| Token | Value | Description |
|---|---|---|
| `mobile` | `< 640px` | Full-width, no sidebar, bottom-fixed input |
| `tablet` | `640px – 1023px` | Collapsible sidebar (overlay), centered content |
| `desktop` | `1024px – 1399px` | Persistent sidebar (52px), centered content column |
| `wide` | `≥ 1400px` | Persistent sidebar, content constrained to `--content-max` |

### Layout Behavior

| Breakpoint | Sidebar | Content Width | Chat Input |
|---|---|---|---|
| Mobile | Hidden (hamburger) | `100vw - 32px` padding | Fixed bottom, full width |
| Tablet | Overlay (260px) | `min(720px, 100% - 32px)` | Fixed bottom, centered |
| Desktop | Persistent (52px) | `min(720px, 100% - 52px - 64px)` | Fixed bottom, centered |
| Wide | Persistent (52px) | `720px` centered | Fixed bottom, centered |

---

## 12. Dark Mode

System preference (`prefers-color-scheme: dark`) + manual toggle in settings.

### Token Overrides

| Token | Light | Dark |
|---|---|---|
| `--background` | `#F5F5F2` | `#1A1A1E` |
| `--surface` | `#FFFFFF` | `#242428` |
| `--surface-secondary` | `#F9F9F7` | `#2A2A2E` |
| `--sidebar-bg` | `#F0F0EC` | `#1E1E22` |
| `--foreground` | `#1A1A1A` | `#EBEBEB` |
| `--foreground-secondary` | `#6B7280` | `#9CA3AF` |
| `--border` | `#E5E5E0` | `#3A3A3E` |
| `--brand-primary` | `#0E4369` | `#5BA3D9` (lightened for dark bg contrast) |
| `--brand-secondary` | `#D4883C` | `#E6A45C` (lightened) |

**Key rule:** Borders remain visible in dark mode — they shift from warm light gray to cool dark gray, maintaining the border-driven separation model.

---

## 13. Voice & Tone

### 13.1 UI Copy Principles

| Principle | Example |
|---|---|
| **Plain, not legal** | "Days you've been outside the UK" — not "Aggregate absence computation" |
| **Calm, not alarming** | "Your visa expires in 90 days" — not "⚠️ URGENT: VISA EXPIRING" |
| **Helpful, not pushy** | "Create a free account to track this" — not "Sign up NOW before it's too late!" |
| **Honest, not vague** | "I can help with factual information, but for your specific case, a solicitor can give better advice" |
| **Warm, not robotic** | "Welcome back, Zhongxin 👋" — not "User authenticated successfully" |

### 13.2 Standard UI Strings

| Context | Text |
|---|---|
| Landing hero | "What can I help with your immigration journey?" |
| Chat placeholder | "Ask me anything about UK immigration..." |
| Empty dashboard | "Let's set up your immigration profile. It takes about 2 minutes." |
| AI typing | "Thinking..." |
| Legal disclaimer | "⚖️ This is not legal advice." |
| Free tool CTA | "Create a free account to track this automatically" |
| Visa status safe | "Your visa is valid. You're in good shape." |
| Visa status warning | "Your visa expires in X days. Consider starting your renewal." |
| Absence safe | "You're well within the limit. Safe to travel." |
| Absence warning | "Getting close to the limit. Plan trips carefully." |

### 13.3 Bilingual Terminology

Immigration terms displayed as "English (Chinese)" or vice versa depending on user language:

```
Indefinite Leave to Remain (永久居留)
Skilled Worker Visa (工作签证)
Certificate of Sponsorship (担保证明)
Life in the UK Test (英国生活常识考试)
```

---

## Appendix A: CSS Variable Reference

```css
:root {
  /* Surfaces */
  --background: #F5F5F2;
  --surface: #FFFFFF;
  --surface-secondary: #F9F9F7;
  --sidebar-bg: #F0F0EC;

  /* Text */
  --foreground: #1A1A1A;
  --foreground-secondary: #6B7280;
  --foreground-tertiary: #9CA3AF;

  /* Brand */
  --brand-primary: #0E4369;
  --brand-primary-hover: #1A5A8A;
  --brand-primary-light: #EBF3FA;
  --brand-secondary: #D4883C;
  --brand-secondary-hover: #E6A45C;
  --brand-secondary-light: #FEF3E7;

  /* Borders */
  --border: #E5E5E0;
  --border-subtle: #EBEBEB;
  --ring: #0E4369;
  --overlay: rgba(0, 0, 0, 0.5);

  /* Status */
  --color-safe: #22C55E;
  --color-caution: #F59E0B;
  --color-alert: #EF4444;
  --color-info: #3B82F6;
  --color-muted: #D1D5DB;

  /* Geometry */
  --radius-sm: 8px;
  --radius-md: 12px;
  --radius-lg: 16px;
  --radius-pill: 9999px;

  /* Shadows */
  --shadow-sm: 0 1px 2px rgba(0, 0, 0, 0.04);
  --shadow-md: 0 4px 12px rgba(0, 0, 0, 0.08);
  --shadow-lg: 0 8px 24px rgba(0, 0, 0, 0.12);

  /* Layout */
  --container-max: 1200px;
  --content-max: 720px;
  --sidebar-width: 52px;
  --sidebar-width-expanded: 260px;
  --chat-input-max: 680px;
  --topbar-height: 56px;

  /* Typography */
  --font-family: 'Inter', system-ui, -apple-system, 'Segoe UI', sans-serif;
  --font-family-cjk: 'Inter', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

.dark {
  --background: #1A1A1E;
  --surface: #242428;
  --surface-secondary: #2A2A2E;
  --sidebar-bg: #1E1E22;
  --foreground: #EBEBEB;
  --foreground-secondary: #9CA3AF;
  --foreground-tertiary: #6B7280;
  --border: #3A3A3E;
  --border-subtle: #333338;
  --ring: #5BA3D9;
  --brand-primary: #5BA3D9;
  --brand-primary-hover: #7BB8E4;
  --brand-primary-light: rgba(91, 163, 217, 0.15);
  --brand-secondary: #E6A45C;
  --brand-secondary-hover: #F0B87A;
  --brand-secondary-light: rgba(230, 164, 92, 0.15);
}
```

---

## Appendix B: Component Checklist

Pre-launch verification for every component:

- [ ] Uses `1px solid var(--border)` for separation (not shadow)
- [ ] Uses correct `--radius-*` token for border radius
- [ ] Resting cards have NO shadow
- [ ] Floating elements use appropriate `--shadow-*` token
- [ ] Text uses correct weight from type scale
- [ ] Has `:focus-visible` ring style
- [ ] Meets WCAG 2.2 AA contrast ratios
- [ ] Interactive targets ≥ 44×44px
- [ ] Works at 200% zoom
- [ ] Respects `prefers-reduced-motion`
- [ ] Dark mode tokens apply correctly
- [ ] Warm gray tones used (not cool/blue grays)
- [ ] Brand secondary (amber) used sparingly (≤3% of surface)
- [ ] Legal disclaimer appears on all AI responses

---

## Appendix C: References

- [Manus AI](https://manus.im) — Primary UI reference (warm minimal, AI-native layout)
- [shadcn/ui](https://ui.shadcn.com/) — Component architecture base
- [Radix UI](https://www.radix-ui.com/) — Accessible component primitives
- [Tailwind CSS v4](https://tailwindcss.com/) — Utility-first CSS framework
- [Lucide Icons](https://lucide.dev/) — Icon system
- [Inter](https://fonts.google.com/specimen/Inter) — Primary typeface
- [WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/) — Accessibility guidelines
- Xeni Mobile App Design Spec — Brand color system and semantic colors reference

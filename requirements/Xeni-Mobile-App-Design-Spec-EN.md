# Xeni Mobile App — UI Design Specification

> **Version**: 1.0.0 | **Status**: Draft
> **Created**: 2026-03-16
> **Design Reference**: Tripsy (Travel Management) — Layout style, information architecture, interaction paradigms
> **Companion**: [[Immigration OS — Product Design Document]] | [[C2C User Story Collection]]
> **Positioning**: Consumer-facing immigration management App for visa applicants (iOS-first)

---

## Table of Contents

1. [Design Philosophy](#1-design-philosophy)
2. [Design Principles](#2-design-principles)
3. [Visual System](#3-visual-system)
4. [Information Architecture](#4-information-architecture)
5. [Core Page Design](#5-core-page-design)
6. [Component Specification](#6-component-specification)
7. [Interaction Patterns](#7-interaction-patterns)
8. [Empty States & Onboarding](#8-empty-states--onboarding)
9. [Notification & Reminder System](#9-notification--reminder-system)
10. [Dark Mode](#10-dark-mode)
11. [Accessibility](#11-accessibility)
12. [Appendix](#12-appendix)

---

## 1. Design Philosophy

### 1.1 Core Metaphor

**Tripsy is to Travel as Xeni is to Immigration**

Tripsy organizes each trip as a Trip entity, managing flights, itineraries, documents, and expenses around it. Xeni organizes the immigration lifecycle as a **Journey**, managing visa status, key milestones, documents, and reminders around the immigration goal.

| Tripsy Concept | Xeni Equivalent | Description |
|---------------|----------------|-------------|
| Trip | Journey | The complete path from current visa to goal (ILR/Citizenship) |
| Flight | Visa | Current and historical visas held |
| Itinerary | Pathway | Nodes/milestones along the immigration route |
| Documents | Evidence | Passport, IELTS, bank statements, and other supporting documents |
| Expenses | Costs | Visa fees, IHS, solicitor fees, and other expense tracking |
| Guests | Family | Spouse, children, and other linked applicants |

### 1.2 Design Character

Inheriting Tripsy's design character — **Warm, Reassuring, Organized**:

- **Warm**: Immigration is a major life decision. The app should feel like a trustworthy friend, not a cold tool
- **Reassuring**: Through clear progress indicators, visualized pathways, and timely reminders, eliminate the anxiety and uncertainty in the immigration process
- **Organized**: Break down the complex immigration process into step-by-step manageable goals

### 1.3 Differentiation from B-side Design

| Dimension | B-side (Solicitor Dashboard) | C-side (Immigrant App) |
|-----------|-------|--------|
| Style | Professional, data-dense, efficiency-first | Warm, guided, emotional |
| Information Density | High (tables, forms, multi-column layouts) | Low (cards, whitespace, progressive disclosure) |
| Color | Functional colors (grey/white/blue) | Theme colors + dynamic backgrounds (ref: Tripsy per-trip personalized colors) |
| Interaction | Desktop-first, keyboard-driven | Mobile-first, gesture-driven |
| Tone | Legal terminology | Plain language, 5th-grade reading level |

---

## 2. Design Principles

| Priority | Principle | Description | Example |
|----------|-----------|-------------|---------|
| P1 | **Safety & Reassurance First** | Immigration data involves personal privacy and legal status. Every screen should convey "your data is safe, your progress is clear" | Visa expiry countdown uses calm blue instead of alarm red |
| P2 | **Progressive Guidance** | Don't request all information at once; guide step-by-step as needed | Onboarding collects only 4 fields, details filled progressively later |
| P3 | **At-a-Glance Clarity** | Core status information visible on first screen without deep navigation | Visa remaining days and next milestone always visible |
| P4 | **Bilingual Consistency** | Display terms in both languages side by side (immigration terminology specificity) | "Indefinite Leave to Remain (ILR)" not just "ILR" alone |
| P5 | **Emotional Design** | Provide positive feedback and celebration when milestones are reached | Show animation + encouraging copy when 1 year of residence is completed |
| P6 | **Minimal Disruption** | Notifications are precise and restrained, push only when truly important | Don't send "Remember to check the app", only send "Your visa expires in 90 days" |

---

## 3. Visual System

### 3.1 Color System

#### 3.1.1 Primary Palette

Inspired by Tripsy's warm orange, combined with split-complementary color theory, building a **Deep Navy–Warm Amber** dual-color system — deep navy conveys professionalism, stability, and trust; warm amber conveys warmth, hope, and call-to-action energy.

| Token | Value | Usage |
|-------|-------|-------|
| `--color-primary` | `#0E4369` (Deep Navy) | Brand color, core CTA, selected states, navigation bars |
| `--color-secondary` | `#D4883C` (Warm Amber) | Secondary emphasis, milestone celebrations, warm guidance, auxiliary CTA |
| `--color-primary-light` | `#1A5A8A` | Primary hover/pressed state, secondary links |
| `--color-secondary-light` | `#E6A45C` | Secondary hover/pressed state |
| `--color-surface` | `#FFFFFF` | Card/content panel backgrounds |
| `--color-background` | `#F5F5F2` | Page background (warm grey) |
| `--color-text-primary` | `#1A1A1A` | Primary text |
| `--color-text-secondary` | `#6B7280` | Secondary text, timestamps, labels |
| `--color-text-tertiary` | `#9CA3AF` | Lowest-level text, placeholders |

#### 3.1.2 Color Pairing Rationale

```
Hue Wheel

         210° ← Primary (#0E4369, Deep Navy)
          |
    240° ─┼─ 180°
          |
         30° ← Secondary (#D4883C, Warm Amber)

Relationship: Split-complementary
  - Primary hue ≈ 210° (Blue family)
  - True complement = 30° (pure orange)
  - Split-complement = 30° offset → #D4883C (Warm Amber, softer)

Contrast Verification:
  - #0E4369 on #FFFFFF → Ratio 10.2:1 ✅ (AAA)
  - #D4883C on #FFFFFF → Ratio 3.1:1 ✅ (AA Large)
  - #D4883C on #0E4369 → Ratio 3.3:1 ✅ (AA Large)
```

**Why split-complementary over true complementary**:
- True complement `#694A0E` (pure orange-brown) paired with deep blue feels too sharp and confrontational
- Split-complement `#D4883C` retains warmth and approachability while still providing sufficient cool-warm contrast
- Amber in the immigration context metaphorically represents a "warm beacon" — offering emotional support amid the gravity of visa processes

**Color Usage Ratio** (60-30-10 rule):
| Ratio | Color | Usage |
|-------|-------|-------|
| 60% | `#FFFFFF` / `#F5F5F2` (Neutrals) | Backgrounds, cards, whitespace |
| 30% | `#0E4369` (Primary) | Nav bars, headings, primary CTA, selected states |
| 10% | `#D4883C` (Secondary) | Milestone highlights, auxiliary CTA, warm emphasis |

#### 3.1.3 Status Colors

| Token | Value | Usage |
|-------|-------|-------|
| `--color-safe` | `#22C55E` | Requirement met, visa valid, documents complete |
| `--color-caution` | `#F59E0B` | Expiring soon, pending confirmation |
| `--color-alert` | `#EF4444` | Expired, requirement not met, urgent alert |
| `--color-info` | `#3B82F6` | Informational, in progress |
| `--color-muted` | `#D1D5DB` | Inactive, future steps |

#### 3.1.4 Dynamic Theme Colors (Ref: Tripsy)

Each immigration goal (Journey) can have a personalized background theme color, extracted from user-uploaded cover images or system presets:

| Goal | Preset Theme Color | Gradient Mood |
|------|-------------------|---------------|
| ILR (Indefinite Leave to Remain) | Deep Blue-Purple | Stable, goal-oriented |
| Citizenship | Deep Blue-Gold | Dignified, achievement |
| Extension/Renewal | Blue-Green | Fresh, continuity |
| Exploring | Grey-Blue | Open, possibility |

Dynamic theme color application areas:
- Journey detail page top blurred background
- Journey card gradient color
- Tab Bar selected state echo

### 3.2 Typography

| Level | Font | Size | Line Height | Weight | Usage |
|-------|------|------|-------------|--------|-------|
| Display | SF Pro Display | 34pt | 1.18 | Bold | Home greeting, Journey title |
| Title 1 | SF Pro Display | 28pt | 1.21 | Bold | Page titles |
| Title 2 | SF Pro Text | 22pt | 1.27 | Bold | Card titles, Section Headers |
| Title 3 | SF Pro Text | 20pt | 1.25 | Semibold | Subtitles |
| Body | SF Pro Text | 17pt | 1.41 | Regular | Body content |
| Body (Emphasis) | SF Pro Text | 17pt | 1.41 | Semibold | Emphasized body text |
| Callout | SF Pro Text | 16pt | 1.31 | Regular | Card descriptions |
| Subhead | SF Pro Text | 15pt | 1.33 | Regular | List item secondary text |
| Footnote | SF Pro Text | 13pt | 1.38 | Regular | Timestamps, labels, auxiliary info |
| Caption | SF Pro Text | 12pt | 1.33 | Regular | Lowest-level text |

> **CJK Adaptation**: Chinese text uses PingFang SC, English uses SF Pro. Immigration terms use "Chinese (English)" format — e.g., "永久居留 (ILR)", "工作签证 (Skilled Worker Visa)".

### 3.3 Corner Radius & Spacing

| Token | Value | Usage |
|-------|-------|-------|
| `--radius-card` | `16pt` | Content cards, dialogs |
| `--radius-button` | `12pt` | Buttons (large) |
| `--radius-pill` | `full (9999px)` | Pill buttons, badge tags |
| `--radius-input` | `12pt` | Input fields |
| `--radius-avatar` | `full` | Avatars |
| `--padding-card` | `16pt` | Card inner padding |
| `--padding-section` | `20pt` | Section spacing |
| `--padding-page` | `16pt` | Page horizontal padding |

### 3.4 Shadows & Elevation

Following Tripsy's soft shadow style — **no hard/black shadows** (differentiating from B-side Neobrutalism).

| Token | Value | Usage |
|-------|-------|-------|
| `--shadow-card` | `0 2px 8px rgba(0,0,0,0.06)` | Resting cards |
| `--shadow-elevated` | `0 4px 16px rgba(0,0,0,0.10)` | Floating panels, popovers |
| `--shadow-modal` | `0 8px 32px rgba(0,0,0,0.16)` | Modals, bottom sheets |

### 3.5 Icon System

- **Icon Library**: SF Symbols (iOS native)
- **Style**: Filled for active state, Outline for inactive state
- **Sizes**: 20pt (inline), 24pt (buttons), 28pt (navigation)
- **Color**: Inherits parent text color; use `--color-primary` or `--color-secondary` for emphasis

---

## 4. Information Architecture

### 4.1 App Structure Overview

```
Tab Bar (Bottom Navigation, 3 Entries)
├── 🏠 Home ← Supports dual-mode toggle
│   │
│   ├── [Mode A] Conversation View (Chat-First) ← Default mode
│   │   ├── Zeni conversation stream (full-screen chat interface)
│   │   ├── Rich Message Cards (visa status, evidence progress embedded in chat)
│   │   ├── Quick Action Chips (suggestion capsule buttons)
│   │   ├── Context-aware proactive reminders
│   │   └── Input bar + voice input + attachments (camera/files)
│   │
│   └── [Mode B] Dashboard View (GUI-First)
│       ├── ── Visa Section ──
│       │   ├── Greeting + Active Visa Status Hero Card
│       │   ├── Next milestone card
│       │   ├── Additional visa cards (horizontal scroll, if multiple)
│       │   └── ＋ New Application (triggers New Application Sheet)
│       │
│       ├── ── Evidence Section ──
│       │   ├── Document Readiness Aggregate Progress Header
│       │   ├── Skeuomorphic Icon Grid (2-column LazyVGrid, 8 tiles)
│       │   └── ＋ Add More Tile (triggers Document Upload Sheet)
│       │
│       └── Action Item alerts (interspersed or at bottom)
│
├── 🗺️ Journey
│   ├── Pathway timeline (vertical node graph)
│   ├── Each node expands → requirement details
│   └── Multi-path comparison (if applicable)
│
└── 👤 Profile
    ├── Personal information card
    ├── Visa timeline (history + current)
    ├── Family member management
    ├── Entry/exit records
    ├── Cost tracking
    ├── Solicitor/consultant connection
    └── Settings
```

#### 4.1.1 Dual-Mode Interaction Philosophy

**Core Insight**: Immigration management is a scenario of "infrequent decisions + high anxiety + fragmented information."

- **GUI (Dashboard)** excels at: showing overall status at a glance, progress percentages, days remaining — ideal for "one look for peace of mind"
- **Conversation (Chat)** excels at: natural language queries, step-by-step guided input, handling complex/ambiguous immigration questions — ideal for "ask when uncertain"

**Why Conversation is the default**:
1. **Most users are immigration novices** — they don't know what to do next; conversational guidance is friendlier than a Dashboard
2. **Reduces cognitive load** — 8 evidence tiles + visa status + milestones overwhelm new users; Zeni guides one thing at a time
3. **Higher retention trigger** — conversational AI naturally creates a "come back and chat" emotional pull; Dashboards feel cold
4. **Power users switch naturally** — once familiar with the process, users will proactively switch to Dashboard for quick status checks

**Mode switching**:
- Top of Home page provides a **Segmented Control**: `💬 Chat` | `📊 Overview`
- Users can set the default mode in Settings
- System remembers last-used mode (UserDefaults persistence)

### 4.2 Page Hierarchy

```
L0: Tab Bar Main Pages (Home / Journey / Profile)
│
├── L1: Detail Pages (Push from L0)
│   ├── Visa Details (from Home visa card tap)
│   ├── Milestone Details (from Journey node)
│   ├── Document Category Details (from Home Evidence Tile tap)
│   ├── Family Member Details (from Profile)
│   └── Cost Details (from Profile)
│
├── L2: Action Pages (presented as Modal / Sheet)
│   ├── New Application Sheet (from Home Visa Section, multi-step form)
│   ├── Document Upload Sheet (from Home Evidence Section, camera/import/link)
│   ├── Edit Visa Information Sheet
│   ├── AI Chat Sheet (invokable from any page)
│   ├── Goal Setting Sheet
│   └── Add Entry/Exit Record Sheet
│
└── L3: Full-Screen Flows (Push Navigation)
    ├── Onboarding guided flow
    ├── Visa entry flow (multi-step)
    └── Document checklist export/share
```

### 4.3 Navigation Patterns (Benchmarked against Tripsy)

| Pattern | Tripsy Implementation | Xeni Implementation |
|---------|---------------------|---------------------|
| Main page switching | Bottom Tab | Bottom Tab Bar (3 items: Home / Journey / Profile) |
| Enter details | Modal Sheet (pulled from bottom) | Push navigation (better for deep data hierarchy) |
| Action panels | Popover / Sheet | Bottom Sheet (half/full screen) |
| Back | × close button / swipe-down gesture | iOS native back + swipe-down dismiss |
| Context menus | ••• popover menu | Long-press / ••• menu |

---

## 5. Core Page Design

### 5.1 Home

**Design Paradigm**: Dual-Mode Hub — the Home page supports two interaction modes, toggled via a top Segmented Control:
- **Mode A — Conversation (Chat, default)**: Full-screen chat interface, Zeni AI guides users through all operations with embedded Rich Message Cards
- **Mode B — Dashboard (Overview)**: Traditional GUI, integrating visa management and evidence collection

Both modes share the same data state, switching has zero loading delay.

**Design Reference**: Tripsy's "My Trips" list page — organizing core information chronologically. Conversation mode references ChatGPT iOS + Perplexity's structured answer experience.

```
┌─────────────────────────────────────────┐
│ ●● ●●●●● 09:41                    📶 🔋 │  ← Status Bar
├─────────────────────────────────────────┤
│                                         │
│  Good morning, Xiao Ming 👋             │  ← Display, 34pt
│  Your immigration journey is on track   │  ← Body, secondary color
│                                         │
│  ┌──────────────────┐ ┌──────────────┐  │
│  │  💬 Chat          │ │  📊 Overview━━│  │  ← Segmented Control
│  └──────────────────┘ └──────────────┘  │     Currently selected: 📊 Overview
│                                         │
│  ┈┈┈┈┈ Visa Section ┈┈┈┈┈              │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ 🛂  Skilled Worker Visa              │ │  ← Visa Status Hero Card
│ │                                     │ │     Gradient bg (Journey theme)
│ │     462 days remaining               │ │  ← Display, large
│ │     ━━━━━━━━━━━━░░░░░  62%          │ │  ← Linear progress bar
│ │                                     │ │
│ │     2024.06.15 → 2027.06.14        │ │  ← Footnote, tertiary
│ └─────────────────────────────────────┘ │
│                                         │
│  Next Milestone                          │  ← Section Header
│ ┌─────────────────────────────────────┐ │
│ │ 🎯  3 years continuous residence     │ │
│ │     Expected: June 2027              │ │
│ │     ━━━━━━━━━━░░░░░░░  40%          │ │
│ │                                     │ │
│ │     3 more years needed for ILR      │ │
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ ＋  New Visa Application              │ │  ← New Application CTA
│ │     Start tracking a new visa/renewal │ │     Tap triggers New Application Sheet
│ └─────────────────────────────────────┘ │
│                                         │
│  ┈┈┈┈ My Evidence ┈┈┈┈                  │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │  Document Readiness                  │ │  ← Aggregate Progress Header
│ │  5 / 8 categories complete           │ │
│ │  ━━━━━━━━━━━━━━░░░░░░  62%         │ │     Segmented Progress Bar
│ │  ●●●●●○○○                          │ │     8-dot Indicator
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │  ← 2-Column Icon Grid
│ │   ┌───────┐   │  │   ┌───────┐   │   │
│ │   │ 🛂    │   │  │   │ 💳    │   │   │
│ │   │Passport│   │  │   │ BRP   │   │   │     Skeuomorphic 3D, 64×64pt
│ │   └───────┘   │  │   └───────┘   │   │
│ │   Passport    │  │   BRP Card    │   │
│ │  ✅ Uploaded  │  │  🟡 Expiring  │   │
│ │  ━━━━━━━━━━   │  │  ━━━━━━━━━━   │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │
│ │   ┌───────┐   │  │   ┌───────┐   │   │
│ │   │ 📝    │   │  │   │ 🏦    │   │   │
│ │   │ IELTS │   │  │   │ Bank  │   │   │
│ │   └───────┘   │  │   └───────┘   │   │
│ │   IELTS Score │  │  Bank Statement│   │
│ │  🔵 To Upload │  │  🔴 Expired   │   │
│ │  ░░░░░░░░░░   │  │  ━━━━━░░░░░   │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │
│ │   ┌───────┐   │  │   ┌───────┐   │   │
│ │   │ 📄    │   │  │   │ 💼    │   │   │
│ │   │Contr. │   │  │   │ CoS   │   │   │
│ │   └───────┘   │  │   └───────┘   │   │
│ │   Employment  │  │   Certificate │   │
│ │   Contract    │  │   of Spons.   │   │
│ │  ✅ Uploaded  │  │  ✅ Entered   │   │
│ │  ━━━━━━━━━━   │  │  ━━━━━━━━━━   │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │
│ │   ┌───────┐   │  │               │   │
│ │   │ 🩺    │   │  │   ┌ ─ ─ ─┐   │   │
│ │   │  TB   │   │  │   │  ＋  │   │   │  ← Add Tile (dashed border)
│ │   └───────┘   │  │   └ ─ ─ ─┘   │   │     triggers Document Upload Sheet
│ │   TB Test     │  │   Add More    │   │
│ │  🔵 To Upload │  │               │   │
│ │  ░░░░░░░░░░   │  │               │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│  ┌────────┐    ┌────────┐    ┌────────┐ │
│  │  🏠    │    │  🗺️    │    │  👤    │ │  ← Tab Bar (3 tabs)
│  │  Home  │    │ Jrney  │    │   Me   │ │
│  └────────┘    └────────┘    └────────┘ │
└─────────────────────────────────────────┘
```

#### 5.1.1 Visa Section

The upper area of the Home page, displaying the user's active visa applications. When multiple visa applications exist, they are presented via a **Horizontal Paging ScrollView** with Page Indicator Dots.

**Visa Status Hero Card**

**Reference: Tripsy's Upcoming Trip large card** — The most important first-screen information gets the largest visual area.

Design points:
- Gradient background color (extracted from Journey theme color)
- Remaining days use Display font size (34pt), visible at a glance
- Linear progress bar showing visa used/remaining ratio
- Start/end dates connected with → arrow (consistent with Tripsy date format)
- Card is tappable → Push to visa details page

**Multiple Visa Card Layout** (when 2+ applications exist):
```
← [Visa Card 1: Skilled Worker] ──── [Visa Card 2: Partner Pre-app] →
                    ● ○
```
- Horizontal paging scroll, one complete card visible at a time
- Page Indicator Dots below indicate current position
- Supports swipe left/right to switch

**Status Variants**:

| Status | Background | Days Remaining Color | Additional Element |
|--------|-----------|---------------------|-------------------|
| Normal (>180 days) | Primary blue gradient | White | None |
| Caution (90-180 days) | Warm yellow gradient | Dark brown | "Consider starting extension prep" |
| Urgent (<90 days) | Orange-red gradient | White | "⚠️ Contact your solicitor soon" |
| Expired | Dark grey | Red | "Visa expired — take immediate action" |
| Pending Decision | Secondary amber gradient | White | "Application submitted, awaiting Home Office decision" |
| Approved | Green gradient | White | "🎉 Congratulations! Visa approved" |

#### 5.1.2 New Application Sheet

Tapping the "＋ New Visa Application" CTA triggers a **.large detent (~92% screen height)** near-full-screen Bottom Sheet guiding users to create a new visa tracker.

```
┌─────────────────────────────────────────┐
│ ──────  (Drag Handle)                    │  ← Grabber
├─────────────────────────────────────────┤
│                                         │
│  New Visa Application              Cancel│  ← Sheet Title + Cancel
│                                         │
│  Select Visa Type                        │  ← Section Header
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ 💼  Skilled Worker Visa            > │ │  ← Option row
│ ├─────────────────────────────────────┤ │
│ │ 💑  Partner / Spouse Visa          > │ │
│ ├─────────────────────────────────────┤ │
│ │ 🏠  Indefinite Leave to Remain     > │ │
│ ├─────────────────────────────────────┤ │
│ │ 🇬🇧  Naturalisation                > │ │
│ ├─────────────────────────────────────┤ │
│ │ ✈️  Visitor Visa                   > │ │
│ ├─────────────────────────────────────┤ │
│ │ 🔍  Other visa types…              > │ │
│ └─────────────────────────────────────┘ │
│                                         │
│  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─  │
│                                         │
│  💡 Not sure? Let Zeni help              │  ← AI recommendation entry
│  ┌─────────────────────────────────────┐ │
│ │ 🤖  Describe your situation and Zeni │ │     Tap triggers AI Chat Sheet
│ │     will recommend the best visa type │ │
│ │     and pathway for you               │ │
│ └─────────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘
```

**After selecting visa type → multi-step form** (Push navigation within Sheet):

Step 1: Visa basics (issue date, expiry date, visa number)
Step 2: Current status (in UK / overseas, entry date)
Step 3: Immigration goal setting (final target: ILR / Naturalisation / Settlement)
Step 4: Confirm and create

**Sheet Specifications**:

| Property | Value | Notes |
|----------|-------|-------|
| Detent | `.large` (~92% screen) | Near full-screen, contains multi-step form |
| Internal Navigation | NavigationStack (within Sheet) | Step 1→2→3→4 via Push |
| Top | Step Indicator (4 dots) | User sees progress |
| Dismiss | Cancel button + swipe-down gesture | Dual dismiss methods |
| Completion | Sheet dismisses → Home Visa Section auto-refreshes | New card displayed in Hero position |

#### 5.1.3 Evidence Section

The lower area of the Home page (visible on scroll), housing the complete evidence collection functionality. Layout and interactions follow the Skeuomorphic Icon Grid system defined in §5.3, including:

- **Aggregate Progress Header** (overall readiness + segmented bar + Dot Indicator)
- **2-Column LazyVGrid Icon Tiles** (skeuomorphic icons + Micro Progress Ring + Status Badge + Micro Progress Bar)
- **Add Tile (＋ Add More)** → triggers Document Upload Sheet (defined in §5.3.5)

The Evidence Section is separated from the Visa Section by a Section Divider:

```
┈┈┈┈┈┈┈ My Evidence ┈┈┈┈┈┈┈
```

Using a thin divider line + left-aligned Section Title (Headline, 20pt Semibold), creating clear visual hierarchy between the two zones.

> **Note**: Complete Tile design specifications (icon design language, progress system, state variants, Upload Sheet) are defined in §5.3. This section only describes how they embed within the Home page.

#### 5.1.4 Action Items

Action items appear as **Inline Alert Cards** interspersed between the Visa and Evidence sections (or at the top of the Evidence section when there are no urgent visa items).

**Reference: Tripsy's "Recently Added" section** — Sorted by urgency, colored dots indicate priority.

- 🔴 Red: Expired / Urgent (e.g., "Bank statement expired 31 days ago")
- 🟡 Yellow: Expiring soon / Attention needed (e.g., "Passport expires in 6 months")
- 🔵 Blue: Information missing / Recommended to complete (e.g., "IELTS score not entered")
- 🟢 Green: Completed (briefly shown for 3 seconds then auto-collapses with animation)

Action Item Alert Cards are tappable → auto-scrolls to the corresponding Evidence Tile or Visa Card, providing quick navigation.

### 5.2 Journey Page

**Design Reference**: Tripsy's Trip Detail page — vertical card list organizing various dimensions of information, dynamic background color creating immersion.

```
┌─────────────────────────────────────────┐
│ ●● ●●●●● 09:41                    📶 🔋 │
├─────────────────────────────────────────┤
│                                         │
│  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓ │  ← Dynamic theme background
│  ▓                                   ▓ │    (blurred gradient, matches goal)
│  ▓  🎯 My Immigration Goal           ▓ │
│  ▓     Indefinite Leave to Remain     ▓ │  ← Title 1, white
│  ▓     Eligible to apply: June 2029   ▓ │  ← Body, semi-transparent white
│  ▓                                   ▓ │
│  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓ │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ 📍 Pathway Overview            3/6  │ │  ← Card: Pathway progress
│ │                                     │ │
│ │  ✅ ── ✅ ── 🔵 ── ○ ── ○ ── 🎯   │ │  ← Horizontal node graph
│ │  Visa  2yr   3yr   5yr   ILR  Ctzn  │ │
│ │                                     │ │
│ │  Current: 2 years continuous ✅       │ │
│ │  Next: 3 year mark → est. 2027.06   │ │
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ 📋 ILR Requirements Check           │ │  ← Card: Requirements checklist
│ │                                     │ │
│ │  ✅ Continuous Residence  2yr / 5yr  │ │
│ │  ✅ Absences        36d ≤ 180d/yr   │ │
│ │  🟡 Annual Income   Not entered/£38,700+ │ │
│ │  🔵 English         Not entered/B1+  │ │
│ │  🔵 Life in UK      — / To be taken  │ │
│ │                                     │ │
│ │  Readiness 40%  ━━━━━━░░░░░░░░░     │ │
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ ⏱️ Key Timeline                     │ │  ← Card: Timeline
│ │                                     │ │
│ │  2024.06 ─── Visa issued             │ │
│ │     │                               │ │
│ │  2025.06 ─── 1 year residence ✅     │ │
│ │     │                               │ │
│ │  2026.03 ─── 🔵 You are here        │ │  ← Current position highlighted
│ │     │                               │ │
│ │  2027.06 ─── ⏳ Visa expiry / Extend │ │
│ │     │                               │ │
│ │  2029.06 ─── 🎯 Eligible for ILR    │ │
│ │     │                               │ │
│ │  2030.06 ─── 🏁 Eligible for Ctzn   │ │
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ 🔄 Alternative Pathways       View >│ │  ← Card: Alternative paths
│ │                                     │ │
│ │  Other available routes:             │ │
│ │  • Work → Innovator → ILR (~6 yrs)  │ │
│ │  • Spouse → ILR (if spouse is UK)    │ │
│ └─────────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘
```

#### 5.2.1 Pathway Node Graph

**Reference: Tripsy's itinerary vertical timeline connector** — using vertical lines + node graph to present pathway progress.

Node states:
| State | Style | Description |
|-------|-------|-------------|
| Completed | Solid blue circle + ✅ | Milestone achieved |
| In Progress | Blue outlined circle + pulse animation | Currently experiencing this stage |
| Pending | Grey hollow circle | Future milestones |
| Goal | Gold solid circle + 🎯 | Final destination |

Connector lines between nodes:
- Completed segment: Solid line, blue
- In progress segment: Gradient line (blue→grey), with progress animation
- Future segment: Dashed line, grey

#### 5.2.2 Requirements Check Card (Benchmarked against Tripsy Checklist)

**Reference: Tripsy's expense category icon design** — each requirement presented concisely with icon + color + progress.

Each requirement item:
```
┌──────────────────────────────────────┐
│ [Icon] Requirement Name   Current/Target │
│        Supplementary text             > │
└──────────────────────────────────────┘
```

Icon circle color coding:
- ✅ Green background → Satisfied
- 🟡 Yellow background → Partially met / Attention needed
- 🔵 Blue background → Not entered / Pending confirmation
- 🔴 Red background → Not met

### 5.3 Evidence Components

> **Note**: The Evidence section is no longer an independent Tab page; it is embedded in the Home page lower area (§5.1.3). This section defines evidence-related component design specifications, referenced by the Home page Evidence Section.

**Design Paradigm**: Skeuomorphic Icon Grid — a 2-column `LazyVGrid` layout with high-fidelity skeuomorphic icons, where each document category is represented by a richly-rendered icon tile. Users can scan 8 category tiles in a single viewport to grasp collection progress at a glance. Tapping a tile enters the category detail; tapping the trailing Add Tile triggers a near-full-screen Bottom Sheet for document upload operations.

**Design Reference**: Tripsy's file/expense category icons (colored circles + skeuomorphic icons), elevated to macOS Finder / iOS Home Screen-grade high-fidelity rendering.

#### 5.3.0 Home Page Evidence Section Layout Reference

```
┌─────────────────────────────────────────┐
│ ●● ●●●●● 09:41                    📶 🔋 │  ← Status Bar
├─────────────────────────────────────────┤
│                                         │
│  My Documents                      🔍   │  ← Title 1 (Large Title, collapses on scroll)
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │  Document Readiness                  │ │  ← Aggregate Progress Header
│ │  5 / 8 categories complete           │ │     Subhead, secondary
│ │  ━━━━━━━━━━━━━━░░░░░░  62%         │ │     Segmented Progress Bar
│ │  ●●●●●○○○                          │ │     (8 dots = 8 categories)
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │  ← 2-Column Icon Grid
│ │   ┌───────┐   │  │   ┌───────┐   │   │     (LazyVGrid, 2 columns)
│ │   │ 🛂    │   │  │   │ 💳    │   │   │
│ │   │Passport│   │  │   │ BRP   │   │   │     Skeuomorphic 3D icon, 64×64pt
│ │   └───────┘   │  │   └───────┘   │   │
│ │   Passport    │  │   BRP Card    │   │     ← Category name, Callout
│ │  ✅ Uploaded  │  │  🟡 Expiring  │   │     ← Status Badge
│ │  ━━━━━━━━━━   │  │  ━━━━━━━━━━   │   │     ← Micro Progress Bar
│ └───────────────┘  └───────────────┘   │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │
│ │   ┌───────┐   │  │   ┌───────┐   │   │
│ │   │ 📝    │   │  │   │ 🏦    │   │   │
│ │   │ IELTS │   │  │   │ Bank  │   │   │
│ │   └───────┘   │  │   └───────┘   │   │
│ │   IELTS Score │  │  Bank Statement│   │
│ │  🔵 To Upload │  │  🔴 Expired   │   │
│ │  ░░░░░░░░░░   │  │  ━━━━━░░░░░   │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │
│ │   ┌───────┐   │  │   ┌───────┐   │   │
│ │   │ 📄    │   │  │   │ 💼    │   │   │
│ │   │Contr. │   │  │   │ CoS   │   │   │
│ │   └───────┘   │  │   └───────┘   │   │
│ │   Employment  │  │   Certificate │   │
│ │   Contract    │  │   of Spons.   │   │
│ │  ✅ Uploaded  │  │  ✅ Entered   │   │
│ │  ━━━━━━━━━━   │  │  ━━━━━━━━━━   │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│ ┌───────────────┐  ┌───────────────┐   │
│ │   ┌───────┐   │  │               │   │
│ │   │ 🩺    │   │  │   ┌ ─ ─ ─┐   │   │
│ │   │  TB   │   │  │   │  ＋  │   │   │  ← Add Tile (dashed border)
│ │   └───────┘   │  │   └ ─ ─ ─┘   │   │
│ │   TB Test     │  │   Add More    │   │
│ │  🔵 To Upload │  │               │   │
│ │  ░░░░░░░░░░   │  │               │   │
│ └───────────────┘  └───────────────┘   │
│                                         │
│  ┌────────┐    ┌────────┐    ┌────────┐ │
│  │  🏠    │    │  🗺️    │    │  👤    │ │  ← Tab Bar (3 tabs)
│  │  Home  │    │ Jrney  │    │   Me   │ │
│  └────────┘    └────────┘    └────────┘ │
└─────────────────────────────────────────┘
```

#### 5.3.1 Skeuomorphic Icon Tile

Each document category is presented as an independent **Icon Tile**, referencing the tactile quality of macOS folder icons / iOS App Icons with skeuomorphic rendering.

**Tile Structure (top to bottom)**:

```
┌─────────────────────┐
│                     │
│     ┌─────────┐     │  ← Hero Icon Area (64×64pt)
│     │ Skeuo.  │     │     3D rendered with lighting/material detail
│     │  Icon   │     │     Center-aligned
│     └─────────┘     │
│  ┌───────────────┐  │  ← Micro Progress Ring (overlaid at icon top-right)
│  │ ●             │  │     Circular progress indicator (20×20pt)
│  └───────────────┘  │
│                     │
│   Category Name      │  ← Label: Callout (16pt), Semibold, centered
│   ✅ Uploaded        │  ← Status Badge: Caption (12pt), status color
│                     │
│  ━━━━━━━━━━━━━━━━   │  ← Micro Progress Bar (width = tile inner width - 2×padding)
│                     │     Height 3pt, border-radius full
└─────────────────────┘
```

**Tile Dimension Specification**:

| Property | Value | Notes |
|----------|-------|-------|
| Tile Width | `(screenWidth - 3×16pt) / 2` | 2 equal columns with page margins + column gap |
| Tile Height | `~140pt` | Fixed height ensures grid alignment |
| Column Spacing | `16pt` | Between columns |
| Row Spacing | `16pt` | Between rows |
| Icon Size | `64×64pt` | High-fidelity skeuomorphic rendering |
| Corner Radius | `20pt` | Slightly larger than standard cards, approaching iOS App Icon radius |
| Background | `var(--color-surface)` | White with `--shadow-card` |

#### 5.3.2 Skeuomorphic Icon Design Language

Each document category uses a carefully designed skeuomorphic icon that balances recognition and aesthetics. Style positioning: **Apple Files App + Readdle Documents** level of refined 3D rendering, not flat wireframes.

| Category | Icon Description | Primary Color | Visual Metaphor |
|----------|-----------------|---------------|-----------------|
| 🛂 **Passport** | Deep blue passport cover, gold-embossed coat of arms, partially open revealing ID page | Deep Navy (`--color-primary`) | Real passport, partially open |
| 💳 **BRP Card** | Plum-colored card with chip glint, 15° tilt | Plum `#7C3AED` | Physical BRP card |
| 📝 **English Score** | IELTS score report, dog-eared corner, red Band Score area highlighted | Red-Coral `#EF4444` | Paper score report |
| 🏦 **Bank Statement** | Stacked bank statements, green number rows, bank logo area at top | Emerald `#10B981` | Printed bank monthly statement |
| 📄 **Employment Contract** | A4 paper with folded corner, company letterhead at top, signature line at bottom | Slate `#475569` | Formal business document |
| 💼 **CoS / Sponsorship** | Brown document envelope, half-open, document edge peeking out | Amber (`--color-secondary`) | Solicitor/employer document envelope |
| 🩺 **TB Test** | Medical test report, red cross symbol on left, stamp on lower-right | Rose `#F43F5E` | Medical certificate |
| 📋 **Criminal Record** | Certificate with official embossed seal, institution header at top | Steel Blue `#64748B` | Government official document |
| ➕ **Add More** | Dashed-border square, centered + symbol, subtle pulse animation | `--color-text-tertiary` | Placeholder / guidance |

**Icon Rendering Specifications**:
- **Style**: 3D Rendered, single-point light source (top-left 45°), soft drop shadow
- **Materials**: Paper with fiber texture, cards with gloss reflection, envelope with leather grain
- **Export Sizes**: @1x 64pt / @2x 128px / @3x 192px (PNG with alpha or SVG)
- **State Variants**: Each icon has 3 brightness variants — Normal / Dimmed (not uploaded, opacity 50%) / Highlighted (selected, micro-scale 1.05x)

#### 5.3.3 Progress Indication System

Each Tile carries two levels of progress information:

**Level 1 — Micro Progress Ring (Icon Overlay)**

A `20×20pt` Circular Progress Indicator overlaid at the icon's top-right corner:

| State | Ring Fill | Center Icon | Color |
|-------|----------|------------|-------|
| Complete (100%) | Full ring | ✓ (white) | `--color-safe` green |
| Partial | Proportional arc | Percentage number | `--color-primary` |
| Not Started (0%) | Empty ring | — | `--color-muted` |
| Expired/Issue | Full ring | ! (white) | `--color-alert` red |

**Level 2 — Micro Progress Bar (Bottom Linear Bar)**

Linear progress bar at tile bottom, showing sub-document collection rate within the category:

```
Example: Bank Statement category has 2 sub-documents (28-day statement + balance certificate)
1 uploaded → 50% progress

━━━━━━━━━░░░░░░░░░  50%
```

- Height: `3pt`
- Border-radius: `full`
- Track: `--color-muted` at 20% opacity
- Fill: Status color (green=complete, blue=partial, red=expired, grey=not started)

**Level 0 — Aggregate Progress Header (Page Top Overview)**

```
┌─────────────────────────────────────┐
│  Document Readiness                  │
│  5 / 8 categories complete           │  ← Fraction Display
│  ━━━━━━━━━━━━━━░░░░░░  62%         │  ← Segmented Progress Bar
│  🟢🟢🟢🟢🟢⚪⚪⚪                   │  ← Dot Indicator (8 dots = 8 categories)
└─────────────────────────────────────┘
```

- **Segmented Progress Bar**: Multi-segment bar, each segment represents a category, completed segments filled with status color
- **Dot Indicator**: 8 small dots arranged horizontally, each representing one category with its corresponding status color — user instantly sees how many are remaining

#### 5.3.4 Tile State Variants

| State | Tile Background | Icon Treatment | Label Style | Interaction |
|-------|----------------|---------------|-------------|-------------|
| **Complete** | `#FFFFFF` | Normal, full saturation | `✅ Complete` green | Tap to view details |
| **Partial Upload** | `#FFFFFF` | Normal | `🔵 2/3 Uploaded` blue | Tap to view missing items |
| **Expiring Soon** | `#FFFBEB` (subtle warm yellow) | Normal + ⚠️ Badge | `🟡 Expires in 30d` yellow | Tap to view expiring item |
| **Expired** | `#FEF2F2` (subtle warm red) | Normal + 🔴 Badge | `🔴 Expired` red | Tap to update immediately |
| **Not Started** | `#FFFFFF` | Dimmed (opacity 50%) | `⚪ To Upload` grey | Tap to begin upload |
| **Not Applicable** | `#F9FAFB` (light grey) | Dimmed + Strikethrough | `— Not Required` grey | Non-tappable |

#### 5.3.5 Document Upload Sheet

Tapping the Add Tile (+) or any upload entry within a Tile triggers a **near-full-screen Bottom Sheet (`.large` detent, ~92% screen height)**, upgrading Tripsy's Add Document Popover into a full-featured action panel.

```
┌─────────────────────────────────────────┐
│ ──────  (Drag Handle)                    │  ← Grabber, swipe-down to dismiss
├─────────────────────────────────────────┤
│                                         │
│  Add Document                     Done   │  ← Sheet Title + Done Button
│                                         │
│  Select Document Type                    │  ← Section Header
│ ┌───────────────┐  ┌───────────────┐   │
│ │   🛂 Passport  │  │   💳 BRP      │   │  ← Mini Icon Grid (2×2)
│ └───────────────┘  └───────────────┘   │     Scaled-down main page icons (40pt)
│ ┌───────────────┐  ┌───────────────┐   │     Completed categories show ✅ overlay
│ │   📝 IELTS    │  │   🏦 Bank     │   │     User selects category first, then method
│ └───────────────┘  └───────────────┘   │
│  ┌──────────────────────────────────┐  │
│  │  View All Categories (8)     >  │  │  ← Expand full list
│  └──────────────────────────────────┘  │
│                                         │
│  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─  │  ← Separator
│                                         │
│  Upload Method                           │  ← Section Header
│ ┌─────────────────────────────────────┐ │
│ │ ┌────┐                              │ │
│ │ │ 📄 │  Import File                  │ │  ← From Files App
│ │ └────┘  PDF, images, Office docs     │ │     Subtitle explains supported formats
│ ├─────────────────────────────────────┤ │
│ │ ┌────┐                              │ │
│ │ │ 📸 │  Scan Document                │ │  ← VisionKit Document Scanner
│ │ └────┘  Auto-crop, perspective fix   │ │
│ ├─────────────────────────────────────┤ │
│ │ ┌────┐                              │ │
│ │ │ 🖼️ │  Choose from Photos           │ │  ← PHPickerViewController
│ │ └────┘  Pick existing photos/screenshots │
│ ├─────────────────────────────────────┤ │
│ │ ┌────┐                              │ │
│ │ │ 🔗 │  Save Link                    │ │  ← URL input (IELTS online scores etc.)
│ │ └────┘  Paste a web link             │ │
│ ├─────────────────────────────────────┤ │
│ │ ┌────┐                              │ │
│ │ │ ✉️ │  Email Forwarding             │ │  ← Shows dedicated email
│ │ └────┘  Forward to docs@xeni.email   │ │
│ ├─────────────────────────────────────┤ │
│ │ ┌────┐                              │ │
│ │ │ 📝 │  Manual Entry                 │ │  ← Structured form input
│ │ └────┘  Enter document details directly│
│ └─────────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘
```

**Sheet Design Specifications**:

| Property | Value | Notes |
|----------|-------|-------|
| Detent (Stop Height) | `.large` (~92% screen) | Near full-screen, status bar visible |
| Presentation Style | `UISheetPresentationController` | iOS native Sheet |
| Corner Radius | `20pt` (top) | Large radius for approachability |
| Grabber | Centered | Supports swipe-down gesture dismiss |
| Background Scrim | `var(--overlay)` 0.4 opacity | Semi-transparent black overlay |
| Category → Method | Two-step flow | Select category first, then upload method for contextual continuity |

**Interaction Flow**:
1. User taps + Tile → Sheet slides up from bottom (`.large` detent)
2. User selects document category (or skips — system auto-classifies via AI)
3. User selects upload method → navigates to native Picker / Scanner
4. Document upload complete → AI auto-extracts key information → returns to Sheet with result preview
5. User confirms → Sheet dismisses → main page Tile status updates, Progress Ring fill animation

#### 5.3.6 Document Validity Status System

Each document displays a validity status badge on both the Tile and detail page:

| Status | Badge Text | Color | Tile Background |
|--------|-----------|-------|----------------|
| Valid | `✅ Complete` | `--color-safe` green | White |
| Expiring Soon (<3 months) | `🟡 Expires in X days` | `--color-caution` yellow | Subtle warm yellow `#FFFBEB` |
| Expired | `🔴 Expired` | `--color-alert` red | Subtle warm red `#FEF2F2` |
| Not Uploaded | `🔵 To Upload` | `--color-info` blue | White |
| Not Applicable | `— Not Required` | `--color-muted` grey | Light grey `#F9FAFB` |

#### 5.3.7 Email Forwarding Feature (Ref: Tripsy)

**Same design pattern as Tripsy** — provide a dedicated email address for users to forward documents that are auto-filed. Expanded within the Upload Sheet's ✉️ Email Forwarding option:

```
┌─────────────────────────────────────┐
│ ✉️ Email Forwarding             ×    │
│                                     │
│  Forward your documents to the      │
│  address below and Xeni will        │
│  auto-recognize and file them:      │
│                                     │
│  docs@xeni.email                    │  ← Secondary color highlight, copyable
│                                     │
│  ┌────────────┐  ┌────────────┐     │
│  │ ⚙️ Manage  │  │ 📋 Copy    │     │  ← Pill Button Pair
│  └────────────┘  └────────────┘     │
│                                     │
│  Great for: visa confirmation emails,│
│  IELTS scores, bank statements,     │
│  employer letters, etc.             │
└─────────────────────────────────────┘
```

### 5.4 Profile Page

**Design Reference**: Tripsy's guest management + bottom statistics bar — centralized personal information with an emotionally engaging "Immigration Passport" concept.

```
┌─────────────────────────────────────────┐
│ ●● ●●●●● 09:41                    📶 🔋 │
├─────────────────────────────────────────┤
│                                         │
│                 ┌────┐                  │
│                 │ Ava│                  │  ← Circular avatar
│                 └────┘                  │
│              Liu Zhongxin               │  ← Title 2, centered
│              🇨🇳 China · 📍 London       │  ← Subhead, tertiary
│                                         │
│  ┌─────────────────────────────────────┐│
│  │ 🌍  My Immigration Passport         ││  ← Statistics card
│  │                                     ││    (Ref: Tripsy Book concept)
│  │  🇬🇧 2 Visas      📄 5 Documents    ││
│  │  🛫 8 Trips       📅 2yr 9mo in UK  ││
│  └─────────────────────────────────────┘│
│                                         │
│  Visa History                            │
│ ┌─────────────────────────────────────┐ │
│ │ 🟢 Skilled Worker  2024.06 → 2027.06│ │  ← Current visa (highlighted)
│ ├─────────────────────────────────────┤ │
│ │ ⚪ Student Visa    2021.09 → 2024.06│ │  ← Historical visa (grey)
│ └─────────────────────────────────────┘ │
│                                         │
│  Family Members                          │
│ ┌─────────────────────────────────────┐ │
│ │ 👤 Liu Zhongxin (Self)       Owner >│ │  ← Ref: Tripsy guest list
│ ├─────────────────────────────────────┤ │
│ │ + Add Family Member                  │ │
│ │   Track spouse/children visa status  │ │
│ └─────────────────────────────────────┘ │
│                                         │
│ ┌─────────────────────────────────────┐ │
│ │ 🛫 Entry/Exit Records         View >│ │
│ ├─────────────────────────────────────┤ │
│ │ 💰 Cost Tracking              View >│ │
│ ├─────────────────────────────────────┤ │
│ │ 👨‍⚖️ Solicitor/Consultant     Manage >│ │
│ ├─────────────────────────────────────┤ │
│ │ 💬 Zeni Assistant              Chat >│ │
│ ├─────────────────────────────────────┤ │
│ │ ⚙️ Settings                   Enter >│ │
│ └─────────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘
```

#### 5.4.1 Immigration Passport Statistics Card

**Reference: Tripsy's bottom "My Tripsy Book — 2 trips, 2 countries"** — quantify and gamify the immigration journey, building a sense of achievement.

Data metrics:
- Number of visas held/previously held
- Number of uploaded documents
- Number of entry/exit trips
- Cumulative time of residence in UK

Tap to enter "Immigration Passport" detail page — similar to Tripsy Book, showing complete immigration timeline and key data visualizations.

#### 5.4.2 Family Member Management

**Directly reusing Tripsy's "Guests" pattern**:

```
┌─────────────────────────────────────┐
│  Family Members                 ×   │
│                                     │
│  Primary Applicant                  │  ← Section Header
│ ┌─────────────────────────────────┐ │
│ │ ┌──┐ Liu Zhongxin              │ │  ← Avatar circle + Name
│ │ │ LZ │ Skilled Worker Visa   > │ │  ← Visa type + Navigation arrow
│ │ └──┘  Expires 2027.06.14       │ │
│ └─────────────────────────────────┘ │
│                                     │
│  Spouse/Partner                     │
│  (None — tap to add)                │
│                                     │
│  ┌─────────────────────────────────┐│
│  │ + Add Family Member              ││  ← CTA button
│  │   Track their visa and documents ││    Light bg + primary text
│  └─────────────────────────────────┘│
│                                     │
└─────────────────────────────────────┘
```

### 5.5 Onboarding Flow

**Reference: Tripsy's lightweight onboarding philosophy** — don't collect all information at registration; complete core data collection through 4 concise steps.

```
Step 1: Welcome + Registration
┌─────────────────────────────────────────┐
│                                         │
│            🌏                            │
│                                         │
│     Welcome to Xeni                      │  ← Display
│     Your immigration journey companion   │  ← Body, secondary
│                                         │
│   ┌───────────────────────────────────┐ │
│   │ Sign up with email                 │ │
│   └───────────────────────────────────┘ │
│   ┌───────────────────────────────────┐ │
│   │ 🍎 Sign in with Apple             │ │
│   └───────────────────────────────────┘ │
│   ┌───────────────────────────────────┐ │
│   │  Sign in with WeChat              │ │
│   └───────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘

Step 2: Basic Information (4 fields)
┌─────────────────────────────────────────┐
│   ← Back                    ●●○○  2/4  │
│                                         │
│  Let's get to know you 😊               │  ← Title 1
│                                         │
│  Name                                   │
│  ┌───────────────────────────────────┐ │
│  │ Name in native language             │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ Name as on passport                 │ │
│  └───────────────────────────────────┘ │
│                                         │
│  Nationality                            │
│  ┌───────────────────────────────────┐ │
│  │ 🇨🇳 Chinese                    ▾   │ │
│  └───────────────────────────────────┘ │
│                                         │
│  City in UK                             │
│  ┌───────────────────────────────────┐ │
│  │ London                        ▾   │ │
│  └───────────────────────────────────┘ │
│                                         │
│   ┌───────────────────────────────────┐ │
│   │            Next                    │ │  ← Primary CTA
│   └───────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘

Step 3: Visa Status
┌─────────────────────────────────────────┐
│   ← Back                    ●●●○  3/4  │
│                                         │
│  What's your current visa? 🛂           │  ← Title 1
│                                         │
│  ┌───────────────────────────────────┐ │
│  │ 💼 Skilled Worker Visa             │ │  ← Selection card
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 🎓 Student Visa                    │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 💑 Spouse/Partner Visa             │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 🎓 Graduate Visa                   │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 📋 Other visa types...             │ │
│  └───────────────────────────────────┘ │
│                                         │
│  Or                                     │
│  ┌───────────────────────────────────┐ │
│  │ 📸 Scan BRP card to auto-detect    │ │  ← Secondary CTA
│  └───────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘

Step 4: Immigration Goal
┌─────────────────────────────────────────┐
│   ← Back                    ●●●●  4/4  │
│                                         │
│  What's your immigration goal? 🎯       │  ← Title 1
│                                         │
│  ┌───────────────────────────────────┐ │
│  │ 🏡 Indefinite Leave to Remain (ILR)│ │
│  │    Settle permanently in the UK    │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 🇬🇧 British Citizenship            │ │
│  │    Become a British citizen        │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 🔄 Extend Current Visa             │ │
│  │    Maintain current visa status    │ │
│  └───────────────────────────────────┘ │
│  ┌───────────────────────────────────┐ │
│  │ 🤔 Not sure yet                    │ │
│  │    Help me explore my options      │ │
│  └───────────────────────────────────┘ │
│                                         │
│   ┌───────────────────────────────────┐ │
│   │       Start My Journey 🚀         │ │  ← Primary CTA
│   └───────────────────────────────────┘ │
│                                         │
└─────────────────────────────────────────┘
```

### 5.6 Conversation Mode (Zeni Chat)

**Design Paradigm**: Conversation-First with Embedded GUI — Conversation is not subordinate to the GUI; it is a primary interaction mode on par with the Dashboard. Users open the app to the Conversation view by default, where Zeni (AI assistant) guides all immigration management operations through natural dialogue, embedding Rich Message Cards within the chat stream for GUI-level information presentation.

**Design Reference**: ChatGPT iOS App (full-screen chat + embedded tool calls) × Perplexity (structured answers + source citations) × Apple Messages (bubbles + inline cards)

#### 5.6.0 Conversation View Layout

```
┌─────────────────────────────────────────┐
│ ●● ●●●●● 09:41                    📶 🔋 │  ← Status Bar
├─────────────────────────────────────────┤
│                                         │
│  ┌──────────────────┐ ┌──────────────┐  │
│  │  💬 Chat ━━━━━━━  │ │  📊 Overview  │  │  ← Segmented Control (mode toggle)
│  └──────────────────┘ └──────────────┘  │     "Chat" is default selected
│                                         │
│  ┌─────────────────────────────────┐    │
│  │ 🤖 Good morning, Xiao Ming!     │    │  ← Zeni message bubble
│  │                                 │    │     White bg, left-aligned, radius 18pt
│  │ Your Skilled Worker visa has    │    │
│  │ 462 days remaining ✅            │    │
│  │                                 │    │
│  │ 2 items need your attention:    │    │
│  └─────────────────────────────────┘    │
│                                         │
│  ┌─────────────────────────────────┐    │
│  │ 🔴 Bank statement expired       │    │  ← Rich Alert Card (embedded in chat)
│  │    Uploaded 2026-02-01 (>31d)   │    │     Status-colored left border
│  │    ┌──────────────────────────┐  │    │
│  │    │  📸 Photo Update  📄 Import│ │    │  ← Inline Action Buttons
│  │    └──────────────────────────┘  │    │
│  └─────────────────────────────────┘    │
│                                         │
│  ┌─────────────────────────────────┐    │
│  │ 🟡 Passport expires in 6 months │    │  ← Rich Alert Card
│  │    Recommend renewing before ext│    │
│  │    ┌──────────────────────────┐  │    │
│  │    │  📅 Set Reminder  More > │  │    │
│  │    └──────────────────────────┘  │    │
│  └─────────────────────────────────┘    │
│                                         │
│  ┌─────────────────────────────────┐    │
│  │ 🤖 Anything else you'd like     │    │
│  │    to know?                     │    │
│  └─────────────────────────────────┘    │
│                                         │
│  ┌────────────────────────────────────┐  │
│  │ 💡 Try asking:                     │  │  ← Suggestion Chips Area
│  │                                    │  │
│  │  ┌──────────────┐ ┌─────────────┐  │  │
│  │  │ What's left  │ │ What should │  │  │     Horizontally scrollable
│  │  │ for my ILR?  │ │ I do next?  │  │  │
│  │  └──────────────┘ └─────────────┘  │  │
│  │  ┌──────────────┐ ┌─────────────┐  │  │
│  │  │ Check my     │ │ How to renew│  │  │
│  │  │ documents    │ │ my visa?    │  │  │
│  │  └──────────────┘ └─────────────┘  │  │
│  └────────────────────────────────────┘  │
│                                         │
│  ┌─────────────────────────────┬──┬──┐  │
│  │ Type your question...        │📎│📤│  │  ← Input Bar
│  └─────────────────────────────┴──┴──┘  │     📎 Attach (camera/file)
│                                         │     📤 Send
│  ┌────────┐    ┌────────┐    ┌────────┐ │
│  │  🏠    │    │  🗺️    │    │  👤    │ │  ← Tab Bar (3 tabs)
│  │  Home  │    │ Jrney  │    │   Me   │ │
│  └────────┘    └────────┘    └────────┘ │
└─────────────────────────────────────────┘
```

#### 5.6.1 Rich Message Cards (In-Chat Embedded GUI Cards)

Within the chat stream, Zeni doesn't just return plain text — it embeds structured GUI cards so users can view and interact with data within the conversation context, without switching to Dashboard.

**Card Types Overview**:

| Card Type | Trigger | Content | Embedded Actions |
|-----------|---------|---------|-----------------|
| **Visa Status Card** | User asks visa status / first open | Visa type + days remaining + progress bar + dates | `View Details >` |
| **Evidence Progress Card** | User asks about documents | Readiness score + Dot Indicator + missing items list | `Upload 📸` `View All >` |
| **Milestone Card** | User asks about progress | Current milestone + expected date + progress bar | `View Pathway >` |
| **Alert Card** | Proactively pushed when to-dos exist | Urgency level + description + recommendation | Contextual action buttons |
| **Checklist Card** | User asks about requirements | Requirements list + ✅/🔵/🔴 status | `Enter 📝` `Details >` |
| **Document Card** | After upload confirmation | Document thumbnail + extracted key info | `Confirm ✅` `Re-upload` |
| **Comparison Card** | User asks to compare pathways | 2-3 pathways side-by-side + time + cost comparison | `Choose Pathway >` |
| **Timeline Card** | User asks about timeline | Vertical timeline (mini version of §5.2) | `Expand View >` |

**Card Design Specification**:

```
┌─ ── ── ── ── ── ── ── ── ── ── ── ─┐
│ ┌───────────────────────────────────┐ │
│ │  Card Title            Status Badge│ │  ← Card header
│ ├───────────────────────────────────┤ │
│ │                                   │ │
│ │  [Structured Content Area]         │ │  ← Card body (progress bars,
│ │  May contain progress bars, lists, │ │     lists, icons, etc.)
│ │  Dot Indicators, and other GUI     │ │
│ │  components                        │ │
│ ├───────────────────────────────────┤ │
│ │  ┌────────────┐  ┌────────────┐  │ │  ← Action Button Row
│ │  │ Primary    │  │ Secondary  │  │ │     Primary: Filled
│ │  └────────────┘  └────────────┘  │ │     Secondary: Tinted
│ └───────────────────────────────────┘ │
└─ ── ── ── ── ── ── ── ── ── ── ── ─┘
```

- **Width**: Chat bubble max width (`screenWidth - 80pt`)
- **Corner Radius**: `16pt` (consistent with chat bubble radius)
- **Shadow**: `--shadow-card` (extra shadow layer vs. normal bubbles, implies interactability)
- **Action Buttons**: Max 2, primary uses `Filled` style, secondary uses `Tinted`
- **Expandable**: Some cards support `Expand/Collapse` interaction (Disclosure Group)

#### 5.6.2 Suggestion Chips

Context-aware suggestion chips at the bottom of the chat (above the input bar), lowering the input barrier for users.

**Chip Design**:
```
┌──────────────────┐
│  🔵 Suggestion    │  ← Capsule button
└──────────────────┘
```

| Property | Value | Notes |
|----------|-------|-------|
| Height | `36pt` | Meets touch target |
| Padding | `12pt × 8pt` | Horizontal × vertical |
| Corner Radius | `full` (18pt) | Capsule shape |
| Background | `--color-primary` at 8% opacity | Light blue background |
| Text | `--color-primary`, 15pt Medium | Blue text |
| Layout | FlowLayout / horizontal scroll | Max 2 rows or single-row scroll |

**Dynamic Chip Generation Strategy**:

| Scenario | Generated Chips |
|----------|----------------|
| First open / no context | `What's left for ILR?` `What should I do next?` `Check my documents` `How to renew visa?` |
| After uploading documents | `What's still missing?` `Check expiry dates` `Export list for solicitor` |
| Visa expiring soon | `What do I need to renew?` `Find a solicitor` `How much will it cost?` |
| Just completed milestone | `What's my next goal?` `How am I progressing?` |
| Document expired | `How to update bank statement?` `Photo upload` `Where to get certificate?` |

#### 5.6.3 Input Bar

Pinned to the bottom of the screen (moves up with keyboard), supporting multiple input methods.

```
┌──────────────────────────────────┬──┬──┐
│ Type your question...             │📎│📤│
└──────────────────────────────────┴──┴──┘
```

| Component | Function | Interaction |
|-----------|----------|-------------|
| Text input | Natural language input | Auto-grow (max 4 lines then scroll) |
| 📎 Attach button | Quick upload documents | Pops up Action Sheet: 📸 Camera / 🖼️ Photos / 📄 Files |
| 📤 Send button | Send message | Turns Primary color when content exists, greyed out when empty |
| 🎙️ Voice button | Voice input | Long-press to record, release to send (replaces Send button when no text) |

**Attachment handling in chat stream**:
1. User taps 📎 → selects camera/file
2. File appears as thumbnail embedded in user message bubble
3. Zeni auto-recognizes file type + OCR extracts key information
4. Returns Document Card showing extraction results + confirmation actions

#### 5.6.4 Conversation ↔ Dashboard Synchronization

The two modes are not isolated; they share the same data layer and stay synchronized:

**Conversation → Dashboard**:
| Action in Chat | Dashboard Reflection |
|---------------|---------------------|
| Uploaded bank statement in chat | Dashboard Evidence Tile auto-updates (Progress Ring fill animation) |
| Created new visa application in chat | Dashboard Visa Section shows new Hero Card |
| Confirmed a requirement in chat | Journey page node status updates |

**Dashboard → Conversation**:
| Action in Dashboard | Chat Reflection |
|--------------------|----------------|
| Switch from Dashboard to Conversation | Zeni senses context: "I see you were just looking at bank statements — need help updating?" |
| Tap a to-do item in Dashboard | Auto-switches to Conversation + pre-fills that to-do's context |
| Tap "Ask Zeni" on Journey page | Auto-switches to Conversation + pre-fills question |

**State Synchronization Mechanism**:
- Both modes use the same `@Observable` state management layer
- Data changes propagate reactively via Combine/SwiftUI
- Mode switching has zero loading delay (same in-memory data)

#### 5.6.5 Proactive Messaging Strategy

Zeni doesn't just respond passively — it proactively initiates conversations at appropriate moments (indicated by unread message Badge).

| Trigger | Proactive Message | Timing |
|---------|------------------|--------|
| Document expired | "Your bank statement expired 3 days ago — want to update it now? 📸" | Day of expiry + day 3/7/14 |
| Visa expiring <90 days | "X days remaining on your visa — we recommend starting extension prep" | First entry into 90-day window |
| Milestone approaching | "Congratulations! You're about to reach 3 years continuous residence 🎉" | <30 days to milestone |
| Long inactive | "Long time no see! Your immigration progress has some updates to confirm" | >14 days since last open |
| Policy update | "Home Office updated Skilled Worker extension fees — want to learn about the changes?" | Relevant policy change detected |

**Proactive message restraint principles**:
- Follows §9 notification system frequency limits
- Max 1 proactive message per 24 hours
- Night-time do-not-disturb (22:00–08:00)
- Users can disable proactive chat in Settings

#### 5.6.6 First-Time Conversation Experience

When a new user enters Conversation mode for the first time, Zeni initiates a guided conversation:

```
🤖  Hi! I'm Zeni, your immigration assistant 👋

     I can help you:
     • Track visa status and expiry dates
     • Manage application documents
     • Check ILR / Naturalisation requirements
     • Answer immigration questions

     To start — what visa do you currently hold?

     ┌──────────────┐ ┌──────────────┐
     │ 💼 Work Visa  │ │ 💑 Partner   │
     └──────────────┘ └──────────────┘
     ┌──────────────┐ ┌──────────────┐
     │ 🎓 Student   │ │ 🔍 Other     │
     └──────────────┘ └──────────────┘
```

After selecting visa type, Zeni guides the Onboarding via conversation (replacing the traditional multi-step form), while automatically creating Dashboard data structures in the background.

#### 5.6.7 Invocation Methods Summary

Besides the default Conversation mode on the Home page, Zeni can be invoked from any page:

| Location | Method | Context Passed |
|----------|--------|---------------|
| Home Segmented Control | Tap "💬 Chat" | Global context (all visa + evidence status) |
| Dashboard to-do card | Tap "Ask Zeni" | Auto-passes to-do item context |
| Journey requirement details | Tap "Not sure? Ask Zeni" | Auto-passes requirement + current visa |
| Evidence Tile | Long-press Tile → "Ask Zeni" | Auto-passes that category's evidence status |
| Any page | Swipe up from bottom-right corner (Edge Gesture) | Current page context |
| New Application Sheet | AI recommendation entry | User's described situation |

---

## 6. Component Specification

### 6.1 Cards

All content blocks use a unified card component.

**Base Style**:
```
background: var(--color-surface)  (#FFFFFF)
border-radius: var(--radius-card)  (16pt)
shadow: var(--shadow-card)
padding: var(--padding-card)  (16pt)
```

| Variant | Usage | Special Styling |
|---------|-------|-----------------|
| `card-default` | General content card | White background |
| `card-hero` | Visa status card | Gradient background, large text |
| `card-milestone` | Milestone card | Left side status color bar |
| `card-action` | Tappable list item | Right side > arrow |
| `card-promo` | Feature onboarding card | Top-right × dismissible (ref: Tripsy) |

### 6.2 Status Indicators

#### 6.2.1 Badge (Pill Label)

```
┌──────────┐
│ ✅ Valid   │  ← Green background + green text
└──────────┘

┌─────────────┐
│ 🔴 Expired   │  ← Red background + red text
└─────────────┘
```

Style:
```
border-radius: full
padding: 4pt 10pt
font-size: 12pt (Caption)
font-weight: Semibold
background: corresponding color at 10% opacity
color: corresponding color
```

#### 6.2.2 Progress Bar

```
Full     ━━━━━━━━━━━━━━━━━━━━  100%
Partial  ━━━━━━━━━━━━░░░░░░░░   62%
Start    ━━░░░░░░░░░░░░░░░░░░   10%
```

Style:
```
height: 6pt
border-radius: full
track: var(--color-muted) 30%
fill: var(--color-primary) → gradient optional
```

#### 6.2.3 Countdown Display

Visa remaining days display hierarchy:

| Range | Display Format | Style |
|-------|---------------|-------|
| >365 days | "X years X months" | Normal |
| 180-365 days | "X months X days" | Normal |
| 90-180 days | "X days" | Caution yellow |
| <90 days | "X days" | Urgent red + daily change |
| Expired | "Expired X days ago" | Red + pulse |

### 6.3 List Item

**Reference: Tripsy's trip list item layout** — icon + title + subtitle + status + arrow.

```
┌─────────────────────────────────────────────┐
│ ┌────┐                                      │
│ │Icon│  Title text                   Status │
│ │Circ│  Subtitle/description text        > │
│ └────┘                                      │
└─────────────────────────────────────────────┘
```

Dimensions:
- Icon circle: 40pt × 40pt (corner radius 12pt or full)
- Row height: minimum 64pt (meets 44pt touch target + padding)
- Title: 17pt Semibold
- Subtitle: 15pt Regular, secondary color

### 6.4 Buttons

| Type | Usage | Style |
|------|-------|-------|
| Primary | Main actions (Next, Submit) | Solid primary bg, white text, radius 12pt, height 50pt |
| Secondary | Secondary actions (Cancel, Skip) | Transparent bg, primary text, primary border |
| Tertiary | Text link style | No bg, no border, primary text |
| Pill | Functional button pairs (ref: Tripsy Manage/Copy) | Light bg + primary icon/text, radius full |
| Destructive | Dangerous actions | Red text (ref: Tripsy Delete Trip) |

### 6.5 Input Fields

```
Label                              ← 16pt, Semibold, above
┌───────────────────────────────┐
│ Placeholder text...            │  ← 17pt, tertiary color
└───────────────────────────────┘

Focused state:
┌───────────────────────────────┐
│ User input content             │  ← Primary color border 2pt
└───────────────────────────────┘
```

Style:
```
height: 50pt
border-radius: var(--radius-input) (12pt)
border: 1pt solid var(--color-muted)
focus: 2pt solid var(--color-primary)
padding: 0 16pt
font-size: 17pt
background: var(--color-surface)
```

### 6.6 Selection Cards (Onboarding Specific)

```
┌─────────────────────────────────────┐
│ 🎓  Student Visa                     │  ← Icon + Title
│     Full-time study in the UK        │  ← Subtitle
└─────────────────────────────────────┘

Selected state:
┌─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┐
│ 🎓  Student Visa              ✓    │  ← Primary border + checkmark
│     Full-time study in the UK        │
└─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┘
```

Style:
```
border: 1pt solid var(--color-muted)
selected: 2pt solid var(--color-primary) + light primary bg (8% opacity)
border-radius: var(--radius-card) (16pt)
padding: 16pt
```

---

## 7. Interaction Patterns

### 7.1 Page Transitions

| Transition Type | Use Case | Animation |
|----------------|----------|-----------|
| Push | Navigate to sub-pages within a Tab | iOS standard slide-right |
| Bottom Sheet | Action panels, AI chat, quick edits | Slide up from bottom, supports drag handle |
| Modal (Full) | Onboarding, full-screen flows | Slide up full screen |
| Popover | Context menus (ref: Tripsy ••• menu) | Pop in place, semi-transparent backdrop |
| Fade | State changes, data refreshes | Cross-fade |

### 7.2 Gestures

| Gesture | Action | Page |
|---------|--------|------|
| Pull-to-refresh | Refresh visa status/to-dos | Home, Documents |
| Swipe left | Delete/archive | Document list items |
| Long press | Invoke context menu | Any list item |
| Drag down | Dismiss Sheet/Modal | Bottom Sheet |
| Pinch-to-zoom | View document details | Document preview page |

### 7.3 Feedback & Micro-interactions

| Scenario | Feedback Method | Reference |
|----------|----------------|-----------|
| Milestone reached | Full-screen celebration animation (confetti) + haptic feedback + encouraging copy | Tripsy country count increase |
| Document upload success | Green Toast + ✅ icon | — |
| Data saved | Light haptic feedback (Haptic Light) | iOS native |
| Error | Red Toast + vibration | — |
| Visa status refresh | Number flip animation (remaining days change) | — |
| AI thinking | Three-dot pulse animation + "Zeni is thinking..." | Tripsy typing indicator |
| Requirement: unmet → met | Icon grey→green transition animation + micro-bounce | — |

### 7.4 Motion Specification

| Property | Duration | Easing | Usage |
|----------|----------|--------|-------|
| Color/opacity changes | 200ms | ease-in-out | Hover/Focus states |
| Card expand/collapse | 300ms | ease-out | Requirement detail expansion |
| Sheet presentation | 350ms | spring(0.86, 0.15) | Bottom Sheet appearance |
| Toast appear | 250ms | ease-out | Action feedback |
| Toast disappear | 200ms | ease-in | Auto-dismiss |
| Celebration animation | 2000ms | linear | Milestone reached |
| Progress bar fill | 600ms | ease-out | Readiness/progress changes |

> **Reduce Motion**: Respects iOS `UIAccessibility.isReduceMotionEnabled`. When enabled, all slide animations are replaced with fade transitions, celebration animations replaced with static copy.

---

## 8. Empty States & Onboarding

**Reference: Tripsy's empty state design philosophy** — not just "no data yet", but using icon + explanation + CTA to guide the user to take action.

### 8.1 Empty State Template

```
┌─────────────────────────────────────┐
│                                     │
│          [Icon/Illustration]        │  ← 64pt, primary at 30% opacity
│                                     │
│     Primary headline                 │  ← Title 3, centered
│     Explanation copy (one sentence   │  ← Body, secondary, centered
│     describing what you can do here) │
│                                     │
│     ┌─────────────────────────┐     │
│     │     CTA Button           │     │  ← Primary or Tertiary
│     └─────────────────────────┘     │
│                                     │
└─────────────────────────────────────┘
```

### 8.2 Per-Page Empty States

| Page | Icon | Headline | Description | CTA |
|------|------|----------|-------------|-----|
| Home (no visa) | 🛂 | Start tracking your visa | Enter your current visa info and Xeni will track status and expiry reminders | Enter Visa |
| Journey (no goal) | 🎯 | Set your immigration goal | Tell me where you want to go, and I'll plan the pathway | Set Goal |
| Documents (none) | 📁 | Manage your documents in one place | Upload passport, IELTS, bank statements, etc. and check validity anytime | Add Document |
| Family (self only) | 👨‍👩‍👧 | Add family members | Track spouse or children's visa status together | Add Member |
| Entry/Exit (none) | ✈️ | Record your travel history | ILR applications require precise absence day calculations | Add Record |
| Costs (none) | 💰 | Track immigration costs | Visa fees, IHS, solicitor fees — all in one view | Add Cost |

### 8.3 Feature Onboarding Cards (Dismissible)

**Reference: Tripsy's email forwarding guide card and invite guests guide card** — embedded educational cards within relevant sections, with × in top-right corner to dismiss.

```
┌─────────────────────────────────────┐
│ ✉️ Email Forwarding             ×    │  ← Dismissible
│                                     │
│  Forward visa confirmation emails   │
│  to docs@xeni.email and Xeni will   │
│  auto-recognize and file them.      │
│                                     │
│  ┌──────────┐  ┌──────────┐         │
│  │ ⚙️ Manage│  │ 📋 Copy  │         │
│  └──────────┘  └──────────┘         │
└─────────────────────────────────────┘
```

Once dismissed, state is saved locally and the card won't reappear.

---

## 9. Notification & Reminder System

### 9.1 Notification Categories & Frequency

| Type | Trigger Condition | Delivery Method | Frequency Limit |
|------|------------------|-----------------|-----------------|
| **🔴 Urgent** | Visa <30 days to expiry | Push + In-app Banner | Max 2x per week |
| **🟡 Important** | Visa within 90 days of expiry, document expired | Push | Max 4x per month |
| **🔵 Informational** | Milestone reached, requirement updated, AI suggestion | In-app Notification Center | Unlimited |
| **🟢 Encouraging** | 1/2/3/4/5 years of residence completed | Push + Celebration animation | Trigger-only |

### 9.2 Notification Copy Style

**Following design principles P6 (Minimal Disruption) and P1 (Safety & Reassurance First)**:

| ❌ Don't | ✅ Do |
|---------|------|
| "Your visa is about to expire!!!" | "Your Skilled Worker visa has 88 days remaining. Consider starting extension preparations" |
| "Hurry up and open the app" | "Your IELTS score expires in 2 months — do you need to retake?" |
| "You haven't logged in for a while" | (Don't send this type of notification) |

### 9.3 Notification Settings

Users can fine-tune controls in Settings:

```
Notification Settings
├── Visa Expiry Reminders      ✅ Enabled
│   └── Advance notice: [180d] [90d] [30d] [7d]
├── Document Validity Alerts   ✅ Enabled
├── Milestone Notifications    ✅ Enabled
├── Absence Days Warning       ✅ Enabled
│   └── Warning threshold: Annual cumulative [150] days
├── AI Suggestion Push         ✅ Enabled
└── Do Not Disturb             23:00 - 08:00
```

---

## 10. Dark Mode

### 10.1 Color Mapping

| Token | Light | Dark |
|-------|-------|------|
| `--color-primary` | `#0E4369` | `#1A6B9A` (brightened) |
| `--color-secondary` | `#D4883C` | `#E6A45C` (slightly brightened) |
| `--color-surface` | `#FFFFFF` | `#1C1C1E` |
| `--color-background` | `#F5F5F2` | `#000000` |
| `--color-text-primary` | `#1A1A1A` | `#F5F5F5` |
| `--color-text-secondary` | `#6B7280` | `#9CA3AF` |
| `--color-text-tertiary` | `#9CA3AF` | `#6B7280` |
| `--color-muted` | `#D1D5DB` | `#3A3A3C` |
| `--color-safe` | `#22C55E` | `#34D673` |
| `--color-caution` | `#F59E0B` | `#FBBF24` |
| `--color-alert` | `#EF4444` | `#F87171` |

### 10.2 Dark Mode Rules

- Follows system setting (`UIUserInterfaceStyle`), with manual override support
- Card shadows disabled in dark mode (cards differentiated by background color)
- Dynamic theme background colors desaturated by 30% in dark mode
- Visa status card gradients maintained but with reduced brightness
- Progress bar track color switches to `#3A3A3C`

---

## 11. Accessibility

### 11.1 Baseline Requirements

| Requirement | Standard | Description |
|-------------|----------|-------------|
| Text Contrast | WCAG 2.1 AA (4.5:1) | Body text ≥ 4.5:1, large text ≥ 3:1 |
| Touch Targets | ≥ 44pt × 44pt | All interactive elements |
| Dynamic Type | Supported | Font sizes scale with system settings |
| VoiceOver | Full support | All elements have accessibility labels |
| Reduce Motion | Respected | Animations replaced with fades when enabled |
| Color not sole info carrier | Enforced | Status conveyed via icon + text + color simultaneously |

### 11.2 VoiceOver Label Examples

| Element | accessibilityLabel | accessibilityHint |
|---------|-------------------|-------------------|
| Visa status card | "Skilled Worker visa, 462 days remaining, valid until June 14, 2027" | "Tap to view visa details" |
| Progress bar 62% | "Application readiness sixty-two percent, five of eight requirements met" | — |
| 🔴 Expired badge | "Expired" | — |
| Pathway node | "Step three, three years continuous residence, expected 2027, in progress" | "Tap to view detailed requirements" |

---

## 12. Appendix

### 12.1 Tripsy Design Pattern Reference Checklist

| Tripsy Pattern | Xeni Application | Section |
|---------------|-----------------|---------|
| Trip list → Trip detail (Modal Sheet) | Journey overview → Journey detail | §5.2 |
| Upcoming Trip large card | Visa status Hero card | §5.1.1 |
| Year grouping + relative time | Visa history timeline | §5.4 |
| Stacked section cards | Journey/Requirements/Documents sectioned display | §5.2, §5.3 |
| Dynamic theme background (Trip cover blur) | Journey goal theme color background | §3.1.3 |
| ••• context menu (Popover) | Long-press / More menu | §7.1 |
| Guest management (role + avatar + list) | Family member management | §5.4.2 |
| Add document popover (5 methods) | Add document Sheet (6 methods) | §5.3.1 |
| Email forwarding guide card (dismissible) | Email forwarding guide card | §5.3.3 |
| Expense category icons (4 colored circles) | Requirement check icons (status colors) | §5.2.2 |
| Empty state CTA (description + action button) | All page empty state designs | §8 |
| Bottom statistics bar (Tripsy Book) | Immigration Passport statistics card | §5.4.1 |
| Pill button pairs (Manage/Copy) | Action button pairs (Manage/Copy etc.) | §6.4 |

### 12.2 Page-to-User-Story Mapping

| Page | Corresponding User Story |
|------|-------------------------|
| Onboarding Step 1-2 | US-C01: Applicant registers personal profile |
| Onboarding Step 3 | US-C02: Applicant enters visa status |
| Onboarding Step 4 | US-C03: Applicant sets immigration goal |
| Home visa status card | US-C04: System monitors visa expiry |
| Home to-do items | US-C06: System alerts eligibility risks |
| Journey pathway page | US-C07: Applicant views immigration pathway |
| Journey timeline | US-C08: System reminds key milestones |
| AI Assistant Sheet | US-C09: Update status via conversation / US-C10: Immigration consultation |
| Documents page | US-C11: Upload offer for interpretation / US-C14: Submit documents to solicitor |
| Profile entry/exit | US-C05: System tracks entry/exit records |
| Profile solicitor connection | US-C13: Applicant matches immigration solicitor |

### 12.3 Recommended Tech Stack

| Layer | Recommendation | Rationale |
|-------|---------------|-----------|
| Framework | SwiftUI (iOS 17+) | Native experience, Dynamic Type, VoiceOver support out of the box |
| Navigation | NavigationStack + Sheet | iOS native navigation stack + Bottom Sheet |
| State Management | SwiftUI @Observable | Lightweight, native |
| Networking | Swift Concurrency + URLSession | Native async |
| Local Storage | SwiftData | Structured offline cache |
| Push Notifications | APNs + Firebase | iOS native push |
| AI Chat | SSE Streaming | Streaming AI response output |
| Document Scanning | VisionKit (VNDocumentCameraViewController) | iOS native scanning + OCR |

### 12.4 Design Deliverables Checklist

| Deliverable | Format | Status |
|-------------|--------|--------|
| Information Architecture | This document §4 | ✅ Complete |
| Core Page Wireframes (ASCII) | This document §5 | ✅ Complete |
| Visual Token Specification | This document §3 | ✅ Complete |
| Component Specification | This document §6 | ✅ Complete |
| High-Fidelity Mockups (Figma) | — | ⏳ Pending |
| Interactive Prototype (Figma) | — | ⏳ Pending |
| Design Token Code Export (SwiftUI) | — | ⏳ Pending |
| Icon/Illustration Assets | — | ⏳ Pending |

---

> **Changelog**
>
> | Date | Version | Changes |
> |------|---------|---------|
> | 2026-03-16 | 1.0.0 | Initial version, generated from Tripsy reference + Immigration OS product document |
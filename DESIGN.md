# DESIGN.md: crypto-swap Guest website

The design system of the Guest website (`website/`). Agents follow it for every page. The tokens live in `website/src/app/globals.css`, the one stylesheet, and `website/src/app/design-tokens.test.ts` holds that file to this one. ADR-0032 records why the website has an identity of its own and targets WCAG 2.2 AA.

## 1. Visual theme and atmosphere

Calm, plain and trustworthy: a tool for moving money, not a trading floor. The page sits on a lightly tinted canvas, and the blocks a Guest acts on sit on white cards (dark grey in the dark theme). One deep teal accent marks the primary action, links and focus. There are no gradients, no illustrations, no decorative motion and no ticker-style colour. Copy is short and the hierarchy is set by type weight and size, not by colour.

**Never borrowed.** We take structure from published design systems, never their identity. Do not use:

- Wise Sans, Wise lime `#9fe870`, pill-shaped buttons or sage bands;
- Söhne, Stripe indigo `#533afd` or the gradient mesh;
- the look, colours, logo or layout of any crypto exchange (Binance yellow, Coinbase blue, Kraken purple).

A site that takes deposits must not look like another company's.

## 2. Colour palette and roles

Each role has a light value and a dark value. The dark set applies when the device prefers a dark colour scheme (`prefers-color-scheme: dark`), in CSS only, with no toggle and nothing stored.

| Token | Role | Light | Dark |
| --- | --- | --- | --- |
| `--color-canvas` | Page background | `#f3f6f5` | `#0e1413` |
| `--color-surface` | Cards and form controls | `#ffffff` | `#18211f` |
| `--color-text` | Body text and headings | `#16201e` | `#e6eceb` |
| `--color-text-muted` | Labels, terms, notes, footer links | `#4b5755` | `#a3b0ad` |
| `--color-border-control` | Border of inputs, selects and secondary buttons | `#7a8683` | `#76837f` |
| `--color-accent` | Primary button fill, links, the wordmark's "swap" | `#0f766e` | `#2dd4bf` |
| `--color-accent-hover` | Primary button fill on hover | `#115e59` | `#5eead4` |
| `--color-on-accent` | Text on the accent fill | `#ffffff` | `#0e1413` |
| `--color-focus` | Focus ring | `#0f766e` | `#2dd4bf` |
| `--color-danger` | Error messages and the border of an invalid field | `#b42318` | `#ff8a80` |
| `--color-warning-surface` | Background of a warning a Guest must not miss | `#fff4dc` | `#33260f` |
| `--color-warning-border` | The strip at the left of a warning | `#b54708` | `#f0a03c` |
| `--color-white` | QR code background (same in both themes) | `#ffffff` | `#ffffff` |
| `--color-black` | QR code modules and the camera backdrop (same in both themes) | `#000000` | `#000000` |

**Allowed pairs.** Only these foreground and background pairs are used. Each is declared in the stylesheet and checked in both themes: text at 4.5:1 or more, UI boundaries and the focus ring at 3:1 or more.

| Kind | Foreground | Backgrounds |
| --- | --- | --- |
| text | `--color-text` | canvas, surface, warning surface |
| text | `--color-text-muted` | canvas, surface |
| text | `--color-accent` | canvas, surface, warning surface |
| text | `--color-on-accent` | accent, accent hover |
| text | `--color-danger` | canvas, surface |
| ui | `--color-border-control` | canvas, surface |
| ui | `--color-focus` | canvas, surface |
| ui | `--color-warning-border` | canvas, surface |
| ui | `--color-black` | white |

To add a colour, add the token in both sets, declare its pair as a `/* contrast: … */` comment beside the others, and add it here. The test fails on a colour token that no pair names.

## 3. Typography

- **Typeface:** Inter, self-hosted through `next/font/local` from the pinned `@fontsource-variable/inter` package. The browser asks no third party for a font. Fallback: `system-ui, sans-serif`. Code and addresses use the system monospace stack.
- **Scale:**

  | Token | Size | Use |
  | --- | --- | --- |
  | `--font-size-sm` | 0.875rem | Labels, terms, notes, footer |
  | `--font-size-base` | 1rem | Body and controls |
  | `--font-size-amount` | 1.125rem | Amounts, and the other values in a details list, which share their markup today; addresses keep the code size and regular weight |
  | `--font-size-heading` | 1.25rem | Section headings (`h2`) |
  | `--font-size-wordmark` | 1.25rem | The wordmark |
  | `--font-size-display` | clamp(1.75rem, 5vw, 2.5rem) | The page heading (`h1`) |
  | `--font-size-code` | 0.875em | Inline code, relative to its text |

- **Weights:** 400 body, 600 labels on buttons, legends, section headings, amounts and the wordmark, 700 the page heading.
- **Amounts:** tabular figures (`font-variant-numeric: tabular-nums`), so digits line up. An amount is set larger and heavier than the muted term above it. Today the markup keeps an amount and its Asset in one text node (`0.5 BTC`), so the whole value takes the amount style. The target, for the issue that changes the markup, is the number at `--font-size-amount` and weight 600, followed by its Asset at `--font-size-base` in `--color-text-muted`, with any fee on its own line just below at `--font-size-sm`.

## 4. Component styling

- **Wordmark:** the text "crypto-swap" in Inter semibold, with the accent on "swap", in the site header as a link to `/`. It has no image file and is not a heading.
- **Primary button:** accent fill, on-accent text, 8px radius (`--radius-control`), at least 44px tall, weight 600, and the hover colour on hover. A disabled button is shown at 60% opacity. No pill shape and no shadow.
- **Secondary button:** outlined. Surface fill, accent text and a control border, and the hover fill on hover. Used for a secondary action: the copy buttons, Back on the review, and Scan QR code / Stop scanning. Approve and Decline on the status page are an equal choice, so both stay primary.
- **Inputs and selects:** surface fill, a 1px `--color-border-control` border, 8px radius and at least 44px tall. An invalid field (`aria-invalid="true"`) takes the danger border, and its message sits below in danger text.
- **Focus:** every link, button and field shows a 2px `--color-focus` outline with a 2px offset on `:focus-visible`. No rule removes it.
- **Card:** surface fill, 12px radius (`--radius-card`), no border and no shadow, with padding `--space-5`. Cards are the form's two sides, the review, the created Exchange, the deposit instructions, each status panel, the status summary and each tracked Exchange.
- **Warning:** warning surface with a 4px warning strip on the left and an 8px radius. It is used for "save this link", the deposit warnings (the network warning among them) and the legal placeholder.
- **Deposit QR code:** black modules on white, inside its four-module quiet zone, in both themes, so that any wallet can scan it. Its modules and background are drawn black on white in the SVG itself, and the card behind it uses `--color-white`, which has the same value in both themes.

## 5. Layout principles

- Spacing on a 4px base: `--space-1` 4px, `--space-2` 8px, `--space-3` 12px, `--space-4` 16px, `--space-5` 20px, `--space-6` 24px, `--space-8` 32px, `--space-10` 40px.
- Widths: the page at most `--width-page` (64rem), forms and the cards they open at most `--width-form` (36rem), the status page, the tracker and prose at most `--width-prose` (44rem).
- One column. Fields in a row wrap below each other when the row is narrower than two `--width-field` (10rem) fields.
- The header, the page and the footer share the page width and its side padding of `--space-4`.

The remaining tokens:

| Token | Value | Use |
| --- | --- | --- |
| `--radius-control` | 8px | Buttons, inputs, selects, warnings, the QR code |
| `--radius-card` | 12px | Cards |
| `--border-width` | 1px | Control borders |
| `--border-width-accent` | 4px | The warning strip |
| `--focus-ring-width` | 2px | Focus outline |
| `--focus-ring-offset` | 2px | Gap between a control and its focus outline |
| `--control-min-height` | 2.75rem (44px) | Least height of a button or field |
| `--font-family-fallback` | `system-ui, sans-serif` | Text before Inter loads, or where it is missing. Inter itself is `--font-inter`, which next/font sets on `<body>` |
| `--font-family-mono` | The system monospace stack | Inline code and addresses |
| `--link-underline-offset` | 0.2em | Gap under a link's underline |
| `--width-qr` | 14rem | Widest the deposit QR code is drawn |
| `--width-video` | 20rem | Widest the QR scanner's camera view is drawn |

## 6. Depth and elevation

Flat. Depth comes from tone only: a surface card over the canvas, and in the dark theme a lighter card over a darker canvas. There are no shadows, no blur and no layered overlays.

## 7. Do's and don'ts

**Do**

- Name a token for every colour, font size, spacing, radius and width. The test fails on a raw `#hex`, `rgb()`, `hsl()`, `px`, `rem` or `em` outside the token blocks.
- Give each new colour a light and a dark value and a declared contrast pair.
- Keep long strings (Exchange IDs, addresses, private links) inside a block with `overflow-wrap: anywhere`, so they wrap at 360px.
- Keep copy, labels and Asset labels as the product's copy has them. A restyle changes CSS, not words.

**Don't**

- Remove the focus outline, add a transition or animation, or add a theme toggle.
- Recolour the QR code for the dark theme.
- Use the accent for anything but the primary action, links, focus and the wordmark.
- Borrow anything listed under "Never borrowed".

## 8. Responsive behaviour

- Every page fits from 360px wide to desktop with no horizontal scroll, and the viewport is the device width at scale 1.
- The page heading scales with the viewport (`--font-size-display`). Other sizes are fixed in `rem`, so they follow the Guest's font size setting.
- Rows of fields and the footer's links wrap. Nothing is hidden at small widths.
- Controls stay at least 44px tall at every width.

## 9. Agent prompt guide

When you build or change a website page:

1. Use the role tokens in section 2 and the scales in sections 3 and 5. Do not write a raw value.
2. Put an actionable block in a card, a warning in the warning style, and an error in danger text under its field.
3. Use the primary button for the main action of a block, and the secondary button for the others and beside a value.
4. Set amounts in tabular figures, larger than their term.
5. Check both themes. Run the website unit tests: `design-tokens.test.ts` (tokens and contrast) and `money-path-a11y.test.tsx` (axe) must pass.
6. If the design needs a value the tokens lack, add the token here and in the stylesheet in the same change.

Example request: "Add a panel to the status page for X. Use a card, a section heading, a details list with muted terms and amount-styled values, and a primary button for the action. Use tokens only."

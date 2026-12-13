# The website has its own identity and meets WCAG 2.2 AA

The Guest website takes deposits. A phishing page that copies a real exchange's look is a common way to steal them, so a site that looks like another company's teaches Guests to trust the wrong cues. Until #216 the website had no design of its own: hard-coded colours on the system font, and nothing written down. We wanted a look that is ours, that agents can follow without asking, and that a Guest can use in light or dark, with a keyboard or a screen reader.

## What this means

- **Our own identity.** `DESIGN.md` at the repo root is the website's design system: Inter served from our own origin, one deep teal accent, a text wordmark, 8px controls and 12px cards on a tinted canvas, and a light and a dark theme that follow the device. Agents follow it, and a change to the look changes `DESIGN.md` first.
- **References for structure only.** We borrow structure from other published design systems (the Wise and Stripe `DESIGN.md` files in VoltAgent/awesome-design-md): a 4px spacing base, cards on a tinted canvas with no border, input behaviour, and tabular figures for amounts. We never take a signature colour, typeface, logo, illustration or layout. That rules out Wise Sans, lime `#9fe870`, pill buttons, sage bands, Söhne, indigo `#533afd` and the gradient mesh. No crypto exchange (Binance, Coinbase, Kraken) is a reference, and the accent stays clear of their colours.
- **WCAG 2.2 AA.** The website targets level AA:
  - text contrast of 4.5:1 and UI and focus contrast of 3:1, in both themes;
  - a visible focus ring on every control;
  - labelled controls with names and roles;
  - controls at least 44px tall, above the 24px target of 2.5.8;
  - no decorative motion, with `prefers-reduced-motion` respected;
  - pages that reflow from 360px with no horizontal scroll.
- **Held by checks.** The website's unit tests hold these rules:
  - every colour, size, spacing and radius is a token;
  - every colour token has a light and a dark value;
  - every declared pair meets its contrast in both themes;
  - axe finds no violation of labels, roles or names on the exchange form, the status page and the tracker.

  Axe under jsdom cannot measure contrast, so the token test is the contrast check.

## Considered Options

- **Adopt a published design system as it is** (Wise, Stripe, or a component kit with its default theme): quickest, but the site would look like someone else's, which is the risk this decision exists to avoid.
- **Model the look on a crypto exchange**: familiar to crypto users, and exactly the look a phishing page would copy.
- **AA without checks**: cheaper now, but contrast and labels regress silently once more pages and themes exist.

## Consequences

- A new colour, size or pair goes through the tokens and `DESIGN.md`. The token test fails on a raw value or an undeclared colour.
- The deposit QR code stays dark-on-white in both themes, so any wallet can scan it.
- WCAG 2.2 AA is what the checks above cover, plus review. Checks that need a real browser, such as rendered contrast, reflow and focus order, stay manual until the website has browser tests.
- The information pages take the base look now, and their own layouts come in a later issue under the same rules.

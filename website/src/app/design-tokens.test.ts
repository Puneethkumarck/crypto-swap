import { readFileSync } from "node:fs";
import { join } from "node:path";

// DESIGN.md's tokens, held by the stylesheet itself: every visual value is a token, every colour token has a light and
// a dark value, and every declared foreground/background pair meets WCAG 2.2 AA in both themes. jsdom lays nothing out
// and axe cannot measure contrast in it, so contrast is checked here from the token values. Vitest runs from the
// website directory.
const STYLESHEET = readFileSync(join(process.cwd(), "src/app/globals.css"), "utf8");

const DARK_MEDIA = "@media (prefers-color-scheme: dark)";
const THRESHOLDS = { text: 4.5, ui: 3 } as const;

// Words a colour-bearing declaration may hold besides var(): border styles and values that set no colour.
const COLOURLESS_WORDS = new Set([
  "solid",
  "dashed",
  "dotted",
  "none",
  "transparent",
  "currentcolor",
  "inherit",
  "initial",
  "unset",
  "auto",
]);

type Kind = keyof typeof THRESHOLDS;
type Pair = { kind: Kind; foreground: string; background: string };

function withoutComments(css: string): string {
  return css.replace(/\/\*[\s\S]*?\*\//g, "");
}

// The body of the block that opens at `start` (the index of its "{"), with nested blocks included.
function blockBody(css: string, start: number): { body: string; end: number } {
  let depth = 0;
  for (let index = start; index < css.length; index += 1) {
    if (css[index] === "{") {
      depth += 1;
    } else if (css[index] === "}") {
      depth -= 1;
      if (depth === 0) {
        return { body: css.slice(start + 1, index), end: index + 1 };
      }
    }
  }
  throw new Error(`Unclosed block at ${start}`);
}

function rootBlock(css: string): { body: string; start: number; end: number } {
  const start = css.indexOf(":root {");
  if (start < 0) {
    throw new Error("No :root block");
  }
  const { body, end } = blockBody(css, css.indexOf("{", start));
  return { body, start, end };
}

function darkBlock(css: string): { body: string; start: number; end: number } {
  const start = css.indexOf(`${DARK_MEDIA} {`);
  if (start < 0) {
    throw new Error(`No ${DARK_MEDIA} block`);
  }
  const { body, end } = blockBody(css, css.indexOf("{", start));
  return { body: rootBlock(body).body, start, end };
}

function declarations(body: string): Map<string, string> {
  const found = new Map<string, string>();
  for (const match of withoutComments(body).matchAll(/(--[\w-]+)\s*:\s*([^;]+);/g)) {
    found.set(match[1]!, match[2]!.trim());
  }
  return found;
}

function colourTokens(tokens: Map<string, string>): Map<string, string> {
  return new Map([...tokens].filter(([name]) => name.startsWith("--color-")));
}

// What the token blocks leave: the rules that must name tokens only.
function rulesOutsideTokens(css: string): string {
  const light = rootBlock(css);
  const dark = darkBlock(css);
  const cut = [light, dark].sort((a, b) => b.start - a.start);
  let rest = css;
  for (const block of cut) {
    rest = rest.slice(0, block.start) + rest.slice(block.end);
  }
  // A media condition's lengths cannot be var(), so a prelude is not a rule.
  return withoutComments(rest).replace(/@media[^{]*\{/g, "{");
}

function pairs(css: string): Pair[] {
  return [...css.matchAll(/\/\* contrast: (text|ui) (--color-[\w-]+) on (--color-[\w-]+) \*\//g)].map((match) => ({
    kind: match[1] as Kind,
    foreground: match[2]!,
    background: match[3]!,
  }));
}

function luminance(hex: string): number {
  const digits =
    hex.length === 4
      ? [...hex.slice(1)].map((digit) => digit + digit)
      : [1, 3, 5].map((index) => hex.slice(index, index + 2));
  const [red, green, blue] = digits.map((digit) => {
    const channel = parseInt(digit, 16) / 255;
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * red! + 0.7152 * green! + 0.0722 * blue!;
}

function contrast(first: string, second: string): number {
  const [lighter, darker] = [luminance(first), luminance(second)].sort((a, b) => b - a);
  return (lighter! + 0.05) / (darker! + 0.05);
}

function ruleFor(css: string, selector: string): string {
  const start = css.indexOf(`${selector} {`);
  if (start < 0) {
    throw new Error(`No rule for ${selector}`);
  }
  return blockBody(css, css.indexOf("{", start)).body;
}

describe("design tokens", () => {
  const light = declarations(rootBlock(STYLESHEET).body);
  const dark = declarations(darkBlock(STYLESHEET).body);
  const lightColours = colourTokens(light);
  const darkColours = colourTokens(dark);
  const declared = pairs(STYLESHEET);

  it("computes the WCAG contrast ratio", () => {
    expect(contrast("#000000", "#ffffff")).toBeCloseTo(21, 5);
    expect(contrast("#ffffff", "#ffffff")).toBeCloseTo(1, 5);
    expect(contrast("#777", "#ffffff")).toBeCloseTo(4.48, 2);
  });

  it("states no raw colour or length outside the token blocks", () => {
    const rest = rulesOutsideTokens(STYLESHEET);
    const raw = [
      ...rest.matchAll(
        /#[0-9a-fA-F]{3,8}\b|\b(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch|color|color-mix)\(|(?<![\w])-?\d*\.?\d+(?:px|rem|em|vw|vh|vmin|vmax|ch|ex|pt|cm|mm)\b/g,
      ),
    ].map((match) => match[0]);

    expect(raw).toEqual([]);
  });

  it("names no colour by keyword outside the token blocks", () => {
    const keywords = [...rulesOutsideTokens(STYLESHEET).matchAll(/([\w-]+)\s*:\s*([^;{}]+);/g)]
      .filter(([, property]) => /(?:^|-)(?:color|background|fill|stroke|border|outline|shadow)(?:-|$)/.test(property!))
      .flatMap(([, property, value]) =>
        (value!.replace(/var\([^)]*\)/g, "").match(/[a-zA-Z][\w-]*/g) ?? [])
          .filter((word) => !COLOURLESS_WORDS.has(word.toLowerCase()))
          .map((word) => `${property}: ${word}`),
      );

    expect(keywords).toEqual([]);
  });

  it("never removes the focus outline", () => {
    expect(rulesOutsideTokens(STYLESHEET)).not.toMatch(
      /outline(?:-style|-width|-color)?\s*:\s*(?:none|0|transparent)\b/,
    );
  });

  it("gives every colour token a hex value in both themes", () => {
    expect(lightColours.size).toBeGreaterThan(0);
    expect([...darkColours.keys()].sort()).toEqual([...lightColours.keys()].sort());
    for (const [name, value] of [...lightColours, ...darkColours]) {
      expect(value, name).toMatch(/^#(?:[0-9a-f]{3}|[0-9a-f]{6})$/);
    }
  });

  it("redeclares only colours for the dark theme", () => {
    expect([...dark.keys()].filter((name) => !name.startsWith("--color-"))).toEqual([]);
  });

  it("names every colour token in a declared pair", () => {
    const paired = new Set(declared.flatMap((pair) => [pair.foreground, pair.background]));

    expect([...lightColours.keys()].filter((name) => !paired.has(name))).toEqual([]);
    expect(declared.filter((pair) => !lightColours.has(pair.foreground) || !lightColours.has(pair.background))).toEqual(
      [],
    );
  });

  it.each([
    ["light", lightColours],
    ["dark", darkColours],
  ])("meets the contrast of every declared pair in the %s theme", (_, colours) => {
    const failing = declared
      .map((pair) => ({ ...pair, ratio: contrast(colours.get(pair.foreground)!, colours.get(pair.background)!) }))
      .filter((pair) => pair.ratio < THRESHOLDS[pair.kind])
      .map((pair) => `${pair.kind} ${pair.foreground} on ${pair.background}: ${pair.ratio.toFixed(2)}`);

    expect(declared.length).toBeGreaterThan(0);
    expect(failing).toEqual([]);
  });

  it("tells the browser the page supports both colour schemes", () => {
    expect(rootBlock(STYLESHEET).body).toMatch(/color-scheme: light dark;/);
  });

  it("colours every form control from tokens, so none stays white in the dark theme", () => {
    const controls = ruleFor(STYLESHEET, "button,\ninput,\nselect,\ntextarea");

    expect(controls).toMatch(/background: var\(--color-[\w-]+\);/);
    expect(controls).toMatch(/color: var\(--color-[\w-]+\);/);
    expect(controls).toMatch(/border: var\(--border-width\) solid var\(--color-[\w-]+\);/);
  });

  it("draws the focus ring in the focus colour", () => {
    expect(ruleFor(STYLESHEET, ":focus-visible")).toMatch(
      /outline: var\(--focus-ring-width\) solid var\(--color-focus\);/,
    );
  });

  it("reads Inter's variable on <body>, where next/font sets it, not in a :root token", () => {
    expect(rootBlock(STYLESHEET).body).not.toContain("--font-inter");
    expect(ruleFor(STYLESHEET, "body")).toMatch(/font-family: var\(--font-inter, var\(--font-family-fallback\)\)/);
  });

  it("respects a device that asks for reduced motion", () => {
    expect(STYLESHEET).toContain("@media (prefers-reduced-motion: reduce)");
    expect(rulesOutsideTokens(STYLESHEET)).not.toMatch(/\b(?:transition|animation)\s*:/);
  });

  it("lays out the status page's answer buttons and Refund Address form in rows", () => {
    expect(ruleFor(STYLESHEET, ".exchange-status__refund-form")).toMatch(/display: grid;[^}]*gap: var\(--space-\d+\);/);
  });

  it("keeps the deposit QR code dark-on-white in both themes", () => {
    expect(ruleFor(STYLESHEET, ".qr-code")).toMatch(/background: var\(--color-white\);/);
    for (const colours of [lightColours, darkColours]) {
      expect(colours.get("--color-white")).toBe("#ffffff");
      expect(colours.get("--color-black")).toBe("#000000");
    }
  });
});

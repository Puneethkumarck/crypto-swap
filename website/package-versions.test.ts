// @vitest-environment node
import { readFileSync } from "node:fs";

const manifest = JSON.parse(readFileSync(new URL("./package.json", import.meta.url), "utf8")) as {
  dependencies?: Record<string, string>;
  devDependencies?: Record<string, string>;
};

const EXACT_VERSION = /^\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?$/;

describe("package.json", () => {
  it("pins every dependency to an exact version", () => {
    const declared = { ...manifest.dependencies, ...manifest.devDependencies };

    const ranges = Object.entries(declared)
      .filter(([, version]) => !EXACT_VERSION.test(version))
      .map(([name, version]) => `${name}@${version}`);

    expect(ranges).toEqual([]);
  });
});

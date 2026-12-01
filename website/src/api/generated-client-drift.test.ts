// @vitest-environment node
import { createClient } from "@hey-api/openapi-ts";
import { mkdtempSync, readdirSync, readFileSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, relative } from "node:path";

import config, { generatedClientDirectory, openApiDocument } from "../../openapi-ts.config";

// The committed client in src/api/generated/ must be what exchange-service's committed OpenAPI document
// generates, so the website never calls a route, parameter or field the service does not have.

function filesIn(directory: string): Map<string, string> {
  const entries = readdirSync(directory, { recursive: true, withFileTypes: true }).filter((entry) => entry.isFile());
  return new Map(
    entries
      .map((entry) => join(entry.parentPath, entry.name))
      .map((path) => [relative(directory, path), readFileSync(path, "utf8")] as const)
      .sort(([a], [b]) => a.localeCompare(b)),
  );
}

describe("the generated exchange-service client", () => {
  let regenerated: string;

  beforeAll(async () => {
    regenerated = mkdtempSync(join(tmpdir(), "guest-api-client-"));
    await createClient({ ...(await config), output: regenerated });
  });

  afterAll(() => {
    rmSync(regenerated, { recursive: true, force: true });
  });

  it("is what the committed OpenAPI document generates", () => {
    const committed = filesIn(generatedClientDirectory);
    const expected = filesIn(regenerated);

    const differing = [...new Set([...committed.keys(), ...expected.keys()])].filter(
      (file) => committed.get(file) !== expected.get(file),
    );

    expect(
      differing,
      `src/api/generated/ is not what ${relative(process.cwd(), openApiDocument)} generates. ` +
        "Run `npm run generate:api` from website/ and commit the result.",
    ).toEqual([]);
  });
});

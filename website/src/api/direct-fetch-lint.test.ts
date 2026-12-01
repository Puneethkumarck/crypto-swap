// @vitest-environment node
import { ESLint } from "eslint";
import { fileURLToPath } from "node:url";

const eslint = new ESLint({ cwd: fileURLToPath(new URL("../..", import.meta.url)) });

async function ruleIdsFor(code: string, filePath = "src/exchange/sample.ts") {
  const [result] = await eslint.lintText(code, { filePath });
  return result?.messages.map((message) => message.ruleId) ?? [];
}

// The first lint loads the Next and typescript-eslint configurations, which takes well over Vitest's
// default 5 s while other builds share the machine.
const LOAD_TIMEOUT_MS = 60_000;

describe("the website's lint", () => {
  beforeAll(async () => {
    await ruleIdsFor("export const loaded = true;");
  }, LOAD_TIMEOUT_MS);

  it.each([
    [`export const load = () => fetch("/v1/guest/assets");`, "no-restricted-globals"],
    [`export const load = () => window.fetch("/v1/guest/assets");`, "no-restricted-properties"],
    [`export const load = () => globalThis.fetch("/v1/guest/assets");`, "no-restricted-properties"],
  ])("refuses a direct call to exchange-service: %s", async (code, ruleId) => {
    expect(await ruleIdsFor(code)).toContain(ruleId);
  });

  it.each([`import { estimate } from "@/api/generated";`, `import { client } from "../api/generated/client.gen";`])(
    "refuses an import of the generated client outside the wrapper: %s",
    async (code) => {
      expect(await ruleIdsFor(code)).toContain("no-restricted-imports");
    },
  );

  it("lets the wrapper import the generated client", async () => {
    const code = `import { estimate } from "./generated";\nexport const call = estimate;`;

    expect(await ruleIdsFor(code, "src/api/guest-api.ts")).not.toContain("no-restricted-imports");
  });

  it("leaves the generated client alone", async () => {
    const code = `export const send = () => globalThis.fetch("/v1/guest/assets");\nconst actionSecret = "x";`;

    const [result] = await eslint.lintText(code, { filePath: "src/api/generated/sdk.gen.ts" });

    expect(result?.messages.map((message) => message.message)).toEqual([expect.stringMatching(/ignored/i)]);
  });
});

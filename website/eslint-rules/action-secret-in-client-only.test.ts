// @vitest-environment node
import { ESLint, type Rule, RuleTester } from "eslint";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import tseslint from "typescript-eslint";

import cryptoSwap from "./index.js";

// The plugin is plain JavaScript, so TypeScript infers its rule loosely; ESLint checks the shape at run time.
const rule = cryptoSwap.rules["action-secret-in-client-only"] as Rule.RuleModule;

RuleTester.describe = describe;
RuleTester.it = it;
RuleTester.itOnly = it.only;

const ruleTester = new RuleTester({
  languageOptions: {
    parser: tseslint.parser,
    parserOptions: { ecmaFeatures: { jsx: true } },
  },
});

ruleTester.run("action-secret-in-client-only", rule, {
  valid: [
    {
      code: `"use client";\nexport function onCreate() { const actionSecret = crypto.randomUUID(); return actionSecret; }`,
    },
    { code: `"use strict";\n"use client";\nconst actionSecret = "x";` },
    { code: `'use client';\nimport { createActionSecret } from "@/action-secret";` },
    { code: `const exchangeId = "abc";` },
    { code: `const secretary = 1;` },
    { code: `const transactionSecret = "x";\nconst TRANSACTION_SECRET = "transaction-secret";` },
    { code: `// the action secret is made in the browser\nconst x = 1;` },
  ],
  invalid: [
    {
      code: `const actionSecret = "x";`,
      errors: [{ messageId: "notClient", data: { name: "actionSecret" } }],
    },
    {
      code: `import { createActionSecret } from "@/action-secret";`,
      errors: [
        { messageId: "notClient", data: { name: "createActionSecret" } },
        { messageId: "notClient", data: { name: "@/action-secret" } },
      ],
    },
    {
      code: `export default function Page({ ACTION_SECRET }: { ACTION_SECRET: string }) { return ACTION_SECRET; }`,
      errors: [
        { messageId: "notClient", data: { name: "ACTION_SECRET" } },
        { messageId: "notClient", data: { name: "ACTION_SECRET" } },
        { messageId: "notClient", data: { name: "ACTION_SECRET" } },
      ],
    },
    {
      code: `const x = 1;\n"use client";\nconst actionSecret = "x";`,
      errors: [{ messageId: "notClient", data: { name: "actionSecret" } }],
    },
    {
      code: `const secret = process.env["ACTION_SECRET"];`,
      errors: [{ messageId: "notClient", data: { name: "ACTION_SECRET" } }],
    },
    {
      code: `const secret = cookies().get("action-secret");`,
      errors: [{ messageId: "notClient", data: { name: "action-secret" } }],
    },
    {
      code: "const name = `action-secret`;",
      errors: [{ messageId: "notClient", data: { name: "action-secret" } }],
    },
    {
      code: `export { create } from "@/action-secret";`,
      errors: [{ messageId: "notClient", data: { name: "@/action-secret" } }],
    },
    {
      code: `const s = await import("../lib/action-secret");`,
      errors: [{ messageId: "notClient", data: { name: "../lib/action-secret" } }],
    },
  ],
});

// The first lint loads the Next and typescript-eslint configurations, which takes well over Vitest's
// default 5 s while other builds share the machine.
const LOAD_TIMEOUT_MS = 60_000;

describe("the committed violation", () => {
  it(
    "is rejected by the website's lint configuration when placed in the app",
    async () => {
      const eslint = new ESLint({ cwd: fileURLToPath(new URL("..", import.meta.url)) });
      const sample = readFileSync(
        new URL("./samples/server-module-touches-action-secret.tsx", import.meta.url),
        "utf8",
      );

      const [result] = await eslint.lintText(sample, { filePath: "src/app/sample/page.tsx" });

      const ruleIds = result?.messages.map((message) => message.ruleId) ?? [];
      expect(ruleIds).toContain("crypto-swap/action-secret-in-client-only");
    },
    LOAD_TIMEOUT_MS,
  );
});

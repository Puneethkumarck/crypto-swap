import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";
import { defineConfig, globalIgnores } from "eslint/config";

import cryptoSwap from "./eslint-rules/index.js";

const THROUGH_THE_CLIENT =
  "Call exchange-service through src/api/guest-api.ts, which uses the client generated from its OpenAPI document.";

export default defineConfig([
  ...nextVitals,
  ...nextTs,
  {
    // Everything in the website except the rule's own code and this configuration, which must name it,
    // and unit tests, which run in jsdom and are never rendered by the server.
    ignores: ["eslint-rules/**", "eslint.config.mjs", "**/*.test.ts", "**/*.test.tsx"],
    plugins: { "crypto-swap": cryptoSwap },
    rules: {
      // ADR-0012: the action secret exists only in browser code.
      "crypto-swap/action-secret-in-client-only": "error",
    },
  },
  {
    // ADR-0010: the website calls exchange-service only through the generated client.
    rules: {
      "no-restricted-globals": ["error", { name: "fetch", message: THROUGH_THE_CLIENT }],
      "no-restricted-properties": [
        "error",
        ...["window", "globalThis", "self"].map((object) => ({
          object,
          property: "fetch",
          message: THROUGH_THE_CLIENT,
        })),
      ],
    },
  },
  {
    // Only the wrapper reaches the generated client, so every call sees its narrowed answers.
    ignores: ["src/api/guest-api.ts"],
    rules: {
      "no-restricted-imports": [
        "error",
        { patterns: [{ group: ["**/generated", "**/generated/**"], message: THROUGH_THE_CLIENT }] },
      ],
    },
  },
  globalIgnores([
    ".next/**",
    "node_modules/**",
    "build/**",
    ".gradle/**",
    "next-env.d.ts",
    "eslint-rules/samples/**",
    // The generated exchange-service client, kept byte for byte as the generator writes it
    // (generated-client-drift.test.ts). Ignoring it also exempts its request models from the action-secret rule.
    "src/api/generated/**",
  ]),
]);

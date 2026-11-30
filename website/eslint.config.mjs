import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";
import { defineConfig, globalIgnores } from "eslint/config";

import cryptoSwap from "./eslint-rules/index.js";

export default defineConfig([
  ...nextVitals,
  ...nextTs,
  {
    // Everything in the website except the rule's own code, tests and this configuration, which must name it.
    ignores: ["eslint-rules/**", "eslint.config.mjs"],
    plugins: { "crypto-swap": cryptoSwap },
    rules: {
      // ADR-0012: the action secret exists only in browser code.
      "crypto-swap/action-secret-in-client-only": "error",
    },
  },
  globalIgnores([".next/**", "node_modules/**", "build/**", ".gradle/**", "next-env.d.ts", "eslint-rules/samples/**"]),
]);

import { defineConfig } from "@hey-api/openapi-ts";
import { fileURLToPath } from "node:url";

// The website calls exchange-service only through this generated client (ADR-0010). Regenerate it with
// `npm run generate:api` from website/ whenever exchange-service's committed OpenAPI document changes;
// generated-client-drift.test.ts fails until the committed client matches the document.
export const openApiDocument = fileURLToPath(new URL("../exchange-service/openapi/guest-api.json", import.meta.url));
export const generatedClientDirectory = fileURLToPath(new URL("./src/api/generated", import.meta.url));

export default defineConfig({
  input: openApiDocument,
  output: generatedClientDirectory,
  logs: { level: "silent" },
});

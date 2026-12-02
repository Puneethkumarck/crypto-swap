"use client";

import type { CreationAttempt } from "@/api/guest-api";

// The browser makes the action secret and the idempotency key of a creation (ADR-0012): 32 random bytes in
// base64url, which exchange-service stores only as a hash, and a random version 4 UUID. Call it only from an
// event handler, so that the server's render never makes one.

const SECRET_BYTES = 32;

export function newAttempt(): CreationAttempt {
  const bytes = crypto.getRandomValues(new Uint8Array(SECRET_BYTES));
  return { idempotencyKey: crypto.randomUUID(), actionSecret: base64url(bytes) };
}

function base64url(bytes: Uint8Array): string {
  return btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

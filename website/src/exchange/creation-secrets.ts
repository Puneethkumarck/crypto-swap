"use client";

import type { CreationAttempt } from "@/api/guest-api";

// The browser makes the action secret and the idempotency key of a creation (ADR-0012): 32 random bytes in
// base64url, which exchange-service stores only as a hash, and a random version 4 UUID; and the idempotency key of a
// Refund Address it gives (#31). Call them only from an event handler, so that the server's render never makes one. Both come from crypto.getRandomValues, which every
// page has, and not crypto.randomUUID, which a page served over plain HTTP from a host other than localhost lacks.

const SECRET_BYTES = 32;
const UUID_BYTES = 16;

export function newAttempt(): CreationAttempt {
  const bytes = crypto.getRandomValues(new Uint8Array(SECRET_BYTES));
  return { idempotencyKey: uuidV4(), actionSecret: base64url(bytes) };
}

export function newIdempotencyKey(): string {
  return uuidV4();
}

// RFC 9562 version 4: 122 random bits, the version nibble set to 4 and the variant bits to 10.
function uuidV4(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(UUID_BYTES));
  bytes[6] = (bytes[6]! & 0x0f) | 0x40;
  bytes[8] = (bytes[8]! & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function base64url(bytes: Uint8Array): string {
  return btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

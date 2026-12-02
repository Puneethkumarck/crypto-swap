"use client";

import type { Exchange } from "@/api/guest-api";

// The Exchanges this browser created, with their action secrets, kept in the browser's local storage and never
// sent to the website's server (ADR-0009, ADR-0012). Storage can be missing or full (a private window, a
// blocked site), so a failure to write is reported, never thrown: the Guest still has the link to save.

export const STORAGE_KEY = "crypto-swap.exchanges";

export type KeptExchange = { exchange: Exchange; actionSecret: string; createdAt: string };

export function keepExchange(exchange: Exchange, actionSecret: string, now: Date = new Date()): boolean {
  try {
    const kept = { ...readKept(), [exchange.exchangeId]: { exchange, actionSecret, createdAt: now.toISOString() } };
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(kept));
    return true;
  } catch {
    return false;
  }
}

function readKept(): Record<string, KeptExchange> {
  const text = window.localStorage.getItem(STORAGE_KEY);
  if (!text) {
    return {};
  }
  try {
    const parsed: unknown = JSON.parse(text);
    return parsed && typeof parsed === "object" && !Array.isArray(parsed)
      ? (parsed as Record<string, KeptExchange>)
      : {};
  } catch {
    // Text another version wrote and this one cannot read is replaced rather than blocking the new Exchange.
    return {};
  }
}

"use client";

import type { Exchange } from "@/api/guest-api";

import { isActionSecret, isExchangeId } from "./private-link";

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

// A kept Exchange as the tracker lists it: what it shows, without the action secret and without the Status, which
// is only the Status at creation.
export type ListedExchange = {
  exchangeId: string;
  sendAmount: { value: string; asset: string };
  receive: string;
  createdAt: string;
};

// The last stored text listed, and its list: while the text is unchanged the same list is answered, so a component
// can read it on every render (useSyncExternalStore).
let lastListed: { text: string | null; exchanges: ListedExchange[] } | null = null;

// The Exchanges this browser kept, newest first, leaving out any entry this version cannot read. Null when the
// browser refuses to read its storage.
export function keptExchanges(): ListedExchange[] | null {
  let text: string | null;
  try {
    text = window.localStorage.getItem(STORAGE_KEY);
  } catch {
    return null;
  }
  if (lastListed?.text !== text) {
    lastListed = { text, exchanges: listAll(parseKept(text)) };
  }
  return lastListed.exchanges;
}

// Follows writes to the kept Exchanges from the browser's other tabs.
export function followKeptExchanges(changed: () => void): () => void {
  const onStorage = (event: StorageEvent) => {
    if (event.key === null || event.key === STORAGE_KEY) {
      changed();
    }
  };
  window.addEventListener("storage", onStorage);
  return () => window.removeEventListener("storage", onStorage);
}

function listAll(kept: Record<string, KeptExchange>): ListedExchange[] {
  return Object.entries(kept)
    .map(([exchangeId, entry]) => listed(exchangeId, entry))
    .filter((entry): entry is ListedExchange => entry !== null)
    .sort((one, other) => Date.parse(other.createdAt) - Date.parse(one.createdAt));
}

// The action secret this browser kept for the Exchange, or null when it kept none it can use.
// The Exchange ID is a UUID, which names the same Exchange in either letter case.
export function keptActionSecret(exchangeId: string): string | null {
  try {
    // Only entries stored under a name: never one every object inherits, such as `toString`.
    const entry: unknown = Object.entries(readKept()).find(
      ([kept]) => kept.toLowerCase() === exchangeId.toLowerCase(),
    )?.[1];
    return isRecord(entry) && typeof entry.actionSecret === "string" && isActionSecret(entry.actionSecret)
      ? entry.actionSecret
      : null;
  } catch {
    return null;
  }
}

// Stored text is whatever this or another version wrote, so every field is checked before it is used. The
// Exchange ID goes into a link, so it must be a UUID.
function listed(exchangeId: string, entry: unknown): ListedExchange | null {
  if (
    !isExchangeId(exchangeId) ||
    !isRecord(entry) ||
    !isRecord(entry.exchange) ||
    entry.exchange.exchangeId !== exchangeId
  ) {
    return null;
  }
  const { exchange, actionSecret, createdAt } = entry;
  const sendAmount = exchange.sendAmount;
  if (
    typeof actionSecret !== "string" ||
    !isActionSecret(actionSecret) ||
    typeof createdAt !== "string" ||
    Number.isNaN(Date.parse(createdAt)) ||
    !isRecord(sendAmount) ||
    typeof sendAmount.value !== "string" ||
    typeof sendAmount.asset !== "string" ||
    typeof exchange.receive !== "string"
  ) {
    return null;
  }
  return {
    exchangeId,
    sendAmount: { value: sendAmount.value, asset: sendAmount.asset },
    receive: exchange.receive,
    createdAt,
  };
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function readKept(): Record<string, KeptExchange> {
  return parseKept(window.localStorage.getItem(STORAGE_KEY));
}

function parseKept(text: string | null): Record<string, KeptExchange> {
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

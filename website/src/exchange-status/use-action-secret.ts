"use client";

import { useCallback, useSyncExternalStore } from "react";

import { keptActionSecret } from "@/exchange/exchange-store";
import { secretFromFragment } from "@/exchange/private-link";

// The action secret the status page holds for an Exchange (ADR-0009): the one its private link carries in the
// fragment, otherwise the one this browser kept when it created the Exchange, otherwise none. The server render and
// the hydration hold none, so no secret is ever in server-rendered HTML; the browser then reads the fragment and its
// storage. A secret from the link is never kept: this browser's storage lists only the Exchanges it created.
export function useActionSecret(exchangeId: string): string | null {
  const read = useCallback(
    () => secretFromFragment(window.location.hash) ?? keptActionSecret(exchangeId),
    [exchangeId],
  );
  return useSyncExternalStore(followFragment, read, holdNone);
}

function followFragment(changed: () => void): () => void {
  window.addEventListener("hashchange", changed);
  return () => window.removeEventListener("hashchange", changed);
}

function holdNone(): null {
  return null;
}

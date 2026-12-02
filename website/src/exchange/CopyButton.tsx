"use client";

import { useState } from "react";

// Copies a text to the clipboard. Where the browser has no clipboard or refuses it, the button says to copy by hand.

export const COPIED = "Copied";
export const COPY_BY_HAND = "Select it and copy it by hand";

export function CopyButton({ text, label }: { text: string; label: string }) {
  const [state, setState] = useState<"idle" | "copied" | "failed">("idle");

  const copy = async () => {
    try {
      if (!navigator.clipboard) {
        throw new Error("No clipboard");
      }
      await navigator.clipboard.writeText(text);
      setState("copied");
    } catch {
      setState("failed");
    }
  };

  return (
    <button type="button" className="copy-button" onClick={() => void copy()} aria-live="polite">
      {state === "copied" ? COPIED : state === "failed" ? COPY_BY_HAND : label}
    </button>
  );
}

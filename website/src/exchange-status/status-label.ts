import type { KnownStatus } from "@/api/guest-api";

// The Guest-facing name of each Status (CONTEXT.md). A Status exchange-service adds before the website knows
// it is shown by its own name.

const LABELS: Record<KnownStatus, string> = {
  WAITING: "Waiting",
  CONFIRMING: "Confirming",
  EXCHANGING: "Exchanging",
  SENDING: "Sending",
  FINISHED: "Finished",
  AWAITING_APPROVAL: "Awaiting Approval",
  VERIFYING: "Verifying",
  FAILED: "Failed",
  REFUND_PENDING: "Refund Pending",
  REFUNDED: "Refunded",
  EXPIRED: "Expired",
};

// Nothing follows these, so the status page stops asking. A Failed Exchange can still be refunded and an
// Expired one can still take a late deposit.
const FINAL: ReadonlySet<string> = new Set<KnownStatus>(["FINISHED", "REFUNDED"]);

export function statusLabel(status: string): string {
  return Object.hasOwn(LABELS, status) ? LABELS[status as KnownStatus] : status;
}

export function isFinalStatus(status: string): boolean {
  return FINAL.has(status);
}

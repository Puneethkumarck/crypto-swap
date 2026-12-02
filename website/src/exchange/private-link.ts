"use client";

// The private link of an Exchange is its status page with the action secret in the fragment,
// `/exchanges/{exchangeId}#secret=<secret>`: browsers send no fragment to any server (ADR-0009, ADR-0012).

// Any UUID, in either letter case. Anything else names no Exchange, so it is never put in a request path.
const EXCHANGE_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
// The base64url of the 32 random bytes `creation-secrets.ts` makes: anything else is not a secret the website made.
const ACTION_SECRET = /^[A-Za-z0-9_-]{43}$/;
const SECRET_FRAGMENT = /^#secret=(.*)$/;
const STATUS_PAGE_PATH = /^\/exchanges\/([^/]+)\/?$/;

export function isExchangeId(text: string): boolean {
  return EXCHANGE_ID.test(text);
}

export function isActionSecret(text: string): boolean {
  return ACTION_SECRET.test(text);
}

export function statusPagePath(exchangeId: string): string {
  return `/exchanges/${exchangeId}`;
}

export function privateLinkPath(exchangeId: string, actionSecret: string): string {
  return `${statusPagePath(exchangeId)}#secret=${actionSecret}`;
}

// The action secret a URL fragment carries, or null when it carries none the website could have made.
export function secretFromFragment(fragment: string): string | null {
  const actionSecret = SECRET_FRAGMENT.exec(fragment)?.[1];
  return actionSecret !== undefined && isActionSecret(actionSecret) ? actionSecret : null;
}

// What the tracker opens for an entry: the status page of an Exchange ID, or the path and secret of a pasted
// private link or status page address, on this origin whatever origin the link names. Null for anything else.
export function parseTrackerEntry(entry: string): string | null {
  const text = entry.trim();
  if (isExchangeId(text)) {
    return statusPagePath(text);
  }
  let url: URL;
  try {
    url = new URL(text);
  } catch {
    return null;
  }
  const exchangeId = STATUS_PAGE_PATH.exec(url.pathname)?.[1];
  if (exchangeId === undefined || !isExchangeId(exchangeId)) {
    return null;
  }
  const actionSecret = secretFromFragment(url.hash);
  return actionSecret === null ? statusPagePath(exchangeId) : privateLinkPath(exchangeId, actionSecret);
}

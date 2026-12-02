"use client";

import Link from "next/link";
import { useId, useState, useSyncExternalStore, type FormEvent } from "react";

import { formatDeadline } from "@/exchange-status/deadline";
import { followKeptExchanges, keptExchanges, type ListedExchange } from "@/exchange/exchange-store";
import { parseTrackerEntry, statusPagePath } from "@/exchange/private-link";

// The Guest's way back to an Exchange: a field that opens its status page by Exchange ID or private link, and the
// Exchanges this browser created, read from its storage only. The list links to the status page without the action
// secret; the status page finds it in this browser's storage itself.

export type PageOpener = (path: string) => void;

// A whole-page load: the fragment of a private link stays in the browser, as it does when the Guest opens the link.
const openPage: PageOpener = (path) => window.location.assign(path);

// What this browser kept; null when it refuses to read its storage, undefined while not read yet (the server render
// and hydration).
type Kept = ListedExchange[] | null | undefined;

function notReadYet(): undefined {
  return undefined;
}

export function ExchangeTracker({ open = openPage }: { open?: PageOpener }) {
  const ids = useId();
  const [entry, setEntry] = useState("");
  const [refused, setRefused] = useState(false);
  const kept: Kept = useSyncExternalStore(followKeptExchanges, keptExchanges, notReadYet);

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const path = parseTrackerEntry(entry);
    setRefused(path === null);
    if (path !== null) {
      open(path);
    }
  };

  const errorId = `${ids}-error`;
  const listId = `${ids}-list`;
  return (
    <div className="exchange-tracker">
      <form className="exchange-tracker__form" aria-label="Open an Exchange" noValidate onSubmit={submit}>
        <label className="exchange-tracker__field">
          <span className="exchange-tracker__label">Exchange ID or private link</span>
          {/* No name: a form submitted before hydration then carries no entry, so a pasted private link's secret
              never reaches the website's server in a query string. */}
          <input
            autoComplete="off"
            spellCheck={false}
            value={entry}
            aria-invalid={refused}
            aria-describedby={refused ? errorId : undefined}
            onChange={(event) => setEntry(event.target.value)}
          />
        </label>
        {refused && (
          <p id={errorId} className="exchange-tracker__message" role="alert">
            This is not an Exchange ID. Enter the Exchange ID, or paste the private link you saved.
          </p>
        )}
        <button type="submit">Open</button>
      </form>
      <section aria-labelledby={listId}>
        <h2 id={listId}>Exchanges created in this browser</h2>
        <KeptExchanges kept={kept} labelledBy={listId} />
      </section>
    </div>
  );
}

function KeptExchanges({ kept, labelledBy }: { kept: Kept; labelledBy: string }) {
  if (kept === undefined) {
    return null;
  }
  if (kept === null) {
    return (
      <p className="exchange-tracker__note">
        This browser does not let crypto-swap list the Exchanges created in it. Open one by its Exchange ID or the
        private link you saved.
      </p>
    );
  }
  if (kept.length === 0) {
    return <p className="exchange-tracker__note">No Exchange was created in this browser.</p>;
  }
  return (
    <ul className="exchange-tracker__list" aria-labelledby={labelledBy}>
      {kept.map((exchange) => (
        <li key={exchange.exchangeId}>
          <Link href={statusPagePath(exchange.exchangeId)}>{exchange.exchangeId}</Link>
          <span>{`${exchange.sendAmount.value} ${exchange.sendAmount.asset} for ${exchange.receive}`}</span>
          <span>
            Created <time dateTime={exchange.createdAt}>{formatDeadline(exchange.createdAt)}</time>
          </span>
        </li>
      ))}
    </ul>
  );
}

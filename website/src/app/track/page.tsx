import type { Metadata } from "next";

import { ExchangeTracker } from "@/tracker/ExchangeTracker";

export const metadata: Metadata = { title: "Track an Exchange | crypto-swap" };

// The tracker. The server renders only the field and the heading of the list: the Exchanges created in this browser
// are read from its storage after the page loads.
export default function TrackPage() {
  return (
    <main className="page">
      <h1>Track an Exchange</h1>
      <p>
        Enter the Exchange ID to see how your Exchange is going, or paste the private link you saved to also act on it.
      </p>
      <ExchangeTracker />
    </main>
  );
}

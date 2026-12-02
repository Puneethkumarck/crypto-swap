import type { Metadata } from "next";

import { ExchangeStatus } from "@/exchange-status/ExchangeStatus";

export const metadata: Metadata = { title: "Exchange status | crypto-swap" };

// The status page of one Exchange, at a URL that carries its Exchange ID. The server only passes the ID on;
// the Exchange is read from the browser.
export default async function ExchangeStatusPage({ params }: { params: Promise<{ exchangeId: string }> }) {
  const { exchangeId } = await params;
  return (
    <main className="page">
      <h1>Your Exchange</h1>
      <ExchangeStatus exchangeId={exchangeId} />
    </main>
  );
}

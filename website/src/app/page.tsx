import type { RequestedPair } from "@/exchange/ExchangeForm";
import { ExchangeFlow } from "@/exchange/ExchangeFlow";

type SearchParams = Record<string, string | string[] | undefined>;

// A link such as /?send=btc&receive=eth opens the form with that pair chosen.
export default async function HomePage({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const params = await searchParams;
  return (
    <main className="page">
      <h1>crypto-swap</h1>
      <p>Exchange crypto without an account.</p>
      <ExchangeFlow requested={requestedPair(params)} />
    </main>
  );
}

function requestedPair(params: SearchParams): RequestedPair {
  return { send: assetCode(params.send), receive: assetCode(params.receive) };
}

function assetCode(value: string | string[] | undefined): string | undefined {
  return typeof value === "string" ? value.toUpperCase() : undefined;
}

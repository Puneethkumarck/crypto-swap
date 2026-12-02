import { wellFormed } from "@/site/well-formed";

// Where a Guest can look up a transaction on each network exchange-service lists.
const EXPLORERS: Readonly<Record<string, string>> = {
  BITCOIN: "https://mempool.space/tx/",
  ETHEREUM: "https://etherscan.io/tx/",
};

// The block explorer's page of a transaction, or none for a network without one here. The hash is exchange-service's,
// but it is encoded as one path segment all the same, so a link can never leave the transaction page.
export function explorerLink(network: string, transactionHash: string): string | undefined {
  const explorer = Object.hasOwn(EXPLORERS, network) ? EXPLORERS[network] : undefined;
  return explorer && `${explorer}${encodeURIComponent(wellFormed(transactionHash))}`;
}

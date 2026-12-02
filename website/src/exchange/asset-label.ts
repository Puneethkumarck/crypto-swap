import type { Asset, AssetCode, Network } from "@/api/guest-api";

// How a Guest tells which network an Asset is on, so they do not send on the wrong one: a coin native to its
// network names the network, and a token names its standard (USDT on ERC-20).

type NetworkNames = { name: string; nativeCoin: AssetCode; tokenStandard?: string };

const NETWORKS: Record<Network, NetworkNames> = {
  BITCOIN: { name: "Bitcoin", nativeCoin: "BTC" },
  ETHEREUM: { name: "Ethereum", nativeCoin: "ETH", tokenStandard: "ERC-20" },
};

export function assetLabel(asset: Asset): string {
  // The answer is not checked against the document's enum, so a network added to exchange-service first
  // is shown by its own name rather than breaking the form.
  const network = NETWORKS[asset.network] as NetworkNames | undefined;
  if (!network) {
    return `${asset.code} on ${asset.network}`;
  }
  const where = asset.code === network.nativeCoin ? network.name : (network.tokenStandard ?? network.name);
  return `${asset.code} on ${where}`;
}

// The network a Guest must send on, with the token standard for a token: "Bitcoin", "Ethereum (ERC-20)".
export function networkLabel(asset: Asset): string {
  const network = NETWORKS[asset.network] as NetworkNames | undefined;
  if (!network) {
    return asset.network;
  }
  return asset.code === network.nativeCoin || !network.tokenStandard
    ? network.name
    : `${network.name} (${network.tokenStandard})`;
}

import type { Asset, AssetCode, Network } from "@/api/guest-api";

// How a Guest tells which network an Asset is on, so they do not send on the wrong one: a coin native to its
// network names the network, and a token names its standard (USDT on ERC-20).

type NetworkNames = { name: string; nativeCoin: AssetCode; tokenStandard?: string };

const NETWORKS: Record<Network, NetworkNames> = {
  BITCOIN: { name: "Bitcoin", nativeCoin: "BTC" },
  ETHEREUM: { name: "Ethereum", nativeCoin: "ETH", tokenStandard: "ERC-20" },
};

export function assetLabel(asset: Asset): string {
  const network = NETWORKS[asset.network];
  const where = asset.code === network.nativeCoin ? network.name : (network.tokenStandard ?? network.name);
  return `${asset.code} on ${where}`;
}

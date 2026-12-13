import Link from "next/link";

// The header on every page: the crypto-swap wordmark, set in text with the accent on "swap", linking home.
export function SiteHeader() {
  return (
    <header className="site-header">
      <Link className="site-header__wordmark" href="/">
        crypto-<span className="site-header__accent">swap</span>
      </Link>
    </header>
  );
}

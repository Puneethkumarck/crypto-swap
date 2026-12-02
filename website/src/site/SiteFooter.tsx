import Link from "next/link";

// The footer on every page: the tracker, and the pages that explain crypto-swap and reach support.
const INFORMATION_PAGES = [
  { href: "/how-it-works", label: "How it works" },
  { href: "/faq", label: "FAQ" },
  { href: "/terms", label: "Terms of Service" },
  { href: "/privacy", label: "Privacy Policy" },
  { href: "/aml-kyc", label: "AML/KYC policy" },
  { href: "/support", label: "Support" },
] as const;

export function SiteFooter() {
  return (
    <footer className="site-footer">
      <nav aria-label="Your Exchanges">
        <ul className="site-footer__links">
          <li>
            <Link href="/track">Track an Exchange</Link>
          </li>
        </ul>
      </nav>
      <nav aria-label="Information">
        <ul className="site-footer__links">
          {INFORMATION_PAGES.map((page) => (
            <li key={page.href}>
              <Link href={page.href}>{page.label}</Link>
            </li>
          ))}
        </ul>
      </nav>
    </footer>
  );
}

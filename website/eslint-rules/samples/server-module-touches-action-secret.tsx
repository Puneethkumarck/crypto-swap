// A deliberate violation of crypto-swap/action-secret-in-client-only (ADR-0012), kept so a
// test can prove the rule fires. It has no 'use client' directive, so it is server code.
// Excluded from lint, tsc and the Next build.
export default function ServerRenderedPage({ actionSecret }: { actionSecret: string }) {
  return <p>{actionSecret}</p>;
}

// The address Guests write to support at. No address is decided yet, so a build without NEXT_PUBLIC_SUPPORT_EMAIL
// uses a reserved .example domain (RFC 2606) that can never deliver a Guest's documents to a stranger.
export const PLACEHOLDER_SUPPORT_EMAIL = "support@crypto-swap.example";

export function supportEmail(configured: string | undefined): string {
  const address = configured?.trim();
  return address ? address : PLACEHOLDER_SUPPORT_EMAIL;
}

// Next inlines this reference when the website is built; build.gradle makes the value an input of nextBuild.
export const SUPPORT_EMAIL = supportEmail(process.env.NEXT_PUBLIC_SUPPORT_EMAIL);

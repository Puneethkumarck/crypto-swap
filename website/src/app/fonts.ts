import localFont from "next/font/local";

// Inter, served from the site's own origin: next build copies the file from the pinned npm package into the build
// output, so no page asks a third-party font host for it.
export const inter = localFont({
  src: "../../node_modules/@fontsource-variable/inter/files/inter-latin-wght-normal.woff2",
  weight: "100 900",
  display: "swap",
  variable: "--font-inter",
});

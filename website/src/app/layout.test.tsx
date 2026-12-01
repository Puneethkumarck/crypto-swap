import { renderToStaticMarkup } from "react-dom/server";

import RootLayout, { viewport } from "./layout";

describe("RootLayout", () => {
  it("marks the document as English", () => {
    const html = renderToStaticMarkup(
      <RootLayout>
        <p>content</p>
      </RootLayout>,
    );

    expect(html).toMatch(/^<html lang="en">/);
    expect(html).toContain("<p>content</p>");
  });

  it("closes every page with the footer that links the information pages", () => {
    const html = renderToStaticMarkup(
      <RootLayout>
        <p>content</p>
      </RootLayout>,
    );

    expect(html).toMatch(/<p>content<\/p><footer class="site-footer">.*<\/footer><\/body>/);
    expect(html).toContain('href="/support"');
  });

  it("scales pages to the device width", () => {
    expect(viewport).toEqual({ width: "device-width", initialScale: 1 });
  });
});

import { render, screen } from "@testing-library/react";
import { renderToStaticMarkup } from "react-dom/server";

describe("SupportPage", () => {
  const fetch = vi.fn();

  beforeEach(() => {
    vi.stubGlobal("fetch", fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.unstubAllEnvs();
    vi.clearAllMocks();
    vi.resetModules();
  });

  async function supportPageBuiltWith(supportEmail: string | undefined) {
    vi.stubEnv("NEXT_PUBLIC_SUPPORT_EMAIL", supportEmail);
    vi.resetModules();
    const { default: SupportPage } = await import("./page");
    return SupportPage;
  }

  it("is headed Support and gives the placeholder support address when none is configured", async () => {
    const SupportPage = await supportPageBuiltWith(undefined);

    render(<SupportPage />);

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Support");
    expect(screen.getByRole("link", { name: "support@crypto-swap.example" })).toHaveAttribute(
      "href",
      "mailto:support@crypto-swap.example",
    );
  });

  it("gives the configured support address", async () => {
    const SupportPage = await supportPageBuiltWith("help@example.org");

    render(<SupportPage />);

    expect(screen.getByRole("link", { name: "help@example.org" })).toHaveAttribute("href", "mailto:help@example.org");
  });

  it("carries the form that writes to support", async () => {
    const SupportPage = await supportPageBuiltWith(undefined);

    render(<SupportPage />);

    expect(screen.getByRole("form", { name: "Write to support" })).toBeInTheDocument();
  });

  it("calls no backend route while the server renders it", async () => {
    const SupportPage = await supportPageBuiltWith(undefined);

    renderToStaticMarkup(<SupportPage />);

    expect(fetch).not.toHaveBeenCalled();
  });
});

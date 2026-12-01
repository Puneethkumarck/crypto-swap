import { supportEmail } from "./support-email";

describe("supportEmail", () => {
  it("is the reserved placeholder when no address is configured", () => {
    expect(supportEmail(undefined)).toBe("support@crypto-swap.example");
  });

  it("is the reserved placeholder when the configured address is blank", () => {
    expect(supportEmail("  ")).toBe("support@crypto-swap.example");
  });

  it("is the configured address, without surrounding spaces", () => {
    expect(supportEmail(" help@example.org ")).toBe("help@example.org");
  });
});

describe("SUPPORT_EMAIL", () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.resetModules();
  });

  it("reads NEXT_PUBLIC_SUPPORT_EMAIL", async () => {
    vi.stubEnv("NEXT_PUBLIC_SUPPORT_EMAIL", "help@example.org");
    vi.resetModules();

    const { SUPPORT_EMAIL } = await import("./support-email");

    expect(SUPPORT_EMAIL).toBe("help@example.org");
  });

  it("falls back to the placeholder when NEXT_PUBLIC_SUPPORT_EMAIL is unset", async () => {
    vi.stubEnv("NEXT_PUBLIC_SUPPORT_EMAIL", undefined);
    vi.resetModules();

    const { SUPPORT_EMAIL } = await import("./support-email");

    expect(SUPPORT_EMAIL).toBe("support@crypto-swap.example");
  });
});

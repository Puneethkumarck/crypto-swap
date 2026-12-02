import { act, renderHook } from "@testing-library/react";
import { renderToStaticMarkup } from "react-dom/server";
import { createElement } from "react";

import { STORAGE_KEY } from "@/exchange/exchange-store";
import { EXCHANGE_ID, exchangeBody } from "@/test/fake-exchange-service";

import { useActionSecret } from "./use-action-secret";

const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
const KEPT_SECRET = "B".repeat(43);

describe("useActionSecret", () => {
  afterEach(() => {
    window.localStorage.clear();
    window.history.replaceState(null, "", "/");
  });

  const openedAt = (fragment: string) => window.history.replaceState(null, "", `/exchanges/${EXCHANGE_ID}${fragment}`);
  const keep = (actionSecret: string) =>
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        [EXCHANGE_ID]: { exchange: exchangeBody(), actionSecret, createdAt: "2026-12-02T10:00:00.000Z" },
      }),
    );

  it("holds the secret of the private link", () => {
    openedAt(`#secret=${SECRET}`);

    const { result } = renderHook(() => useActionSecret(EXCHANGE_ID));

    expect(result.current).toBe(SECRET);
  });

  it("holds the secret this browser kept when the link carries none", () => {
    keep(KEPT_SECRET);

    const { result } = renderHook(() => useActionSecret(EXCHANGE_ID));

    expect(result.current).toBe(KEPT_SECRET);
  });

  it("holds the link's secret over the one this browser kept", () => {
    openedAt(`#secret=${SECRET}`);
    keep(KEPT_SECRET);

    const { result } = renderHook(() => useActionSecret(EXCHANGE_ID));

    expect(result.current).toBe(SECRET);
  });

  it("holds the kept secret when the link's secret is malformed", () => {
    openedAt("#secret=abc");
    keep(KEPT_SECRET);

    const { result } = renderHook(() => useActionSecret(EXCHANGE_ID));

    expect(result.current).toBe(KEPT_SECRET);
  });

  it("holds none without a link secret or a kept one", () => {
    const { result } = renderHook(() => useActionSecret(EXCHANGE_ID));

    expect(result.current).toBeNull();
  });

  it("follows the fragment when it changes", () => {
    const { result } = renderHook(() => useActionSecret(EXCHANGE_ID));

    act(() => {
      window.history.replaceState(null, "", `#secret=${SECRET}`);
      window.dispatchEvent(new HashChangeEvent("hashchange"));
    });

    expect(result.current).toBe(SECRET);
  });

  it("holds none while the server renders", () => {
    openedAt(`#secret=${SECRET}`);
    keep(KEPT_SECRET);
    let held: string | null | undefined;
    function Probe() {
      held = useActionSecret(EXCHANGE_ID);
      return null;
    }

    renderToStaticMarkup(createElement(Probe));

    expect(held).toBeNull();
  });
});

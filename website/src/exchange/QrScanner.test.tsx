import { fireEvent, render, screen, waitFor } from "@testing-library/react";

import { CAMERA_UNAVAILABLE, QrScanner, scanWithCamera, type Scan } from "./QrScanner";

describe("QrScanner", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  const startScanning = () => fireEvent.click(screen.getByRole("button", { name: "Scan QR code" }));

  it("hands over the address a scanned code holds and stops the camera", async () => {
    const onScanned = vi.fn();
    let signal: AbortSignal | undefined;
    const scan: Scan = (_, given) => {
      signal = given;
      return Promise.resolve("bitcoin:bc1qrecipient?amount=0.5");
    };
    render(<QrScanner onScanned={onScanned} scan={scan} />);

    startScanning();

    await waitFor(() => expect(screen.queryByLabelText("Camera")).not.toBeInTheDocument());
    expect(onScanned).toHaveBeenCalledWith("bc1qrecipient");
    expect(signal?.aborted).toBe(true);
  });

  it("shows the camera while scanning", () => {
    render(<QrScanner onScanned={vi.fn()} scan={() => new Promise<string>(() => {})} />);

    startScanning();

    expect(screen.getByLabelText("Camera")).toBeInTheDocument();
  });

  it("says to paste the address when the camera cannot be used", async () => {
    const onScanned = vi.fn();
    render(
      <QrScanner onScanned={onScanned} scan={() => Promise.reject(new DOMException("Denied", "NotAllowedError"))} />,
    );

    startScanning();

    expect(await screen.findByRole("alert")).toHaveTextContent(CAMERA_UNAVAILABLE);
    expect(onScanned).not.toHaveBeenCalled();
  });

  it("stops the camera when the Guest stops scanning", () => {
    let signal: AbortSignal | undefined;
    const scan: Scan = (_, given) => {
      signal = given;
      return new Promise<string>(() => {});
    };
    render(<QrScanner onScanned={vi.fn()} scan={scan} />);
    startScanning();

    fireEvent.click(screen.getByRole("button", { name: "Stop scanning" }));

    expect(signal?.aborted).toBe(true);
    expect(screen.getByRole("button", { name: "Scan QR code" })).toBeInTheDocument();
  });

  it("refuses to scan in a browser without a camera", async () => {
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: undefined });

    await expect(scanWithCamera(document.createElement("video"), new AbortController().signal)).rejects.toThrow(
      "No camera",
    );
  });

  it("stops the camera when access is given after the Guest stopped", async () => {
    const stop = vi.fn();
    const stream = { getTracks: () => [{ stop }] };
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: { getUserMedia: () => Promise.resolve(stream) } });
    const controller = new AbortController();
    controller.abort();

    await expect(scanWithCamera(document.createElement("video"), controller.signal)).rejects.toThrow(
      "Scanning stopped",
    );
    expect(stop).toHaveBeenCalled();
  });
});

"use client";

import { useEffect, useRef, useState } from "react";

import { addressFromQr } from "./qr-address";
import { decodeQr } from "./qr-code";

// Reads a Recipient Address from a QR code with the device's camera. The camera is behind `scan`, so tests give
// a fake one: it resolves with the text of the first code it reads, and stops the camera when the signal aborts.
export type Scan = (video: HTMLVideoElement | null, signal: AbortSignal) => Promise<string>;

export const CAMERA_UNAVAILABLE = "The camera cannot be used here. Paste the address instead.";

export function QrScanner({
  onScanned,
  scan = scanWithCamera,
  describedBy,
}: {
  onScanned: (address: string) => void;
  scan?: Scan;
  describedBy?: string;
}) {
  const video = useRef<HTMLVideoElement>(null);
  const [scanning, setScanning] = useState(false);
  const [failed, setFailed] = useState(false);
  // The latest callback, so a parent's re-render does not restart the camera.
  const scanned = useRef(onScanned);
  useEffect(() => {
    scanned.current = onScanned;
  }, [onScanned]);

  useEffect(() => {
    if (!scanning) {
      return;
    }
    const controller = new AbortController();
    scan(video.current, controller.signal).then(
      (text) => {
        if (!controller.signal.aborted) {
          setScanning(false);
          scanned.current(addressFromQr(text));
        }
      },
      () => {
        if (!controller.signal.aborted) {
          setScanning(false);
          setFailed(true);
        }
      },
    );
    return () => controller.abort();
  }, [scanning, scan]);

  const start = () => {
    setFailed(false);
    setScanning(true);
  };

  return (
    <div className="qr-scanner">
      {scanning ? (
        <>
          <video ref={video} className="qr-scanner__video" muted playsInline aria-label="Camera" />
          <button type="button" onClick={() => setScanning(false)}>
            Stop scanning
          </button>
        </>
      ) : (
        <button type="button" onClick={start} aria-describedby={describedBy}>
          Scan QR code
        </button>
      )}
      {failed && (
        <p className="exchange-form__message" role="alert">
          {CAMERA_UNAVAILABLE}
        </p>
      )}
    </div>
  );
}

// The rear camera, one frame per animation frame drawn to a canvas and read with jsQR, until a code is read or the
// signal aborts. The camera is stopped either way.
export async function scanWithCamera(video: HTMLVideoElement | null, signal: AbortSignal): Promise<string> {
  if (!video || !navigator.mediaDevices?.getUserMedia) {
    throw new Error("No camera");
  }
  const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" }, audio: false });
  const stop = () => stream.getTracks().forEach((track) => track.stop());
  if (signal.aborted) {
    stop();
    throw new DOMException("Scanning stopped", "AbortError");
  }
  signal.addEventListener("abort", stop, { once: true });
  try {
    video.srcObject = stream;
    await video.play();
    const canvas = document.createElement("canvas");
    const context = canvas.getContext("2d", { willReadFrequently: true });
    if (!context) {
      throw new Error("No canvas");
    }
    return await new Promise<string>((resolve, reject) => {
      const frame = () => {
        if (signal.aborted) {
          reject(new DOMException("Scanning stopped", "AbortError"));
          return;
        }
        const { videoWidth: width, videoHeight: height } = video;
        if (width > 0 && height > 0) {
          canvas.width = width;
          canvas.height = height;
          context.drawImage(video, 0, 0, width, height);
          const text = decodeQr(context.getImageData(0, 0, width, height).data, width, height);
          if (text) {
            resolve(text);
            return;
          }
        }
        requestAnimationFrame(frame);
      };
      requestAnimationFrame(frame);
    });
  } finally {
    signal.removeEventListener("abort", stop);
    stop();
  }
}

import { decodeQr, qrMatrix } from "./qr-code";

// Draws a matrix as RGBA pixels with a quiet zone, as a camera frame of a printed code would show it.
function rasterise(matrix: boolean[][], scale = 4, quiet = 4) {
  const size = (matrix.length + quiet * 2) * scale;
  const pixels = new Uint8ClampedArray(size * size * 4).fill(255);
  matrix.forEach((row, r) =>
    row.forEach((dark, c) => {
      if (!dark) {
        return;
      }
      for (let y = 0; y < scale; y++) {
        for (let x = 0; x < scale; x++) {
          const at = (((r + quiet) * scale + y) * size + (c + quiet) * scale + x) * 4;
          pixels.set([0, 0, 0, 255], at);
        }
      }
    }),
  );
  return { pixels, size };
}

describe("QR codes", () => {
  it("draws a square matrix for a Deposit Address", () => {
    const matrix = qrMatrix("bc1qdeposit");

    expect(matrix.length).toBeGreaterThanOrEqual(21);
    expect(matrix.every((row) => row.length === matrix.length)).toBe(true);
  });

  it("reads back the text a drawn code holds", () => {
    const { pixels, size } = rasterise(qrMatrix("bc1qdeposit"));

    expect(decodeQr(pixels, size, size)).toBe("bc1qdeposit");
  });

  it("reads nothing from a frame without a code", () => {
    const blank = new Uint8ClampedArray(100 * 100 * 4).fill(255);

    expect(decodeQr(blank, 100, 100)).toBeNull();
  });
});

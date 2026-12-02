import jsQR from "jsqr";
import qrcode from "qrcode-generator";

// QR codes both ways: the matrix of dark modules for a text (the Deposit Address shown to the Guest), and the
// text held by a camera frame (a Recipient Address the Guest scans). Pure functions, so neither needs a camera.

export function qrMatrix(text: string): boolean[][] {
  const code = qrcode(0, "M");
  code.addData(text);
  code.make();
  const size = code.getModuleCount();
  return Array.from({ length: size }, (_, row) => Array.from({ length: size }, (_, col) => code.isDark(row, col)));
}

// pixels: RGBA bytes, row by row, as a canvas's ImageData holds them.
export function decodeQr(pixels: Uint8ClampedArray, width: number, height: number): string | null {
  return jsQR(pixels, width, height, { inversionAttempts: "attemptBoth" })?.data ?? null;
}

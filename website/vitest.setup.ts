import "@testing-library/jest-dom/vitest";

// next/font/local is replaced by next build's compiler and is empty at runtime, so unit tests get fixed class names.
vi.mock("next/font/local", () => ({
  default: () => ({ className: "font-inter", variable: "font-inter-variable", style: { fontFamily: "Inter" } }),
}));

// A legal page before its text exists: the text depends on the jurisdiction, which is not yet chosen (#3), and is
// supplied separately. The notice is the same on every legal page so none can pass for the document in force.

export const PLACEHOLDER_NOTICE =
  "Placeholder text. This is not the document in force; the final text will replace it.";

export function LegalPlaceholder({ title }: { title: string }) {
  return (
    <main className="page prose">
      <h1>{title}</h1>
      <p role="note" className="legal-placeholder">
        {PLACEHOLDER_NOTICE}
      </p>
      <p>[Placeholder] The {title} of crypto-swap will be published here.</p>
      <p>[Placeholder] Its text depends on the jurisdiction crypto-swap operates in and is supplied separately.</p>
    </main>
  );
}

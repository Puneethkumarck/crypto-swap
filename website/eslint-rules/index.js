// crypto-swap's own ESLint rules.

const SECRET_NAME = /action[_-]?secret/i;

function isClientModule(program) {
  const first = program.body[0];
  return first?.type === "ExpressionStatement" && first.directive === "use client";
}

// ADR-0012: the action secret exists only in browser code, never in code the server renders.
// A module is client code when its first statement is the 'use client' directive.
const actionSecretInClientOnly = {
  meta: {
    type: "problem",
    docs: { description: "Only a 'use client' module may refer to the action secret (ADR-0012)." },
    schema: [],
    messages: {
      notClient:
        "'{{name}}' refers to the action secret, which exists only in browser code (ADR-0012). Move it to a module that starts with 'use client'.",
    },
  },
  create(context) {
    if (isClientModule(context.sourceCode.ast)) {
      return {};
    }
    // A shorthand property or import is two nodes at one place; report the place once.
    const reported = new Set();
    const report = (node, name) => {
      const place = node.range.join(":");
      if (!reported.has(place)) {
        reported.add(place);
        context.report({ node, messageId: "notClient", data: { name } });
      }
    };
    const checkSource = (source) => {
      if (source?.type === "Literal" && typeof source.value === "string" && SECRET_NAME.test(source.value)) {
        report(source, source.value);
      }
    };
    return {
      Identifier(node) {
        if (SECRET_NAME.test(node.name)) {
          report(node, node.name);
        }
      },
      JSXIdentifier(node) {
        if (SECRET_NAME.test(node.name)) {
          report(node, node.name);
        }
      },
      ImportDeclaration(node) {
        checkSource(node.source);
      },
      ExportNamedDeclaration(node) {
        checkSource(node.source);
      },
      ExportAllDeclaration(node) {
        checkSource(node.source);
      },
      ImportExpression(node) {
        checkSource(node.source);
      },
    };
  },
};

const plugin = {
  meta: { name: "eslint-plugin-crypto-swap" },
  rules: { "action-secret-in-client-only": actionSecretInClientOnly },
};

export default plugin;

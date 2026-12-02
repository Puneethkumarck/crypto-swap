// crypto-swap's own ESLint rules.

// "action secret" as a whole word in camelCase, PascalCase, snake or kebab case; not transactionSecret.
const SECRET_NAME = /(?:^|[^A-Za-z])(?:action|Action|ACTION)[_-]?(?:secret|Secret|SECRET)|[a-z0-9]Action[_-]?Secret/;

// A module is client code when its directive prologue holds 'use client'.
function isClientModule(program) {
  for (const statement of program.body) {
    if (statement.type !== "ExpressionStatement" || typeof statement.directive !== "string") {
      return false;
    }
    if (statement.directive === "use client") {
      return true;
    }
  }
  return false;
}

// ADR-0012: the action secret exists only in browser code, never in code the server renders.
// The rule enforces the module boundary. Next also renders client modules on the server, so
// that a client module makes and reads the secret only in event handlers, effects and the client
// snapshot of a useSyncExternalStore whose server snapshot holds none stays a
// review matter.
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
      // A name looked up by string: process.env["ACTION_SECRET"], cookies().get("action-secret").
      Literal(node) {
        if (typeof node.value === "string" && SECRET_NAME.test(node.value)) {
          report(node, node.value);
        }
      },
      TemplateElement(node) {
        if (SECRET_NAME.test(node.value.cooked ?? node.value.raw)) {
          report(node, node.value.raw);
        }
      },
    };
  },
};

const plugin = {
  meta: { name: "eslint-plugin-crypto-swap" },
  rules: { "action-secret-in-client-only": actionSecretInClientOnly },
};

export default plugin;

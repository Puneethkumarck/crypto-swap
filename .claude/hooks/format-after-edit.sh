#!/usr/bin/env bash
# PostToolUse hook for Edit and Write: after a Java file or a website source file
# changes, put the sources in the project format (Spotless for the backend, Prettier
# for the website). It never blocks; `make fast` reports what is left.
if ! command -v jq >/dev/null 2>&1; then
  echo "crypto-swap agent hooks need jq (https://jqlang.org); this hook did nothing." >&2
  exit 1
fi
file=$(jq -r '.tool_input.file_path // .tool_response.filePath // empty')
case "$file" in
  *.java) cd "$CLAUDE_PROJECT_DIR" && make fmt >/dev/null 2>&1 ;;
  */website/node_modules/* | */website/.next/*) ;;
  */website/*.ts | */website/*.tsx | */website/*.mts | */website/*.cts | */website/*.js | */website/*.jsx | \
    */website/*.mjs | */website/*.cjs | */website/*.css | */website/*.json | */website/*.md | */website/*.yml | */website/*.yaml)
    cd "$CLAUDE_PROJECT_DIR" && make fmt >/dev/null 2>&1 ;;
esac
exit 0

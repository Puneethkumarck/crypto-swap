#!/usr/bin/env bash
# PostToolUse hook for Edit and Write: put the one file that changed in the project format,
# Spotless for a Java file and Prettier for a website source file. It runs in the checkout
# that holds the file, so an agent's worktree formats its own copy, and it formats only that
# file: formatting every build after each edit cost an agent seconds per edit. It never
# blocks; `make fast` reports what is left.
if ! command -v jq >/dev/null 2>&1; then
  echo "crypto-swap agent hooks need jq (https://jqlang.org); this hook did nothing." >&2
  exit 1
fi
file=$(jq -r '.tool_input.file_path // .tool_response.filePath // empty')
[ -f "$file" ] || exit 0
root=$(git -C "$(dirname "$file")" rev-parse --show-toplevel 2>/dev/null) || exit 0

case "$file" in
  */website/node_modules/* | */website/.next/*) ;;
  *.java)
    # The included build that holds the file: the nearest directory with its own settings.gradle.
    dir=$(dirname "$file")
    while [ "$dir" != "$root" ] && [ "$dir" != / ] && [ ! -f "$dir/settings.gradle" ]; do
      dir=$(dirname "$dir")
    done
    if [ "$dir" != "$root" ] && [ "$dir" != / ]; then
      cd "$root" && ./gradlew -q -p "$dir" spotlessApply -PspotlessIdeHook="$file" >/dev/null 2>&1
    fi
    ;;
  */website/*.ts | */website/*.tsx | */website/*.mts | */website/*.cts | */website/*.js | */website/*.jsx | \
    */website/*.mjs | */website/*.cjs | */website/*.css | */website/*.json | */website/*.md | */website/*.yml | */website/*.yaml)
    prettier="$root/website/node_modules/.bin/prettier"
    if [ -x "$prettier" ] && command -v node >/dev/null 2>&1; then
      cd "$root/website" && "$prettier" --write --ignore-unknown "$file" >/dev/null 2>&1
    else
      # No installed Prettier or Node on the PATH yet: the Gradle task downloads both.
      cd "$root" && make fmt >/dev/null 2>&1
    fi
    ;;
esac
exit 0

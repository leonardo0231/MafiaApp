#!/usr/bin/env bash
set -euo pipefail
[[ "$TAG" =~ ^v(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$ ]] || exit 1
code=$((BASH_REMATCH[1]*1000000+BASH_REMATCH[2]*1000+BASH_REMATCH[3]))
(( code > 0 ))
echo "VERSION_NAME=${TAG#v}" >> "$GITHUB_ENV"
echo "VERSION_CODE=$code" >> "$GITHUB_ENV"

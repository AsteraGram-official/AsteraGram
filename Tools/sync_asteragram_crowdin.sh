#!/usr/bin/env bash
# Explicitly invoked only. APK builds never depend on Crowdin availability or tokens.
set -euo pipefail

cd "$(dirname "$0")/.."
mode="${1:-}"
case "$mode" in
  check) exec python3 Tools/check_asteragram_translations.py ;;
  upload-source|download) ;;
  *) echo 'Usage: Tools/sync_asteragram_crowdin.sh {check|upload-source|download}' >&2; exit 2 ;;
esac
: "${CROWDIN_PERSONAL_TOKEN:?Set the Crowdin CLI token in the environment}"
command -v crowdin >/dev/null || { echo 'Install the official Crowdin CLI first.' >&2; exit 1; }

if [[ "$mode" == 'upload-source' ]]; then
  python3 Tools/check_asteragram_translations.py
  exec crowdin upload sources --config crowdin.yml --no-progress
fi

tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp/TMessagesProj/src/main/res/values"
cp TMessagesProj/src/main/res/values/asteragram.xml "$tmp/TMessagesProj/src/main/res/values/"
crowdin download translations --config "$PWD/crowdin.yml" --base-path "$tmp" --no-progress
python3 Tools/check_asteragram_translations.py --import-dir "$tmp"

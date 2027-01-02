#!/usr/bin/env bash
# Löscht die Dateien (APK, ZIP) aller Releases vor v5.0.0. Releases, Tags und Patchnotes bleiben.
# Ohne Argument wird nur aufgelistet. Zum Löschen: scripts/remove_old_release_assets.sh --delete
# Braucht `gh` mit Schreibrecht auf Joshiw05/stickpump.
set -euo pipefail
repo=Joshiw05/stickpump
gh api --paginate "repos/$repo/releases?per_page=100" \
  --jq '.[] | .tag_name as $t | .assets[] | "\($t)\t\(.id)\t\(.name)"' |
while IFS=$'\t' read -r tag id name; do
  v=${tag#v}; major=${v%%.*}
  [[ $major =~ ^[0-9]+$ ]] || continue
  (( major < 5 )) || continue
  if [[ ${1:-} == --delete ]]; then
    gh api -X DELETE "repos/$repo/releases/assets/$id" && echo "gelöscht: $tag $name"
  else
    echo "würde löschen: $tag $name"
  fi
done

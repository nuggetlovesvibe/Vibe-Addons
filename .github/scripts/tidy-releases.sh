#!/usr/bin/env bash
# Brings older GitHub Releases in line with the current layout: one release per mod version,
# titled "Vibe Addons X" (no Minecraft version), with one jar per Minecraft version named
# Vibe-Addons-<mc>.jar. Safe to run again: it only changes releases that still differ.
set -euo pipefail
REPO="$1"
API="repos/$REPO/releases"
list() { gh api "$API?per_page=100" --jq '.[] | "\(.id) \(.tag_name)"'; }

# 1. Fold separate per-Minecraft releases (tag v<X>-mc<MC>) into the main v<X> release.
list | while read -r ID TAG; do
  [[ "$TAG" =~ ^(.+)-mc([0-9.]+)$ ]] || continue
  BASE=${BASH_REMATCH[1]}; MC=${BASH_REMATCH[2]}
  gh api "$API/tags/$BASE" --silent 2>/dev/null || continue
  D=$(mktemp -d)
  gh release download "$TAG" -R "$REPO" -p "Vibe-Addons-$MC.jar" -D "$D"
  gh release upload "$BASE" "$D/Vibe-Addons-$MC.jar" -R "$REPO" --clobber
  BID=$(gh api "$API/tags/$BASE" --jq .id)
  BODY=$(gh api "$API/$BID" --jq '.body // ""')
  if ! grep -q "Vibe-Addons-$MC.jar" <<< "$BODY"; then
    LINE="## [⬇ Download Vibe Addons ${BASE#v} for Minecraft $MC](https://github.com/$REPO/releases/download/$BASE/Vibe-Addons-$MC.jar)"
    BODY=$(awk -v l="$LINE" 'NR==1{print; print l; next} {print}' <<< "$BODY" |
      sed -E "s/Fabric Loader\]\(([^)]*)\) for Minecraft [0-9.]+\./Fabric Loader](\1) for your Minecraft version./; s/Fabric API\]\(([^)]*)\) for [0-9.]+\./Fabric API](\1) for the same version./")
    gh api -X PATCH "$API/$BID" -f body="$BODY" --silent
  fi
  gh release delete "$TAG" -R "$REPO" --yes --cleanup-tag
done

# 2. Every release: Minecraft-labelled jar names only, and no Minecraft version in the title.
list | while read -r ID TAG; do
  ASSETS=$(gh api "$API/$ID" --jq '.assets[] | "\(.id) \(.name)"')
  if grep -q ' Vibe-Addons\.jar$' <<< "$ASSETS"; then
    AID=$(awk '$2=="Vibe-Addons.jar"{print $1}' <<< "$ASSETS")
    if grep -q ' Vibe-Addons-26\.2\.jar$' <<< "$ASSETS"; then
      gh api -X DELETE "$API/assets/$AID" --silent
    else
      # Everything released before Minecraft 26.3 support was a 26.2 build.
      gh api -X PATCH "$API/assets/$AID" -f name=Vibe-Addons-26.2.jar --silent
    fi
  fi
  # Versioned duplicates (Vibe-Addons-1.32.5-mc26.2.jar) of the labelled jar.
  gh api "$API/$ID" --jq '.assets[] | select(.name | test("^Vibe-Addons-.+-mc[0-9.]+\\.jar$")) | .id' |
  while read -r AID; do gh api -X DELETE "$API/assets/$AID" --silent; done
  NAME=$(gh api "$API/$ID" --jq '.name // ""')
  BODY=$(gh api "$API/$ID" --jq '.body // ""')
  NEWNAME=$(sed -E 's/ \(MC [0-9.]+\)$//' <<< "$NAME")
  NEWBODY=$(sed -E 's#Download Vibe Addons ([0-9.]+)\]\(([^)]*)/Vibe-Addons\.jar\)#Download Vibe Addons \1 for Minecraft 26.2](\2/Vibe-Addons-26.2.jar)#' <<< "$BODY")
  if [ "$NAME" != "$NEWNAME" ] || [ "$BODY" != "$NEWBODY" ]; then
    gh api -X PATCH "$API/$ID" -f name="$NEWNAME" -f body="$NEWBODY" --silent
  fi
done

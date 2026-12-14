#!/usr/bin/env bash
# Validates specs/: feature-spec front matter, unique spec numbers, requirement IDs.
# Run locally with `bash specs/check.sh`; CI runs it in pr-hygiene.yml (spec-link).
set -uo pipefail
cd "$(dirname "$0")"
fail=0
err() { echo "::error file=specs/$1::$2"; fail=1; }
statuses='Draft|In Review|Approved|In Progress|Implemented|Superseded|Rejected'

seen=" "
for f in features/[0-9][0-9][0-9][0-9]-*.md; do
  num=${f#features/}; num=${num%%-*}
  if [ "$(head -1 "$f")" != "---" ]; then err "$f" "missing YAML front matter"; continue; fi
  fm=$(awk 'NR==1{next} /^---$/{exit} {print}' "$f")
  id=$(printf '%s\n' "$fm" | sed -n 's/^id: *//p' | tr -d '"' | tr -d "'")
  [ "$id" = "$num" ] || err "$f" "id '$id' doesn't match the filename number $num"
  printf '%s\n' "$fm" | grep -q '^title: ..*' || err "$f" "missing title"
  printf '%s\n' "$fm" | grep -Eq "^status: ($statuses) *(#.*)?$" || err "$f" "status must be one of: $statuses"
  case "$seen" in *" $num "*) err "$f" "duplicate spec number $num" ;; esac
  seen="$seen$num "
done

defined=$(grep -oE '^\| REQ-[A-Z]+-[0-9]{3}' product/requirements.md | tr -d '| ')
dups=$(printf '%s\n' "$defined" | sort | uniq -d | tr '\n' ' ')
[ -z "$dups" ] || err product/requirements.md "requirement IDs defined more than once: $dups"
for r in $(grep -ohE 'REQ-[A-Z]+-[0-9]{3}' features/[0-9]*.md | sort -u); do
  printf '%s\n' "$defined" | grep -qx "$r" || err features "$r is cited but not defined in product/requirements.md"
done

[ "$fail" = 0 ] && echo "specs OK"
exit "$fail"

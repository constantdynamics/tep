#!/usr/bin/env bash
# For the Claude task "Omcirkelen": waits until the release of a version is out, at most 9 minutes per run (so it fits in
# one command), and says what went wrong if it will not come.
#
#   tools/wacht-op-release.sh <versie> [<pr-nummer>]
#
# Exit codes: 0 the release is there with tep.apk, the fixed name that is uploaded last (prints the links) · 1 not
# yet, run it again · 2 the build of the pull request failed · 3 the pull request was closed without a merge · 4 the
# robot (.github/workflows/omcirkel.yml) did not merge it, see its comment · 5 the release run on the default branch
# failed.
# Only `gh api` (REST) is used, nothing else.
set -uo pipefail

REPO=${GH_REPO:-constantdynamics/tep}
V=${1:?"Geef de versie, bijvoorbeeld 1.15.1"}
PR=${2:-}
end=$((SECONDS + 540))

while :; do
  if gh api "repos/$REPO/releases/tags/v$V" --jq '.assets[].name' 2>/dev/null | grep -qx tep.apk; then
    echo "KLAAR: Tep $V is uitgebracht."
    echo "Tablet:  https://github.com/$REPO/releases/latest/download/tep.apk"
    echo "Release: https://github.com/$REPO/releases/tag/v$V"
    exit 0
  fi

  if [ -n "$PR" ]; then
    state=$(gh api "repos/$REPO/pulls/$PR" --jq '.state' 2>/dev/null || true)
    merged=$(gh api "repos/$REPO/pulls/$PR" --jq '.merged' 2>/dev/null || true)
    if [ "$state" = closed ] && [ "$merged" != true ]; then
      echo "GESLOTEN: pull request #$PR is dicht zonder merge."
      exit 3
    fi
    if [ "$merged" = true ]; then
      sha=$(gh api "repos/$REPO/pulls/$PR" --jq '.merge_commit_sha' 2>/dev/null || true)
      bad=$(gh api "repos/$REPO/commits/$sha/check-runs?per_page=100" \
        --jq '[.check_runs[] | select(.status == "completed" and .conclusion == "failure") | .html_url] | .[0] // ""' 2>/dev/null || true)
      if [ -n "$bad" ]; then
        echo "RELEASE MISLUKT: $bad"
        exit 5
      fi
    elif [ -n "$state" ]; then
      sha=$(gh api "repos/$REPO/pulls/$PR" --jq '.head.sha' 2>/dev/null || true)
      failed=$(gh api "repos/$REPO/commits/$sha/check-runs?check_name=build&per_page=100" \
        --jq '[.check_runs[] | select(.status == "completed" and .conclusion != "success") | .html_url] | .[0] // ""' 2>/dev/null || true)
      if [ -n "$failed" ]; then
        echo "BUILD MISLUKT: $failed"
        exit 2
      fi
      refused=$(gh api "repos/$REPO/issues/$PR/comments?per_page=100" \
        --jq "[.[] | select(.body | test(\"omcirkel-robot:(scope|files-$sha|merge-$sha) \")) | .body] | last // \"\"" 2>/dev/null || true)
      if [ -n "$refused" ]; then
        echo "NIET GEMERGED door de robot:"
        echo "$refused"
        exit 4
      fi
    fi
  fi

  if [ "$SECONDS" -ge "$end" ]; then
    echo "NOG NIET KLAAR: draai dit opnieuw."
    exit 1
  fi
  sleep 20
done

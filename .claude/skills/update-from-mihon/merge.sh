#!/bin/sh
# Merges Mihon into a new branch and reports what is left to do.
# Usage: merge.sh [release|main]. "release" takes Mihon's newest release, "main" its newest code.
set -eu
cd "$(git rev-parse --show-toplevel)"
want=${1:-release}
url=https://github.com/mihonapp/mihon.git

if [ -n "$(git status --porcelain)" ]; then
    echo "STOPPED: commit or put away your changes first"
    exit 1
fi
if [ "$(git rev-parse --is-shallow-repository)" = true ]; then
    echo "Getting the full history, which the merge needs"
    git fetch -q --unshallow
fi

# Mihon's tags are kept apart, since its version numbers would mix with Duskreader's
git fetch -q --no-tags "$url" '+refs/heads/main:refs/mihon/main' '+refs/tags/v*:refs/mihon/tags/v*'
release=$(git for-each-ref --sort=-version:refname --count=1 --format='%(refname)' refs/mihon/tags)
case $want in
    release) target=$release ;;
    main) target=refs/mihon/main ;;
    *) echo "STOPPED: choose release or main"; exit 1 ;;
esac
name=${target##*/}
base=$(git merge-base HEAD "$target")

echo "Newest Mihon release: ${release##*/}"
echo "New commits in Mihon's main: $(git rev-list --count HEAD..refs/mihon/main)"
# Releases are on branches of their own, so what counts is where they left main
if git merge-base --is-ancestor "$(git merge-base "$target" refs/mihon/main)" HEAD; then
    echo "NOTHING NEW in $name: it is already in this branch"
    exit 0
fi

git switch -q -c "mihon-$name-$(git rev-parse --short "$target")"
merged=yes
git merge --no-ff --no-commit -q "$target" > /dev/null 2>&1 || merged=no
[ -f "$(git rev-parse --git-path MERGE_HEAD)" ] || { echo "STOPPED: git could not start the merge"; exit 1; }

echo "Merging $name on branch $(git branch --show-current)"
[ $merged = yes ] && echo "No conflicts"
git diff --name-only --diff-filter=U | sed 's/^/CONFLICT /'
# These merge without a conflict and still go wrong, see SKILL.md
new() { git diff --name-only --diff-filter="$1" "$base" "$target" -- "$2"; }
new A data/src/main/sqldelight/tachiyomi/migrations | sed 's/^/CHECK database migration: /'
new AM app/src/main/java/mihon/core/migration/migrations | sed 's/^/CHECK app migration: /'
new AM app/src/main/java/eu/kanade/tachiyomi/data/backup/models | sed 's/^/CHECK backup numbers: /'
new AM .github | sed 's/^/CHECK not used here: /'

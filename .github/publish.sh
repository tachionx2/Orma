# Puts a folder on its own branch, replacing what was there.
set -e
d=$(mktemp -d); cp -r "$1"/. "$d"; cd "$d"
git init -q -b "$2"; git config user.name "Orma build"; git config user.email "build@users.noreply.github.com"
git add -A; git commit -q -m "$2 ${GITHUB_SHA:0:7}"
git push -q -f "https://x-access-token:$TOKEN@github.com/$GITHUB_REPOSITORY.git" "$2"

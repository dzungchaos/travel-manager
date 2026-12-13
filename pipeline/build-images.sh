#!/usr/bin/env bash
# Builds a container image for every app that has a Dockerfile, tagged with the commit SHA.
#   build-images.sh <commit-sha> [push|nopush]
# Registry: IMAGE_PREFIX (pipeline/config.env), else GHCR on GitHub / the project registry on GitLab.
. "$(dirname "$0")/lib.sh"

sha=${1:?usage: build-images.sh <commit-sha> [push|nopush]}
mode=${2:-push}
valid_sha "$sha" || fail "'$sha' is not a full commit SHA."
has docker || missing_tool docker

prefix=$(image_prefix)
apps=$(app_list)
count=0
labels=()
if [ "$CI_PLATFORM" = github ]; then
  # Links the image to this repository on GHCR. Without it, the first push of a new image with
  # GITHUB_TOKEN is denied.
  labels=(--label "org.opencontainers.image.source=${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:?}")
fi

while read -r name path; do
  [ -n "$name" ] || continue
  [ -f "$path/Dockerfile" ] || continue
  count=$((count + 1))
  image="$prefix/$name:$sha"
  info "Building $image from $path"
  docker build --pull ${labels[@]+"${labels[@]}"} -t "$image" "$path"
  if [ "$mode" = push ]; then
    docker push "$image"
  fi
done <<<"$apps"

[ "$count" -gt 0 ] || info "No apps with a Dockerfile."

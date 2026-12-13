#!/usr/bin/env bash
# Deploys the images of one commit to Kubernetes, waits for the rollout, then smoke-tests.
#   deploy.sh <staging|production> <commit-sha>
# Needs: KUBE_CONFIG (base64 kubeconfig), optional SMOKE_URLS (space-separated), kubectl.
. "$(dirname "$0")/lib.sh"

target=${1:?usage: deploy.sh <staging|production> <commit-sha>}
sha=${2:?usage: deploy.sh <staging|production> <commit-sha>}
has kubectl || missing_tool kubectl
[ -n "${KUBE_CONFIG:-}" ] || fail "KUBE_CONFIG is empty: add the kubeconfig secret/variable for $target (see README)."

apps=$(app_list)
deployable=""
while read -r name path; do
  [ -n "$name" ] || continue
  [ -f "$path/Dockerfile" ] && deployable="$deployable $name"
done <<<"$apps"
if [ -z "$deployable" ]; then
  info "No apps with a Dockerfile: nothing to deploy."
  exit 0
fi

kubeconfig=$(mktemp)
trap 'rm -f "$kubeconfig"' EXIT
printf '%s' "$KUBE_CONFIG" | base64 -d >"$kubeconfig"
chmod 600 "$kubeconfig"
export KUBECONFIG="$kubeconfig"

bash "$PIPELINE_DIR/render-manifests.sh" "$target" "$sha"
info "Applying k8s/.rendered/$target"
kubectl apply -k "k8s/.rendered/$target"

ns=$(awk '/^namespace:/ {print $2}' "k8s/overlays/$target/kustomization.yaml")
for name in $deployable; do
  info "Waiting for deployment/$name in $ns"
  kubectl -n "$ns" rollout status "deployment/$name" --timeout=5m
done

if [ -n "${SMOKE_URLS:-}" ]; then
  for url in $SMOKE_URLS; do
    info "Smoke test: GET $url"
    curl --fail --silent --show-error --retry 10 --retry-delay 6 --retry-all-errors "$url" >/dev/null
  done
  info "All smoke tests passed."
else
  warn "No SMOKE_URLS set for $target: skipped smoke tests."
fi

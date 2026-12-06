#!/bin/sh
# Builds the web app and publishes it together with the packs to https://wanadolabs.web.app.
# Firebase replaces the whole site on every deploy, so the web app and the packs always go up together.
#   tools/deploy_site.sh            build the web app, assemble, deploy
#   tools/deploy_site.sh --dry-run  build and assemble only (look in firebase/build/site)
set -eu

case "${1:-}" in
    "" | --dry-run) ;;
    *) echo "Unknown option: $1 (the only option is --dry-run)" >&2; exit 2 ;;
esac

cd "$(dirname "$0")/.."
./gradlew :webApp:wasmJsBrowserDistribution -q
SITE=firebase/build/site  # firebase.json serves this folder
rm -rf "$SITE"
mkdir -p "$SITE"
cp -R webApp/build/dist/wasmJs/productionExecutable/. "$SITE/"
rm -f "$SITE"/*.map
cp -R firebase/public/packs "$SITE/packs"
# App Links and Universal Links read these from the site's root (docs/SOCIAL_BACKEND.md).
cp -R firebase/public/.well-known "$SITE/.well-known"
cp firebase/public/privacy.html "$SITE/privacy.html"
echo "Assembled $(du -sh "$SITE" | cut -f1) in $SITE"
[ "${1:-}" = "--dry-run" ] && exit 0
# The project is named here as well as in .firebaserc so a `firebase use` switch can't redirect a deploy.
cd firebase && firebase deploy --only hosting --project wanadolabs

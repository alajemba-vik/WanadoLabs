#!/bin/sh
# Builds the web app and publishes it together with the packs to https://wanadolabs.web.app.
# Firebase replaces the whole site on every deploy, so the web app and the packs always go up together.
#   tools/deploy_site.sh            build the web app, assemble, deploy
#   tools/deploy_site.sh --dry-run  build and assemble only (look in firebase/build/site)
set -e
cd "$(dirname "$0")/.."
./gradlew :webApp:wasmJsBrowserDistribution -q
SITE=firebase/build/site
rm -rf "$SITE"; mkdir -p "$SITE"
cp -R webApp/build/dist/wasmJs/productionExecutable/. "$SITE/"
rm -f "$SITE"/*.map
cp -R firebase/public/packs "$SITE/packs"
echo "Assembled $(du -sh "$SITE" | cut -f1) in $SITE"
[ "$1" = "--dry-run" ] && exit 0
cd firebase && firebase deploy --only hosting --project wanadolabs

#!/bin/sh
# Runs the Firestore rules tests inside a throwaway Firestore emulator.
# Needs the Firebase CLI and `npm install` done once in this folder.
set -e
cd "$(dirname "$0")/.." && firebase emulators:exec --only firestore --project demo-wanadolabs "npm --prefix test test"

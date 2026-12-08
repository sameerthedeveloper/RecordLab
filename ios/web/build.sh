#!/bin/sh
# Bundles the web app's record logic for the iOS bridge. Run from anywhere after editing lib/.
set -e
cd "$(dirname "$0")/../.."
npx --yes esbuild@0.25 ios/web/bridge.ts --bundle --format=iife --target=safari17 --minify \
  --define:process.env.NODE_ENV='"production"' --outfile=ios/RecordLab/Resources/bridge.js

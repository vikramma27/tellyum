#!/usr/bin/env bash
# The candidate: a file of a release of this repository, or the pack the app has now. fetch.sh <ta|en> <out.tzf>; TAG, FILE and SHA256 from outside. It is somebody's file: only names of the plain kind, checked before it is opened.
set -euo pipefail; l=$1; out=$2; no() { echo "::error::$1"; exit 1; }
if [ "$TAG" = shipped ]; then read -r url sum < <(jq -r ".[\"tiny-$l\"].files[0] | \"\(.url) \(.sha256)\"" voice/ears.json)
else
  [[ $TAG =~ ^[A-Za-z0-9][A-Za-z0-9._-]*$ ]] || no "tag: letters, digits, dots and dashes only"; [[ $FILE =~ ^[A-Za-z0-9][A-Za-z0-9._-]*\.tzf(\.gz)?$ ]] || no "file: a name ending in .tzf or .tzf.gz"; [[ $SHA256 =~ ^[0-9a-f]{64}$ ]] || no "sha256: 64 digits, small letters"
  url=https://github.com/$GITHUB_REPOSITORY/releases/download/$TAG/$FILE; sum=$SHA256
fi
curl -fsSL --retry 5 --max-filesize 200000000 -o got "$url" || no "$url cannot be fetched"; echo "$sum  got" | sha256sum -c > /dev/null || no "The checksum does not fit: $(sha256sum < got | cut -d' ' -f1)"
if [ "$(head -c 2 got | xxd -p)" = 1f8b ]; then gunzip -c < got > "$out"; rm got; else mv got "$out"; fi; ls -l "$out"

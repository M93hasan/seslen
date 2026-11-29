#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
command -v rsvg-convert >/dev/null || { echo "Install librsvg (rsvg-convert) first" >&2; exit 1; }
case "${1:-}" in
 android)
   dir=android-tv/app/src/main/res/drawable-nodpi
   mkdir -p "$dir"
   rsvg-convert -w 512 -h 512 branding/seslen-icon.svg -o "$dir/seslen_logo.png"
   rsvg-convert -w 320 -h 180 branding/seslen-tv-banner.svg -o "$dir/seslen_tv_banner.png"
   ;;
 ios)
   dir=ios/Seslen/Resources
   icons=ios/Seslen/Assets.xcassets/AppIcon.appiconset
   mkdir -p "$dir" "$icons"
   rsvg-convert -w 512 -h 512 branding/seslen-icon.svg -o "$dir/SeslenLogo.png"
   rsvg-convert -w 1024 -h 1024 branding/seslen-ios-icon.svg -o "$icons/AppIcon.png"
   ;;
 *) echo "Usage: $0 android|ios" >&2; exit 2 ;;
esac

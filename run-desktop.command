#!/bin/bash
# macOS Finder double-click launcher for the desktop POS
cd "$(dirname "$0")" || exit 1
./run-desktop.sh
printf '\nPress Enter to close this window...'
read -r _

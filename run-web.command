#!/bin/bash
# macOS Finder double-click launcher for the customer web portal
cd "$(dirname "$0")" || exit 1
./run-web.sh
printf '\nPress Enter to close this window...'
read -r _

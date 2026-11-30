#!/usr/bin/env sh
# Run the unit tests (no MySQL required)
set -eu
cd "$(dirname "$0")"
exec ./mvnw test

#!/usr/bin/env sh
# Linux / macOS: start the customer web portal at http://localhost:8080
set -eu
cd "$(dirname "$0")"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    PATH="$JAVA_HOME/bin:$PATH"
    export PATH
fi
if ! command -v java >/dev/null 2>&1; then
    echo "Java 17 or newer is required. Install a JDK and set JAVA_HOME." >&2
    exit 1
fi

exec ./mvnw spring-boot:run

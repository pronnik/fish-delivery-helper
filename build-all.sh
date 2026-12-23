#!/bin/sh
set -e
cd "$(dirname "$0")"
./gradlew build -Pmc=1.21.11
./gradlew build -Pmc=1.21.10
echo
echo "Done:"
ls build/*/libs/*.jar | grep -v sources

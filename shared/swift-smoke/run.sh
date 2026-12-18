#!/usr/bin/env bash
# Builds the debug XCFramework and runs the Swift smoke test on an iOS simulator.
set -euo pipefail
cd "$(dirname "$0")"
../../gradlew -p ../.. :shared:assembleSharedDebugXCFramework
# Override with SIMULATOR_ID. Otherwise use the first numbered iPhone (skips unusual models).
id=${SIMULATOR_ID:-$(xcrun simctl list devices available | grep -m1 -E '^\s+iPhone [0-9]' | grep -oE '[0-9A-F]{8}-([0-9A-F]{4}-){3}[0-9A-F]{12}')}
echo "Simulator: $id"
xcodebuild test -scheme SharedSmoke-Package -destination "platform=iOS Simulator,id=$id" \
  -test-timeouts-enabled YES -default-test-execution-time-allowance 60 \
  -derivedDataPath ../build/swift-smoke -quiet

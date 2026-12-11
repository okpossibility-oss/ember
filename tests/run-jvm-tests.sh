#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
OUT=build/jvm-tests
mkdir -p "$OUT"
javac -d "$OUT" core/src/main/java/dev/mokomis/oppopilot/core/I18n.java core/src/main/java/dev/mokomis/oppopilot/core/Fix.java core/src/main/java/dev/mokomis/oppopilot/core/RootExecutor.java core/src/main/java/dev/mokomis/oppopilot/core/Shell.java core/src/main/java/dev/mokomis/oppopilot/core/Firmware.java core/src/main/java/dev/mokomis/oppopilot/core/AppUpdate.java core/src/main/java/dev/mokomis/oppopilot/core/CheckResult.java features/audio/src/main/java/dev/mokomis/oppopilot/audio/Policy.java features/display/src/main/java/dev/mokomis/oppopilot/display/RefreshRuleKey.java features/display/src/main/java/dev/mokomis/oppopilot/display/DisplayRepository.java features/wifi/src/main/java/dev/mokomis/oppopilot/wifi/WifiDriverPatch.java tests/WifiDriverPatchTest.java core/src/main/java/dev/mokomis/oppopilot/core/AssetSource.java features/google/src/main/java/dev/mokomis/oppopilot/google/GoogleSettings.java features/google/src/main/java/dev/mokomis/oppopilot/google/GoogleRepository.java features/audio/src/main/java/dev/mokomis/oppopilot/audio/LhdcRepository.java tests/GoogleTest.java tests/LhdcTest.java tests/PolicyTest.java tests/RootExecutorTest.java tests/DisplayTest.java tests/FirmwareTest.java tests/AppUpdateTest.java tests/ShellLockTest.java core/src/main/java/dev/mokomis/oppopilot/core/PackageSwitch.java tests/PackageSwitchTest.java tests/I18nTest.java
java -cp "$OUT" dev.mokomis.oppopilot.audio.PolicyTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.RootExecutorTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.DisplayTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.FirmwareTest
java -cp "$OUT" dev.mokomis.oppopilot.google.GoogleTest
java -cp "$OUT" dev.mokomis.oppopilot.audio.LhdcTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.ShellLockTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.PackageSwitchTest
java -cp "$OUT" dev.mokomis.oppopilot.wifi.WifiDriverPatchTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.AppUpdateTest
java -cp "$OUT" dev.mokomis.oppopilot.tests.I18nTest

#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
ANDROID_JAR="${ANDROID_JAR:-${ANDROID_HOME:-}/platforms/android-35/android.jar}"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp "$ANDROID_JAR" -d "$classes" src/com/sk/nexora/{BackupJob,Vault}.java tests/BackupTest.java
java -cp "$classes:$ANDROID_JAR" com.sk.nexora.BackupTest

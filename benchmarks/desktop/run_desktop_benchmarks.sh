#!/usr/bin/env bash
set -euo pipefail

echo "=== Somiq Desktop (JVM) Performance Benchmarks ==="
./kotlin test -m shared -p jvm
./kotlin test -m chat -p jvm
./kotlin test -m core -p jvm

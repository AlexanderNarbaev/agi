#!/bin/bash
# ─── MATRIX Native Image Build Script ───
# Builds and tests a GraalVM native image for matrix-core.
#
# Prerequisites:
#   - GraalVM 25+ with native-image installed
#   - JAVA_HOME pointing to GraalVM
#
# Usage:
#   ./scripts/build-native.sh          # build + test
#   ./scripts/build-native.sh --build  # build only
#   ./scripts/build-native.sh --test   # test only (requires prior build)
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
MODULE="matrix-core"

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log() { echo -e "${GREEN}[MATRIX-NATIVE]${NC} $*"; }
warn() { echo -e "${YELLOW}[WARN]${NC} $*"; }
err() { echo -e "${RED}[ERROR]${NC} $*" >&2; }

# ─── Preflight checks ───
check_prerequisites() {
    log "Checking prerequisites..."

    if ! command -v native-image &>/dev/null; then
        err "native-image not found. Install GraalVM and run: gu install native-image"
        exit 1
    fi

    local native_version
    native_version=$(native-image --version 2>/dev/null || echo "unknown")
    log "native-image version: $native_version"

    if [[ -z "${JAVA_HOME:-}" ]]; then
        warn "JAVA_HOME not set. Using system Java."
    else
        log "JAVA_HOME: $JAVA_HOME"
    fi
}

# Select only the final Quarkus executable. Staged and standalone CLI images
# have different entry points and must never satisfy this check.
find_runner() {
    local -a images
    shopt -s nullglob
    images=("$PROJECT_ROOT/$MODULE/build/"*-runner)
    if (( ${#images[@]} != 1 )) || [[ ! -x "${images[0]}" || ! -f "${images[0]}" ]]; then
        err "Expected one executable *-runner in $MODULE/build"
        return 1
    fi
    printf '%s\n' "${images[0]}"
}

# ─── Build native image ───
build_native() {
    log "Building native image for $MODULE..."
    local start_time=$SECONDS

    cd "$PROJECT_ROOT"

    ./gradlew ":$MODULE:quarkusBuild" -Dquarkus.native.enabled=true \
        -Dquarkus.package.jar.enabled=false --no-daemon --max-workers=1 \
        "-Dquarkus.native.native-image-xmx=${MATRIX_NATIVE_XMX:-18g}" \
        "-Dquarkus.native.additional-build-args-append=--parallelism=${MATRIX_NATIVE_THREADS:-4}"

    local binary_path
    binary_path=$(find_runner)
    if [[ -n "$binary_path" && -f "$binary_path" ]]; then
        local size_bytes
        size_bytes=$(stat -c%s "$binary_path" 2>/dev/null || stat -f%z "$binary_path" 2>/dev/null || echo 0)
        local size_mb
        size_mb=$(echo "scale=2; $size_bytes / 1048576" | bc 2>/dev/null || echo "unknown")
        log "Native binary: $binary_path"
        log "Binary size: ${size_mb} MB ($size_bytes bytes)"
    else
        warn "Native binary not found. Check build output for errors."
    fi

    local elapsed=$((SECONDS - start_time))
    log "Build completed in ${elapsed}s"
}

# ─── Test native image ───
test_native() {
    log "Testing native image..."
    local start_time=$SECONDS

    cd "$PROJECT_ROOT"

    local binary_path
    binary_path=$(find_runner)
    : "${MATRIX_TEST_REDIS_URI:?provide a disposable Redis URI}"
    : "${DB_HOST:?provide a disposable PostgreSQL host}"
    : "${DB_PORT:?provide its port}"
    : "${DB_PASS:?provide its password}"
    MATRIX_TEST_NATIVE_RUNNER="$binary_path" ./gradlew ":$MODULE:test" --rerun \
        --tests 'io.matrix.NativeSmokeTest' --tests 'io.matrix.MatrixIT' \
        --tests 'io.matrix.nativeimage.*' --no-daemon --max-workers=1

    local elapsed=$((SECONDS - start_time))
    log "Tests completed in ${elapsed}s"
}

# ─── Main ───
main() {
    local do_build=true
    local do_test=true

    for arg in "$@"; do
        case "$arg" in
            --build) do_test=false ;;
            --test)  do_build=false ;;
            --help|-h)
                echo "Usage: $0 [--build|--test]"
                echo "  --build  Build native image only"
                echo "  --test   Test native image only (requires prior build)"
                exit 0
                ;;
        esac
    done

    if $do_build; then
        check_prerequisites
        build_native
    fi

    if $do_test; then
        test_native
    fi

    log "Done!"
}

main "$@"

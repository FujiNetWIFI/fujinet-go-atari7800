#!/usr/bin/env bash
#
# Build libmame_fngo.so -- MAME's Atari 7800 with the FujiNet cartridge, as the
# desktop app uses it -- for the Android ABIs asked for.
#
#   build-mame.sh --all-abis | --abi <abi> [--abi <abi> ...]
#
#   MAME_SRC=/path     take MAME_COMMIT from a local git checkout of the fork
#   MAME_JOBS=n        compiler jobs in all (default: the processors)
#
# MAME builds itself, with its own makefiles; patches/ is what Android needs
# differently. The first build of an ABI compiles about nine hundred files,
# later ones only what changed.
#
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "${HERE}/../.." && pwd)"
WORK="${HERE}/work"
SRC="${WORK}/src"
LIBS="${REPO}/app/src/main/mameLibs"

# tschak909/mame, branch fujinet-go-a7800: the desktop app's pin.
MAME_COMMIT="dc37f0ce55315d6b16d639b5e89561af1b28e496"
MAME_ARCHIVE="https://github.com/tschak909/mame/archive/${MAME_COMMIT}.tar.gz"
MAME_SHA256="eb0a181296855c22a2999234b556c12a482bd8bffd1e32dd43cfe20861c5d423"
ALL_ABIS=(arm64-v8a armeabi-v7a x86_64)

fail() { echo "build-mame.sh: $*" >&2; exit 1; }

abis=()
while [[ $# -gt 0 ]]; do
    case "$1" in
        --all-abis) abis=("${ALL_ABIS[@]}"); shift ;;
        --abi) [[ $# -ge 2 ]] || fail "--abi needs a value"; abis+=("$2"); shift 2 ;;
        *) fail "unknown argument: $1" ;;
    esac
done
[[ "${#abis[@]}" -gt 0 ]] || fail "--all-abis, or at least one --abi"

NDK_VERSION="$(sed -n 's/^NDK_VERSION="\([^"]*\)".*/\1/p' "${REPO}/tools/fujinet/build-fujinet.sh")"
SDK="${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' "${REPO}/local.properties" 2>/dev/null || true)}"
export ANDROID_NDK_HOME="${SDK}/ndk/${NDK_VERSION}"
[[ -d "${ANDROID_NDK_HOME}/toolchains" ]] || fail "no NDK ${NDK_VERSION} at ${ANDROID_NDK_HOME}"

shopt -s nullglob
patches=("${HERE}"/patches/*.patch)
want="${MAME_COMMIT} $(cat /dev/null "${patches[@]}" | sha256sum | cut -c1-16)"
if [[ ! -f "${SRC}/.source-info" || "$(cat "${SRC}/.source-info")" != "${want}" ]]; then
    tree="${WORK}/tree"
    rm -rf "${tree}"
    mkdir -p "${tree}"
    parts=(makefile scripts src 3rdparty regtests)
    if [[ -n "${MAME_SRC:-}" ]]; then
        git -C "${MAME_SRC}" archive "${MAME_COMMIT}" "${parts[@]}" | tar -x -C "${tree}"
    else
        tgz="${WORK}/mame-${MAME_COMMIT}.tar.gz"
        [[ -f "${tgz}" ]] || { curl -fL --retry 3 -o "${tgz}.part" "${MAME_ARCHIVE}"; mv "${tgz}.part" "${tgz}"; }
        echo "${MAME_SHA256}  ${tgz}" | sha256sum -c --quiet || fail "${tgz} is not the pinned archive"
        tar -xzf "${tgz}" --strip-components=1 -C "${tree}" "${parts[@]/#/mame-${MAME_COMMIT}/}"
    fi
    for p in "${patches[@]}"; do
        patch -s -p1 --fuzz=0 --no-backup-if-mismatch -d "${tree}" < "${p}" || fail "$(basename "${p}") does not apply"
    done
    mkdir -p "${SRC}"
    # Only what differs is touched, so a new patch rebuilds only what it changes.
    rsync -a --checksum --no-times --delete --exclude=/3rdparty/genie/bin --exclude=/3rdparty/genie/build "${tree}/" "${SRC}/"
    [[ -d "${SRC}/3rdparty/genie/build" ]] || cp -a "${tree}/3rdparty/genie/build" "${SRC}/3rdparty/genie/"
    rm -rf "${tree}"
    printf '%s\n' "${want}" > "${SRC}/.source-info"
fi

jobs="${MAME_JOBS:-$(nproc)}"
each=$(( (jobs + ${#abis[@]} - 1) / ${#abis[@]} ))
common=(TARGET=fngo SUBTARGET=a7800 OSD=fngo NOWERROR=1 IGNORE_GIT=1
        "PYTHON_EXECUTABLE=$(command -v python3)"
        NO_USE_MIDI=1 NO_USE_PORTAUDIO=1 NO_USE_PULSEAUDIO=1 NO_USE_PIPEWIRE=1
        NO_OPENGL=1 USE_QTDEBUG=0 SYMBOLS=0 OPTIMIZE=2)

# GENie, MAME's project generator, is shared: build it before the ABIs start.
make -C "${SRC}/3rdparty/genie/build/gmake.linux" -f genie.make >/dev/null

declare -A target=([arm64-v8a]=android-arm64 [armeabi-v7a]=android-arm [x86_64]=android-x64)
pids=()
for abi in "${abis[@]}"; do
    [[ -n "${target[${abi}]:-}" ]] || fail "unsupported ABI: ${abi}"
    mkdir -p "${WORK}/build-${abi}"
    nice make -C "${SRC}" "${target[${abi}]}" "${common[@]}" "BUILDDIR=../build-${abi}" \
        -j"${each}" > "${WORK}/build-${abi}.log" 2>&1 &
    pids+=("$!")
done
bad=0
for i in "${!abis[@]}"; do
    wait "${pids[${i}]}" || { bad=1; echo "--- ${abis[${i}]} failed" >&2; tail -n 30 "${WORK}/build-${abis[${i}]}.log" >&2; }
done
[[ "${bad}" -eq 0 ]] || exit 1

strip="${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
for abi in "${abis[@]}"; do
    mkdir -p "${LIBS}/${abi}"
    "${strip}" --strip-unneeded -o "${WORK}/stripped-${abi}.so" "${WORK}/build-${abi}/fngo/libmame_fngo.so"
    cmp -s "${WORK}/stripped-${abi}.so" "${LIBS}/${abi}/libmame_fngo.so" \
        || cp "${WORK}/stripped-${abi}.so" "${LIBS}/${abi}/libmame_fngo.so"
    rm -f "${WORK}/stripped-${abi}.so"
done
echo "libmame_fngo: ${abis[*]} from ${MAME_COMMIT:0:9}"

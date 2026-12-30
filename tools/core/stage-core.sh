#!/usr/bin/env bash
#
# Stage the session core the app compiles, into
# app/src/main/cpp-generated/a7800/:
#
#   core/                 the session, the input and the host over MAME, from
#                         fujinet-go-atari7800-desktop at DESKTOP_COMMIT
#   fngo/                 the header of libmame_fngo, as tools/mame builds it
#   generated/            the empty ROM table (nothing is embedded)
#
# and then this app's patches (tools/core/patches/). The console and the
# FujiNet cartridge themselves are in libmame_fngo (tools/mame).
#
#   A7800_DESKTOP_SRC=/path   take the desktop repo from a local checkout
#                             (still at DESKTOP_COMMIT, through git)
#   A7800_NO_PATCHES=/dir     leave the unpatched tree in /dir and stop
#                             (see export-patches.sh)
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
WORK="${SCRIPT_DIR}/work"
OUT="${REPO_ROOT}/app/src/main/cpp-generated/a7800"
PATCHES="${SCRIPT_DIR}/patches"
MAME_HEADER="${REPO_ROOT}/tools/mame/work/src/src/fngo/fngo_mame.h"

DESKTOP_URL="https://github.com/FujiNetWIFI/fujinet-go-atari7800-desktop.git"
DESKTOP_COMMIT="4c8f269"

fail() { echo "stage-core.sh: $*" >&2; exit 1; }

DESKTOP_GIT="${WORK}/desktop.git"
mkdir -p "${WORK}"
if [[ ! -d "${DESKTOP_GIT}" ]]; then
    git init -q --bare "${DESKTOP_GIT}"
    git -C "${DESKTOP_GIT}" remote add origin "${DESKTOP_URL}"
    git -C "${DESKTOP_GIT}" config remote.origin.promisor true
    git -C "${DESKTOP_GIT}" config remote.origin.partialclonefilter blob:none
fi
if ! git -C "${DESKTOP_GIT}" cat-file -e "${DESKTOP_COMMIT}^{commit}" 2>/dev/null; then
    if [[ -n "${A7800_DESKTOP_SRC:-}" ]]; then
        git -C "${DESKTOP_GIT}" fetch -q "${A7800_DESKTOP_SRC}" "+HEAD:refs/heads/local"
    else
        git -C "${DESKTOP_GIT}" fetch -q --filter=blob:none origin "+refs/heads/main:refs/heads/main"
    fi
    git -C "${DESKTOP_GIT}" cat-file -e "${DESKTOP_COMMIT}^{commit}" 2>/dev/null \
        || fail "commit ${DESKTOP_COMMIT} is not in ${A7800_DESKTOP_SRC:-${DESKTOP_URL}}"
fi
DESKTOP_SHA="$(git -C "${DESKTOP_GIT}" rev-parse "${DESKTOP_COMMIT}^{commit}")"
DESKTOP_VERSION="$(git -C "${DESKTOP_GIT}" show "${DESKTOP_SHA}:CMakeLists.txt" \
    | sed -n "s/^project(.* VERSION \([0-9][0-9.]*\).*/\1/p")"
FW_COMMIT="$(sed -n 's/^FUJINET_COMMIT="\([0-9a-f]*\)".*/\1/p' "${REPO_ROOT}/tools/fujinet/build-fujinet.sh")"
[[ "${#FW_COMMIT}" -eq 40 ]] || fail "no FUJINET_COMMIT in tools/fujinet/build-fujinet.sh"
MAME_COMMIT="$(sed -n 's/^MAME_COMMIT="\([0-9a-f]*\)".*/\1/p' "${REPO_ROOT}/tools/mame/build-mame.sh")"
[[ -f "${MAME_HEADER}" ]] || fail "libmame_fngo is not built: run tools/mame/build-mame.sh"

shopt -s nullglob
patches=("${PATCHES}"/*.patch)
want="desktop_commit=${DESKTOP_SHA}
desktop_version=${DESKTOP_VERSION}
mame_commit=${MAME_COMMIT}
firmware_commit=${FW_COMMIT}
script=$(cat "${BASH_SOURCE[0]}" "${MAME_HEADER}" "${patches[@]}" | sha256sum | cut -c1-16)"
if [[ -z "${A7800_NO_PATCHES:-}" && -f "${OUT}/.source-info" && "$(cat "${OUT}/.source-info")" == "${want}" ]]; then
    exit 0
fi

TMP="${WORK}/tree"
rm -rf "${TMP}"
mkdir -p "${TMP}/generated" "${TMP}/fngo"
git -C "${DESKTOP_GIT}" archive "${DESKTOP_SHA}" core tools/roms/embed-roms.py | tar -x -C "${TMP}"
cp "${MAME_HEADER}" "${TMP}/fngo/"
python3 -I "${TMP}/tools/roms/embed-roms.py" --none "${TMP}/generated/roms_embedded.c"
rm -rf "${TMP}/tools" "${TMP}/core/tests" "${TMP}/core/tools" "${TMP}/core/src/audio_sdl.c" "${TMP}/core/src"/help* \
    "${TMP}/core/src"/{debug,fujitrace,vidcap}.cpp "${TMP}/core/src"/{memtools,m6502dasm,vidtab}.c

if [[ -n "${A7800_NO_PATCHES:-}" ]]; then
    mkdir -p "${A7800_NO_PATCHES}"
    rsync -a --delete --exclude=.git "${TMP}/" "${A7800_NO_PATCHES}/"
    exit 0
fi
for p in "${patches[@]}"; do
    patch -s -p1 --fuzz=0 --no-backup-if-mismatch -d "${TMP}" < "${p}" || fail "$(basename "${p}") does not apply"
done

printf "%s\n" "${want}" > "${TMP}/.source-info"
# rsync keeps the times of unchanged files, so a re-stage rebuilds only what moved.
mkdir -p "${OUT}"
rsync -a --checksum --no-times --delete "${TMP}/" "${OUT}/"
rm -rf "${TMP}"
echo "core staged: desktop ${DESKTOP_VERSION} (${DESKTOP_SHA:0:9}), MAME ${MAME_COMMIT:0:9}"

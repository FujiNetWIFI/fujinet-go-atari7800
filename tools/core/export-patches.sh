#!/usr/bin/env bash
# Writes the patches from an edited git copy of the staged tree (one commit
# "base", the edits uncommitted): export-patches.sh /path/to/tree
set -euo pipefail
out="$(cd "$(dirname "$0")" && pwd)/patches"
cd "$1"
one() { local f="$1"; shift; git diff --no-color --src-prefix=a/ --dst-prefix=b/ -- "$@" | sed "/^index /d" > "${out}/${f}"; }
one 0001-host-audio-and-pacing.patch core/mame
one 0002-session-additions.patch core/include/a7800session.h core/src/session.cpp core/src/session_internal.h
one 0003-fujinet-runtime.patch core/src/fujinet_runtime.c
find "${out}" -size 0 -delete

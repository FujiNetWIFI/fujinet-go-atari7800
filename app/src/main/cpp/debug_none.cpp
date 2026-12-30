/*
 * debug_none -- the debugger's side of the session, in an app without one.
 *
 * Copyright (C) 2026 Thomas Cherryhomes
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include <cstddef>
#include <cstdint>

#include "a7800debug.h"

extern "C" {
a7800debug* a7800debug_get(a7800session*) { return nullptr; }
void a7800debug_attach(a7800debug*) {}
void a7800debug_stop(a7800debug*) {}
}
void a7800debug_note_stop(a7800session*) {}
void a7800debug_destroy(a7800session*) {}
void a7800debug_fujinet_tap(void*, int, const uint8_t*, size_t) {}

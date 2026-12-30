# Licensing and compliance

| Component | Licence | How it enters the build |
|---|---|---|
| This app | GPL-3.0-or-later | this repository |
| FujiNet Go Atari 7800 Desktop's core (session, input, media) | GPL-3.0-or-later | fetched at a fixed version by `tools/core/stage-core.sh` |
| MAME, with the FujiNet cartridge added | GPL-2.0-or-later as a whole; most files BSD-3-Clause | `libmame_fngo.so`, built from a fixed commit of the fork by `tools/mame/build-mame.sh` |
| FujiNet firmware, and its Atari 7800 cartridge and CONFIG client | GPL-3.0-or-later | the cartridge's sources are in the MAME fork; `libfujinet.so` is built by `tools/fujinet/build-fujinet.sh` |
| Mbed TLS | Apache-2.0 or GPL-2.0-or-later | built with the firmware |
| Oboe, AndroidX, Jetpack Compose, Kotlin | Apache-2.0 | Gradle |

The combined work is distributed under **GPL-3.0**. This repository, with the
sources its scripts fetch, is the corresponding source.

## Changes to other people's code

- MAME: `tools/mame/patches/` (the Android build, and the cartridge's latency).
- The desktop core: `tools/core/patches/`, one file for each purpose.
- FujiNet firmware: `tools/fujinet/build-fujinet.sh` and `tools/fujinet/patches/`
  hold every change (a shared library, an entry point the app calls, Android's
  paths and Mbed TLS).

## ROMs

Atari's BIOS, the High Score Cart's ROM and the commercial cartridges are copyrighted.
None is in the app or in this repository, and none is needed: a user can import their
own on the device, and the only 7800 program in the app is FujiNet's own CONFIG
client. The app does not say where to find a BIOS, and no game is fetched unless the
user asks FujiNet for it.

`tools/release-play.sh` looks for those images in every file of a release before
it passes.

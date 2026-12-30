# Getting started

FujiNet Go Atari 7800 is an Atari 7800 ProSystem with a FujiNet cartridge in its slot. The FujiNet runs inside the app, so CONFIG comes up at once and can boot games from the network. The console needs no BIOS.

1. **Pick a game in CONFIG.** Choose a host (the SD folder or a server on the network) and a game on it. FujiNet sends it to the cartridge and it starts. See [FujiNet](#fujinet).
2. **Or open a cartridge of your own.** **Cartridges** in the menu takes an `.a78` or `.bin` image, or a `.zip` or `.7z` of one. See [Cartridges](#cartridges).
3. **Play.** Use the joystick on the screen, a gamepad or a keyboard. Many games start with the console's **RESET** or a fire button. See [Controllers and keys](#controllers-and-keys).

## This Help

The box at the top finds every section that has all the words you type. The **?** on a page opens the topic for that page.

# The screen

The picture is at the top with the controls under it. Hold the device sideways and they move to both sides of the picture. The menu is the button with three lines; on a TV, or with a gamepad, press **Back**.

The bar over the picture has the status, and buttons for the on-screen controls, cartridges, FujiNet's configuration page and Reboot to CONFIG. The dot is lit while the cartridge is connected to FujiNet, and the text names the cartridge or FujiNet's state.

Messages (a cartridge opened, a gamepad connected) show for a few seconds over the picture.

## Reset and power

- **RESET** is a switch on the console that the game itself reads. In many games it starts a new one.
- **Reboot to CONFIG** ejects the cartridge and boots CONFIG. It is the way out of a game.
- **Power off and on** starts an opened cartridge over. After a game that came from FujiNet, it goes back to CONFIG.

## Behind other apps

The console and FujiNet keep running while you use another app, so a network game stays connected. A notification shows they are running. They are silent there unless **Sound behind other apps** is on in [Settings](#settings). **Shut down**, in the menu and in the notification, stops everything.

## On a TV

Many TVs have no file picker. There are two other ways to bring in a cartridge or a BIOS:

- **From a file manager app**: choose the file and open it with, or share it to, FujiNet Go Atari 7800.
- **From a computer**: copy the files to the TV's folder `Android/data/online.fujinet.go.atari7800/files`, for example with `adb push`, then choose **Open a file…** in the app, or **Import cartridge to SD** for CONFIG to boot them. It takes them in and empties the folder.

CONFIG boots games from the network without any of this. The light-gun games need a touchscreen.

# Controllers and keys

The 7800 has two controller ports. Each can hold a **ProLine joystick** (a stick and two fire buttons), a **2600 joystick**, the **XG-1 light gun**, or nothing. *Auto*, in **Controllers and keys**, plugs in the light gun for the games that need one and a ProLine joystick for the rest. A change applies at once.

What is held lights up in orange, whoever holds it, so the screen also shows what a gamepad or a keyboard does.

## The joystick on the screen

- **The stick** goes eight ways. Slide round it without lifting your thumb.
- **1 and 2** can be held with one thumb: lay it across the middle and both go down. Roll it to one side to let go of the other. A 2600 joystick has one button.
- **P1** is the player that the screen plays; touch it for Player 2. On a tablet a third touch puts both joysticks on the screen, for two people.

**Touch controls** in the menu hides everything but the picture. **Swap sides** in Settings puts the stick under the right thumb.

## The console's switches

**SELECT**, **RESET** and **PAUSE** are on the strip by the picture, with the **LEFT** and **RIGHT** difficulty switches: touch one to flip it between **B** (novice) and **A** (pro). They are in the menu too.

## The light gun

Alien Brigade, Barnyard Blaster, Crossbow, Meltdown and Sentinel get the light gun by themselves. **Touch the picture** to aim there and fire; keep the finger down to hold the trigger, and slide to move the aim. For a shot past the edge of the screen, which reloads in some games, touch with a second finger while the first one is down.

Any other game that reads a light gun needs it chosen for the port in **Controllers and keys**.

## Gamepads

USB and Bluetooth gamepads are picked up as they are connected. The first plays Player 1 and the next Player 2; or choose a player for each in **Controllers and keys**, which is remembered.

| Gamepad | Does |
|---|---|
| D-pad, left stick | the joystick |
| A | button 1 |
| B | button 2 |
| Start | Reset |
| Select | Select |
| Left shoulder | Pause |
| Guide | the menu |

**Left stick drives the joystick** can be switched off, for a stick that drifts. **Back**, on the device or on a pad that has one, opens the menu.

## TV remote

The arrows are Player 1's joystick and **OK** is button 1. **Play/Pause** is Pause, and **Rewind** and **Fast forward** are button 2, if the remote has them. **Back** opens the menu, which has the console's switches.

## Keyboard

| Does | Player 1 | Player 2 |
|---|---|---|
| Joystick | the arrow keys | <kbd>I</kbd> <kbd>K</kbd> <kbd>J</kbd> <kbd>L</kbd> |
| Button 1 | <kbd>Z</kbd> | <kbd>N</kbd> |
| Button 2 | <kbd>X</kbd> | <kbd>M</kbd> |

| Console | Key |
|---|---|
| Select | <kbd>F1</kbd> |
| Reset | <kbd>F2</kbd> |
| Pause | <kbd>F3</kbd> |
| Left, right difficulty | <kbd>Alt+L</kbd>, <kbd>Alt+R</kbd> |
| Reboot to CONFIG | <kbd>Escape</kbd> |

The app keeps <kbd>F9</kbd> (touch controls), <kbd>F11</kbd> (full screen), <kbd>Ctrl+O</kbd> (open a file), <kbd>Ctrl+R</kbd> (Reboot to CONFIG), <kbd>Ctrl+,</kbd> (Settings) and <kbd>Ctrl+Shift+H</kbd> (Help).

## Map

Under **Map**, pick a control and press the key or the gamepad button it should have. A key or a button does one thing: giving it a new job takes it from the old one. The bin takes both off a control, and **Defaults** puts everything back. **Show bindings on the controls** writes them on the screen's joystick.

# Cartridges

The cartridge in the slot is always the FujiNet one: a game is loaded into it, from CONFIG or from a file.

## Open a cartridge

**Cartridges** in the menu, then **Open a file…**, runs the file. The app keeps a copy, listed under **Opened before**; the bin removes it. The cartridge starts again next time; **Eject cartridge** or **Reboot to CONFIG** forgets it.

The FujiNet cartridge runs images up to 448K: plain ROMs, SuperGame with and without RAM and POKEY, Activision, Absolute and banked RAM. It refuses, with the reason, what needs a board it does not have (XM, XBoard, Versaboard, Megacart). An `.a78` says in its header which board it needs; a `.bin` cannot, so prefer the `.a78`.

A PAL cartridge brings up the PAL console while **Television** in Settings is on *Automatic*.

## Import a cartridge to SD

**Import cartridge to SD** copies a cartridge into FujiNet's SD folder, so CONFIG can list it and boot it.

# FujiNet

The FujiNet is FujiNet's own firmware, running inside the app, and the cartridge in the slot is its connection to the console.

## CONFIG

CONFIG is FujiNet's program for choosing what to run:

- **Hosts** are where games come from: the SD folder, and servers on the network.
- Pick a host and a game on it. FujiNet sends the image to the cartridge, which starts it, and a FujiNet game can keep talking to the network.
- **Reboot to CONFIG** brings CONFIG back.

## Configuration

**Configuration** opens FujiNet's own settings page: hosts, files and the rest. Only this device can reach it. **Restart FujiNet** starts FujiNet again under a running console.

## The console log

**Console log** shows what FujiNet prints, following the end while you are at the bottom. **Copy** puts it on the clipboard.

## An external FujiNet

**External FujiNet** in Settings skips the built-in one and connects to another FujiNet at the address you give, for example `192.168.1.20:11510`. Leave it empty for `127.0.0.1:11510`. That FujiNet must be listening there (its `[BOIP]` port). Use its own page and log.

# BIOS and High Score Cart

The console needs neither. The cartridge starts games itself, with the console in the state that the BIOS would leave it in. Atari's own BIOS and the High Score Cart's ROM are copyrighted, so they do not come with the app.

**Import…** takes your own copies: a file, several, or a zip. They are known by their size and checksum, whatever they are called.

- **With a BIOS** for the NTSC or the PAL console, [Settings](#settings) can choose it. The console then shows the Atari logo and starts the games that the BIOS accepts, as the real one does.
- **With the High Score Cart's ROM**, Settings can switch the cart on. Games that know it then keep their high scores, through FujiNet.

# Settings

- **Television** is the console: *NTSC* at 60 frames a second, *PAL* at 50, or *Automatic*, which goes by the cartridge.
- **BIOS** and **High Score Cart** are there once their ROMs are imported.
- **TV aspect** shows the picture 4:3, as a television did. Off, the pixels are square.
- **Smooth scaling** blends the pixels when the picture is stretched.
- **Full screen** hides the status and navigation bars.
- **Volume**, and **Sound behind other apps**.
- **Vibrate** and **Swap sides**, for the touch controls.
- **External FujiNet**: see [An external FujiNet](#an-external-fujinet).

A change to the console restarts it.

# Troubleshooting

- **FujiNet is not connected**: it is still starting, or the external address is wrong. The cartridge keeps trying.
- **A cartridge was refused**: the message says why.
- **A game does not start**: try a fire button, then the console's **RESET**. Some games want an `.a78` with a correct header.
- **The light gun does nothing**: the port must be on *Auto* or *XG-1 Light Gun*, and it needs a touchscreen.
- **A gamepad does nothing**: it may play the other player, or its buttons may have other jobs. See [Controllers and keys](#controllers-and-keys).
- **No sound**: check the volume in Settings and the device's own.
- **Everything is slow**: switch off the device's battery saver.

# About and licences

FujiNet Go Atari 7800 is free software under the GNU General Public License, version 3 or later. Copyright © 2026 Thomas Cherryhomes.

- **MAME** is the emulator: its Atari 7800 driver, with the FujiNet cartridge added (GPL-2.0-or-later as a whole; most of its files are BSD-3-Clause).
- **The FujiNet firmware** (GPL-3.0-or-later) runs inside the app, and the cartridge's own sources are the firmware's.
- **Oboe** and **AndroidX** (Apache-2.0) are Google's.
- No BIOS or other copyrighted ROM is part of the app.

[fujinet.online](https://fujinet.online/) · [Source code](https://github.com/FujiNetWIFI/fujinet-go-atari7800) · [Report an issue](https://github.com/FujiNetWIFI/fujinet-go-atari7800/issues)

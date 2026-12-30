/*
 * jni_bridge -- online.fujinet.go.atari7800.core.Native, over a7800session.h
 * and display.h. No behaviour lives here beyond marshalling and one lock.
 *
 * The lock: starting and stopping the machine takes it alone; a call that
 * needs the machine takes it shared and gives up when it cannot have it at
 * once, so the UI thread never waits for a start.
 *
 * Copyright (C) 2026 Thomas Cherryhomes
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include <algorithm>
#include <android/log.h>
#include <android/native_window_jni.h>
#include <jni.h>
#include <sys/system_properties.h>

#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <shared_mutex>
#include <string>
#include <vector>

#include "a7800session.h"
#include "fngo_mame.h"
#include "android_pads.h"
#include "audio_android.h"
#include "display.h"

#define FN(ret, name) \
  extern "C" JNIEXPORT ret JNICALL Java_online_fujinet_go_atari7800_core_Native_##name

namespace {

a7800session* g = nullptr;             // made once, never freed
std::shared_timed_mutex g_machine;

struct Machine {                       // the machine is there and stays there
  std::shared_lock<std::shared_timed_mutex> lock{g_machine, std::try_to_lock};
  explicit operator bool() const { return g && lock.owns_lock() && a7800session_is_running(g); }
};

std::string Str(JNIEnv* env, jstring s) {
  if (!s) return "";
  const char* c = env->GetStringUTFChars(s, nullptr);
  std::string r(c ? c : "");
  if (c) env->ReleaseStringUTFChars(s, c);
  return r;
}

// Not NewStringUTF: it aborts on bytes that are not UTF-8, and a log or a file
// name can hold any.
jstring JStr(JNIEnv* env, const std::string& s) {
  std::u16string out;
  out.reserve(s.size());
  for (size_t i = 0; i < s.size();) {
    const auto c = static_cast<unsigned char>(s[i]);
    const int n = c < 0x80 ? 1 : (c >> 5) == 6 ? 2 : (c >> 4) == 14 ? 3 : (c >> 3) == 30 ? 4 : 0;
    uint32_t cp = n == 1 ? c : n ? c & (0x7F >> n) : 0;
    bool ok = n && i + n <= s.size();
    for (int k = 1; ok && k < n; ++k) {
      const auto d = static_cast<unsigned char>(s[i + k]);
      ok = (d & 0xC0) == 0x80;
      cp = cp << 6 | (d & 0x3F);
    }
    if (!ok || cp > 0x10FFFF) { out.push_back(0xFFFD); ++i; continue; }
    if (cp >= 0x10000) {
      out.push_back(static_cast<char16_t>(0xD800 + ((cp - 0x10000) >> 10)));
      out.push_back(static_cast<char16_t>(0xDC00 + ((cp - 0x10000) & 0x3FF)));
    } else out.push_back(static_cast<char16_t>(cp));
    i += n;
  }
  return env->NewString(reinterpret_cast<const jchar*>(out.data()), static_cast<jsize>(out.size()));
}
jstring JStr(JNIEnv* env, const char* s) { return s ? JStr(env, std::string(s)) : nullptr; }

jboolean B(bool v) { return v ? JNI_TRUE : JNI_FALSE; }

}  // namespace

/* ---- lifecycle (on the session's worker thread) ----------------------------- */

FN(jboolean, create)(JNIEnv* env, jobject, jstring config_dir, jstring data_dir) {
  if (g) return JNI_TRUE;
  const std::string config = Str(env, config_dir), data = Str(env, data_dir);
  a7800session_paths paths{};
  paths.config_dir = config.c_str();
  paths.data_dir = data.c_str();
  paths.fujinet_lib = "libfujinet.so";            // the app's own, by the linker's search
  g = a7800session_new(&paths);
  if (g) {
    display::SetOptions(a7800session_get_int(g, "smooth", 0), a7800session_get_int(g, "aspect", 0) == 0);
    AudioSetVolume(a7800session_get_int(g, "volume", 100));
    display::Start(g);
  }
  return B(g);
}

namespace {
bool Start() {
  // for measuring: adb shell setprop debug.a7800.patience 0, then start the app
  char us[PROP_VALUE_MAX] = "";
  if (__system_property_get("debug.a7800.patience", us) > 0) fngo_mame_fujinet_patience(std::atoi(us));
  display::MachineStarting();
  if (a7800session_start(g, nullptr) == 0) return true;
  display::MachineStopped();
  a7800session_stop(g);
  return false;
}
void Stop() {
  a7800session_stop(g);
  display::MachineStopped();
}
}  // namespace

FN(jboolean, start)(JNIEnv*, jobject) {
  const std::unique_lock lock(g_machine);
  return B(g && (a7800session_is_running(g) || Start()));
}
/* All of it off and on, FujiNet too, for settings that nothing less applies. */
FN(jboolean, restart)(JNIEnv*, jobject) {
  const std::unique_lock lock(g_machine);
  if (!g) return JNI_FALSE;
  if (a7800session_is_running(g)) Stop();
  return B(Start());
}
/* A cartridge file into the slot, and the console off and on; "" is CONFIG. */
FN(jboolean, insert)(JNIEnv* env, jobject, jstring path) {
  const std::string file = Str(env, path);
  const std::unique_lock lock(g_machine);
  if (!g || !a7800session_is_running(g)) return JNI_FALSE;
  return B((file.empty() ? a7800session_reboot_to_config(g) : a7800session_load_cart(g, file.c_str())) == 0);
}
FN(void, stop)(JNIEnv*, jobject) {
  const std::unique_lock lock(g_machine);
  if (!g) return;
  Stop();
  a7800session_settings_flush(g);
}

FN(jboolean, isRunning)(JNIEnv*, jobject) { return B(g && a7800session_is_running(g)); }
FN(jstring, lastError)(JNIEnv* env, jobject) { return JStr(env, g ? a7800session_last_error(g) : "no session"); }

/* The console's power switch: an opened cartridge starts over, a game from
 * FujiNet gives way to CONFIG. */
FN(void, powerCycle)(JNIEnv*, jobject) { if (const Machine m; m) a7800session_power_cycle(g); }

/* What this is as a cartridge: null when it can be one, else why not. */
FN(jstring, cartProblem)(JNIEnv* env, jobject, jbyteArray image) {
  const jsize n = env->GetArrayLength(image);
  std::vector<uint8_t> bytes(static_cast<size_t>(n));
  env->GetByteArrayRegion(image, 0, n, reinterpret_cast<jbyte*>(bytes.data()));
  char why[256] = "";
  fngo_mame_plan_t plan;
  if (fngo_mame_plan(bytes.data(), static_cast<uint32_t>(n), nullptr, &plan, why, sizeof why) == 0) return nullptr;
  return JStr(env, why[0] ? why : "the cartridge cannot run it");
}
/* The first cartridge image in a .7z, or null. */
FN(jbyteArray, unpack)(JNIEnv* env, jobject, jstring path) {
  uint8_t* data = nullptr;
  uint32_t size = 0;
  char name[256] = "";
  if (fngo_mame_archive_read(Str(env, path).c_str(), ".a78;.bin;.rom;.u7", &data, &size, name, sizeof name) != 0) return nullptr;
  jbyteArray out = env->NewByteArray(static_cast<jsize>(size));
  if (out) env->SetByteArrayRegion(out, 0, static_cast<jsize>(size), reinterpret_cast<const jbyte*>(data));
  fngo_mame_free(data);
  return out;
}

/* ---- the console: each of the setters starts another one when it must ---------- */

FN(jint, region)(JNIEnv*, jobject) { return g ? a7800session_region(g) : 0; }
FN(jint, runningRegion)(JNIEnv*, jobject) { return g ? a7800session_running_region(g) : A7800_REGION_NTSC; }
FN(void, setRegion)(JNIEnv*, jobject, jint region) {
  const std::unique_lock lock(g_machine);
  if (g) a7800session_set_region(g, region);
}

FN(jint, biosCount)(JNIEnv*, jobject) { return a7800session_bios_count(); }
FN(jstring, biosTitle)(JNIEnv* env, jobject, jint i) {
  const a7800_bios_info* b = a7800session_bios_info(i);
  return JStr(env, b ? b->desc : nullptr);
}
FN(jstring, biosFile)(JNIEnv* env, jobject, jint i) {
  const a7800_bios_info* b = a7800session_bios_info(i);
  if (!b || !g) return JStr(env, "");
  return JStr(env, std::string(a7800session_roms_path(g)) + (b->region == A7800_REGION_PAL ? "/a7800p/" : "/a7800/") + b->file);
}
FN(jint, biosRegion)(JNIEnv*, jobject, jint i) {
  const a7800_bios_info* b = a7800session_bios_info(i);
  return b ? b->region : 0;
}
FN(jboolean, biosAvailable)(JNIEnv*, jobject, jint i) { return B(g && a7800session_bios_available(g, i)); }
/* The one a region's console starts with, or -1. */
FN(jint, bios)(JNIEnv*, jobject, jint region) { return g ? a7800session_bios(g, region) : -1; }
FN(void, setBios)(JNIEnv*, jobject, jint region, jint i) {
  const std::unique_lock lock(g_machine);
  if (g) a7800session_set_bios(g, region, i);
}
FN(jboolean, hscAvailable)(JNIEnv*, jobject) { return B(g && a7800session_hsc_available(g)); }
FN(jstring, hscFile)(JNIEnv* env, jobject) {
  return JStr(env, g ? std::string(a7800session_roms_path(g)) + "/hsc/highscre.bin" : std::string());
}
FN(jboolean, hsc)(JNIEnv*, jobject) { return B(g && a7800session_hsc(g)); }
FN(void, setHsc)(JNIEnv*, jobject, jboolean on) {
  const std::unique_lock lock(g_machine);
  if (g) a7800session_set_hsc(g, on);
}
/* A BIOS or the High Score Cart's ROM, known by size and CRC-32, whatever it is called. */
FN(jboolean, isRom)(JNIEnv* env, jobject, jstring path) { return B(a7800session_media_is_rom(Str(env, path).c_str())); }
/* What was imported, or null. */
FN(jstring, importRom)(JNIEnv* env, jobject, jstring path) {
  char what[128] = "";
  if (!g || a7800session_import_rom(g, Str(env, path).c_str(), what, sizeof what) != 0) return nullptr;
  return JStr(env, what);
}

/* ---- the controller ports -------------------------------------------------------- */

FN(jstring, portTypeName)(JNIEnv* env, jobject, jint type) { return JStr(env, a7800_ctrl_type_name(type)); }
FN(jint, portType)(JNIEnv*, jobject, jint port) { return g ? a7800session_port_type(g, port) : 0; }
FN(void, setPortType)(JNIEnv*, jobject, jint port, jint type) {
  const std::shared_lock lock(g_machine);
  if (g) a7800session_set_port_type(g, port, type);
}
/* The light gun, at a place in the picture from 0 to 1 each way; bit 0 fires,
 * bit 1 fires beside the screen, as some games reload. */
FN(void, aim)(JNIEnv*, jobject, jfloat x, jfloat y, jint buttons) {
  if (!g) return;
  const bool inside = x >= 0 && x < 1 && y >= 0 && y < 1;
  int px = static_cast<int>(x * A7800SESSION_FB_WIDTH), py = static_cast<int>(y * display::Lines());
  // The core's gun is calibrated to Barnyard Blaster and Meltdown. Alien Brigade
  // works the aim out in its own way and puts it right of and above the finger.
  const uint32_t crc = a7800session_cart_crc(g);
  if (crc == 0xC8849D36u || crc == 0x6A19F0FEu) { px = std::max(0, px - 12); py += 7; }
  a7800session_pointer(g, px, py, inside, static_cast<unsigned>(buttons));
}

/* ---- picture and sound ------------------------------------------------------- */

FN(void, setSurface)(JNIEnv* env, jobject, jobject surface) {
  display::SetWindow(surface ? ANativeWindow_fromSurface(env, surface) : nullptr);
}
FN(void, setSurfaceSize)(JNIEnv*, jobject, jint w, jint h) { display::SetSize(w, h); }
FN(void, setDisplayOptions)(JNIEnv*, jobject, jboolean smooth, jboolean aspect) {
  if (g) {
    a7800session_set_int(g, "smooth", smooth ? 1 : 0);
    a7800session_set_int(g, "aspect", aspect ? 0 : 1);
  }
  display::SetOptions(smooth, aspect);
}
FN(void, setVisible)(JNIEnv*, jobject, jboolean on) { display::SetVisible(on); }
FN(jstring, report)(JNIEnv* env, jobject) { return JStr(env, g ? display::Report() : ""); }
FN(jlong, frameCount)(JNIEnv*, jobject) { return g ? static_cast<jlong>(a7800session_frame_count(g)) : 0; }
FN(jintArray, screenshot)(JNIEnv* env, jobject) {
  if (!g) return nullptr;
  std::vector<uint32_t> px(A7800SESSION_FB_WIDTH * A7800SESSION_FB_MAX_HEIGHT);
  uint64_t serial = 0;
  int lines = 0;
  if (!a7800session_copy_frame(g, px.data(), &lines, &serial)) return nullptr;
  const jsize n = A7800SESSION_FB_WIDTH * lines;
  for (auto& p : px) p |= 0xFF000000u;
  jintArray out = env->NewIntArray(n);
  if (out) env->SetIntArrayRegion(out, 0, n, reinterpret_cast<const jint*>(px.data()));
  return out;
}
FN(void, setVolume)(JNIEnv*, jobject, jint percent) {
  if (g) a7800session_set_int(g, "volume", percent);
  AudioSetVolume(percent);
}
FN(void, setGain)(JNIEnv*, jobject, jfloat gain) { AudioSetGain(gain); }

/* ---- settings ------------------------------------------------------------------ */

FN(jint, getInt)(JNIEnv* env, jobject, jstring key, jint def) {
  return g ? a7800session_get_int(g, Str(env, key).c_str(), def) : def;
}
FN(void, setInt)(JNIEnv* env, jobject, jstring key, jint value) {
  if (g) a7800session_set_int(g, Str(env, key).c_str(), value);
}
FN(jstring, getStr)(JNIEnv* env, jobject, jstring key, jstring def) {
  const std::string d = Str(env, def);
  return JStr(env, g ? a7800session_get_str(g, Str(env, key).c_str(), d.c_str()) : d.c_str());
}
FN(void, setStr)(JNIEnv* env, jobject, jstring key, jstring value) {
  if (g) a7800session_set_str(g, Str(env, key).c_str(), Str(env, value).c_str());
}
FN(void, flush)(JNIEnv*, jobject) { if (g) a7800session_settings_flush(g); }

/* ---- input ---------------------------------------------------------------------- */

FN(void, press)(JNIEnv*, jobject, jint target, jboolean down) { if (g) a7800session_press(g, target, down); }
/* All that touch and a remote hold for a player: bit n is a7800_action n. */
FN(void, hold)(JNIEnv*, jobject, jint player, jint mask) {
  if (!g) return;
  a7800session_pointer_set(g, player, static_cast<unsigned>(mask));
}
FN(void, releaseAll)(JNIEnv*, jobject) {
  if (!g) return;
  a7800session_release_all(g);
  for (int p = 0; p < A7800_PORTS; ++p) a7800session_pointer_set(g, p, 0);
  a7800session_pointer(g, 0, 0, 0, 0);
}
FN(void, setAnalog)(JNIEnv*, jobject, jboolean on) { if (g) a7800session_set_analog(g, on); }

/* What the controllers' art follows, in one call: the two players' held masks,
 * the console's switches' (a difficulty one is set at A), the pad generation,
 * running, the cartridge's CRC, the FujiNet link, what is in the two ports,
 * whether one of them is a light gun, and the picture's lines. */
FN(void, controls)(JNIEnv* env, jobject, jintArray out) {
  jint v[11] = {};
  if (g) {
    for (int p = 0; p < A7800_PORTS; ++p) {
      v[p] = static_cast<jint>(a7800session_buttons_held(g, p));
      v[7 + p] = a7800session_view_type(g, p);
    }
    for (int b = 0; b < A7800_SW_COUNT; ++b) v[2] |= a7800session_switch_held(g, b) ? 1 << b : 0;
    v[3] = static_cast<jint>(a7800session_gamepad_generation(g));
    v[6] = -1;
    if (const Machine m; m) {
      v[4] = 1;
      v[5] = static_cast<jint>(a7800session_cart_crc(g));
      v[6] = a7800session_fujinet_link(g);
      v[9] = a7800session_lightgun_active(g);
    }
    v[10] = display::Lines();
  }
  env->SetIntArrayRegion(out, 0, 11, v);
}
FN(jboolean, key)(JNIEnv*, jobject, jint keysym, jboolean down, jboolean ctrl) {
  if (!g || (ctrl && down)) return JNI_FALSE;
  const auto sym = static_cast<uint32_t>(keysym);
  if (const int act = a7800session_key_sysaction(g, sym); act >= 0) {
    if (down && act != A7800_SYSACT_PAUSE) a7800session_sysaction_post(g, act);
    return B(act != A7800_SYSACT_PAUSE);
  }
  return B(a7800session_key(g, sym, down));
}

FN(jint, keysymFromEvdev)(JNIEnv*, jobject, jint code) {
  return static_cast<jint>(a7800session_keysym_from_evdev(static_cast<unsigned>(code)));
}
FN(jstring, keysymName)(JNIEnv* env, jobject, jint keysym) {
  char name[64] = "";
  a7800session_keysym_name(static_cast<uint32_t>(keysym), name, sizeof name);
  return JStr(env, name);
}
FN(jboolean, keyReserved)(JNIEnv*, jobject, jint keysym) {
  return B(a7800session_key_reserved(static_cast<uint32_t>(keysym)));
}

/* ---- bindings --------------------------------------------------------------------- */

FN(jstring, targetName)(JNIEnv* env, jobject, jint target) { return JStr(env, a7800_target_name(target)); }
FN(jint, bindingKey)(JNIEnv*, jobject, jint target) {
  return g ? static_cast<jint>(a7800session_binding_get(g, target).keysym) : 0;
}
FN(jint, bindingButton)(JNIEnv*, jobject, jint target) {
  return g ? a7800session_binding_get(g, target).button : A7800_PAD_BTN_NONE;
}
/* Both answer with the control it was taken from, or "". */
FN(jstring, bindKey)(JNIEnv* env, jobject, jint target, jint keysym) {
  char stolen[128] = "";
  if (g) a7800session_binding_set_key(g, target, static_cast<uint32_t>(keysym), stolen, sizeof stolen);
  return JStr(env, stolen);
}
FN(jstring, bindButton)(JNIEnv* env, jobject, jint target, jint button) {
  char stolen[128] = "";
  if (g) a7800session_binding_set_button(g, target, button, stolen, sizeof stolen);
  return JStr(env, stolen);
}
FN(void, bindingClear)(JNIEnv*, jobject, jint target) {
  if (!g) return;
  a7800session_binding_clear(g, target);
}
FN(void, bindingsReset)(JNIEnv*, jobject) { if (g) a7800session_bindings_reset(g); }
FN(jstring, padButtonName)(JNIEnv* env, jobject, jint button) { return JStr(env, a7800_pad_button_name(button)); }

/* ---- gamepads ---------------------------------------------------------------------- */

FN(void, padAdded)(JNIEnv* env, jobject, jint device, jstring name, jstring descriptor, jboolean mapped) {
  android_pads::Added(device, Str(env, name), Str(env, descriptor), mapped);
}
FN(void, padRemoved)(JNIEnv*, jobject, jint device) { android_pads::Removed(device); }
FN(void, padButton)(JNIEnv*, jobject, jint device, jint button, jboolean down) {
  android_pads::Button(device, button, down);
}
FN(void, padAxes)(JNIEnv* env, jobject, jint device, jfloatArray axes) {
  float v[8] = {};
  env->GetFloatArrayRegion(axes, 0, 8, v);
  android_pads::Axes(device, v);
}
FN(void, padsRelease)(JNIEnv*, jobject) { android_pads::ReleaseAll(); }

FN(jint, padCount)(JNIEnv*, jobject) { const Machine m; return m ? a7800session_gamepad_count(g) : 0; }
FN(jstring, padName)(JNIEnv* env, jobject, jint i) {
  char name[128] = "";
  if (const Machine m; m) a7800session_gamepad_name(g, i, name, sizeof name);
  return JStr(env, name);
}
FN(void, padAssign)(JNIEnv*, jobject, jint i, jint port) { if (const Machine m; m) a7800session_gamepad_assign(g, i, port); }
FN(jint, padAssignment)(JNIEnv*, jobject, jint i) { const Machine m; return m ? a7800session_gamepad_assignment(g, i) : -1; }
FN(jint, padPort)(JNIEnv*, jobject, jint i) { const Machine m; return m ? a7800session_gamepad_effective_port(g, i) : -1; }
FN(jstring, padEvent)(JNIEnv* env, jobject) {
  char text[160] = "";
  if (g) a7800session_gamepad_last_event(g, text, sizeof text);
  return JStr(env, text);
}
FN(void, captureBegin)(JNIEnv*, jobject) { if (const Machine m; m) a7800session_gamepad_capture_begin(g); }
FN(void, captureCancel)(JNIEnv*, jobject) { if (const Machine m; m) a7800session_gamepad_capture_cancel(g); }
/* The captured button, or -2 while there is none. */
FN(jint, capturePoll)(JNIEnv*, jobject) {
  int button = -2;
  if (const Machine m; m && !a7800session_gamepad_capture_poll(g, &button)) button = -2;
  return button;
}

/* The system actions that a key or a pad's button asked for: bit n is
 * a7800_sysaction n. */
FN(jint, takeSysaction)(JNIEnv*, jobject) {
  jint asked = 0;
  for (int act = 0; g && a7800session_sysaction_take(g, &act);) asked |= 1 << act;
  return asked;
}

/* ---- FujiNet -------------------------------------------------------------------------- */

FN(jboolean, fujinetRunning)(JNIEnv*, jobject) { return B(g && a7800session_fujinet_running(g)); }
FN(jboolean, fujinetExternal)(JNIEnv*, jobject) { return B(g && a7800session_fujinet_external(g)); }
FN(jstring, fujinetEndpoint)(JNIEnv* env, jobject) { return JStr(env, g ? a7800session_boip_endpoint(g) : ""); }
FN(jstring, webUiUrl)(JNIEnv* env, jobject) { return JStr(env, g ? a7800session_fujinet_webui_url(g) : ""); }
FN(jstring, fujinetLog)(JNIEnv* env, jobject) {
  std::vector<char> text(256 * 1024);
  if (g) a7800session_fujinet_copy_log(g, text.data(), static_cast<int>(text.size()));
  return JStr(env, text.data());
}
FN(jboolean, fujinetRestart)(JNIEnv*, jobject) {
  const std::shared_lock lock(g_machine);
  return B(g && a7800session_fujinet_restart(g) == 0);
}
/* FujiNet's own web page restarts it by ending it. */
FN(jboolean, fujinetEnded)(JNIEnv*, jobject) { const Machine m; return B(m && a7800session_fujinet_ended(g)); }
FN(jboolean, validHostPort)(JNIEnv* env, jobject, jstring text) {
  char host[80];
  int port;
  return B(a7800session_parse_hostport(Str(env, text).c_str(), host, sizeof host, &port) == 0);
}

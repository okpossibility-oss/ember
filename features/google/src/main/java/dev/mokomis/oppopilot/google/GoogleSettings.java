// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google;

import java.util.*;
import java.util.regex.*;

/**
 * The Google integration settings: system properties written by root from Ember's page and read by
 * the hooks in system_server, SystemUI, the launcher and the Google app. Free of Android types so
 * the page, the hooks and the JVM tests share one set of names, ranges and defaults.
 *
 * <p>Every switch is off until the user turns it on. An unset or invalid property reads as its
 * default, so a hook never acts on a value Ember didn't write.
 */
public final class GoogleSettings {
  private GoogleSettings() {}

  public static final String PREFIX = "persist.ember.google.";

  /** Gesture-bar long-press opens Circle to Search; also spoofs a Pixel inside the Google app. */
  public static final String CTS = PREFIX + "cts";

  /** Long-press hold time in ms; 0 keeps ColorOS's own 800 ms. */
  public static final String HOLD = PREFIX + "hold";

  /** Wait between the long-press and opening the search, in ms. */
  public static final String DELAY = PREFIX + "delay";

  /** Bottom-left / bottom-right corner inward swipe opens the default digital assistant. */
  public static final String CORNER_ASSIST = PREFIX + "cornerassist";

  /** "Hey Google": hotword permissions and keeping Google as the voice service. */
  public static final String HOTWORD = PREFIX + "hotword";

  /** Holding the power button opens the default assistant instead of Breeno. */
  public static final String POWER_KEY = PREFIX + "powerkey";

  /** Stop the HeyTap app store disabling or hiding Google's core apps. */
  public static final String GUARD = PREFIX + "guard";

  public static final int STOCK_HOLD_MS = 800;
  public static final int DEFAULT_DELAY_MS = 250;

  /** Every key, in the order the page and the status output use. */
  public static final List<String> KEYS =
      Collections.unmodifiableList(
          Arrays.asList(CTS, HOLD, DELAY, CORNER_ASSIST, HOTWORD, POWER_KEY, GUARD));

  public static boolean isSwitch(String key) {
    return key.equals(CTS)
        || key.equals(CORNER_ASSIST)
        || key.equals(HOTWORD)
        || key.equals(POWER_KEY)
        || key.equals(GUARD);
  }

  public static int defaultValue(String key) {
    known(key);
    if (key.equals(DELAY)) return DEFAULT_DELAY_MS;
    return 0;
  }

  /** Whether a value may be written for a key. Times outside the range are refused, not clamped. */
  public static boolean valid(String key, int value) {
    known(key);
    if (isSwitch(key)) return value == 0 || value == 1;
    if (key.equals(HOLD)) return value == 0 || (value >= 150 && value <= 2000);
    return value >= 0 && value <= 2000; // DELAY
  }

  /** Throws unless a value may be written for a key. Call before any shell interpolation. */
  public static void check(String key, int value) {
    if (!valid(key, value))
      throw new IllegalArgumentException("Unsupported value " + value + " for " + key);
  }

  /** A raw property value as the hooks read it: unset, malformed or out of range → default. */
  public static int value(String key, String raw) {
    if (raw != null && raw.matches("\\d{1,5}")) {
      int v = Integer.parseInt(raw);
      if (valid(key, v)) return v;
    }
    return defaultValue(key);
  }

  /** Reads `getprop` output into key → raw value for Ember's Google properties only. */
  public static Map<String, String> parseGetprop(String out) {
    Map<String, String> raw = new HashMap<>();
    Matcher m =
        Pattern.compile("^\\[(" + Pattern.quote(PREFIX) + "[a-z]+)\\]: \\[([^\\]]*)\\]$", Pattern.MULTILINE)
            .matcher(out);
    while (m.find()) if (KEYS.contains(m.group(1))) raw.put(m.group(1), m.group(2));
    return raw;
  }

  /** Effective values: what the hooks would act on for this `getprop` output. */
  public static Map<String, Integer> effective(Map<String, String> raw) {
    Map<String, Integer> out = new LinkedHashMap<>();
    for (String key : KEYS) out.put(key, value(key, raw.get(key)));
    return out;
  }

  /**
   * Converts the ColorCTS app's {@code settings.xml} shared preferences into Ember values, using
   * ColorCTS's own defaults for anything it never saved (all switches on, 250 ms delay, 500 ms
   * hold). ColorCTS had no off switch for the gesture itself, so CTS comes across as on. Values
   * Ember can't store are dropped and keep Ember's default.
   */
  public static Map<String, Integer> fromColorCts(String xml) {
    Map<String, Integer> out = new LinkedHashMap<>();
    out.put(CTS, 1);
    out.put(HOLD, 500);
    out.put(DELAY, 250);
    out.put(CORNER_ASSIST, 0);
    out.put(HOTWORD, 1);
    out.put(POWER_KEY, 1);
    out.put(GUARD, 1);
    if (xml == null) return out;
    Map<String, String> names = new HashMap<>();
    names.put("hold_duration_ms", HOLD);
    names.put("trigger_delay_ms", DELAY);
    names.put("hey_google_enabled", HOTWORD);
    names.put("power_key_assistant", POWER_KEY);
    names.put("protect_google_apps", GUARD);
    Matcher m =
        Pattern.compile("<(int|boolean) name=\"([a-z_]+)\" value=\"([^\"]*)\"\\s*/>").matcher(xml);
    while (m.find()) {
      String key = names.get(m.group(2));
      if (key == null) continue;
      String v = m.group(3);
      Integer parsed = null;
      if (m.group(1).equals("boolean") && isSwitch(key)) {
        if (v.equals("true")) parsed = 1;
        else if (v.equals("false")) parsed = 0;
      } else if (m.group(1).equals("int") && !isSwitch(key) && v.matches("\\d{1,5}")) {
        parsed = Integer.parseInt(v);
      }
      if (parsed != null && valid(key, parsed)) out.put(key, parsed);
      else if (parsed != null) out.put(key, defaultValue(key));
    }
    return out;
  }

  private static void known(String key) {
    if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown Google setting");
  }
}

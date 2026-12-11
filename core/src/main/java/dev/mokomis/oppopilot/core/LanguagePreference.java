// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import android.content.Context;

/** Language preference persisted alongside ThemePreference: follow system, Chinese or English. */
public final class LanguagePreference {
  private static final String PREFS = "ui", KEY = "lang";

  private LanguagePreference() {}

  public static String mode(Context c) {
    return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, I18n.MODE_SYSTEM);
  }

  public static void apply(Context c) {
    I18n.setMode(mode(c));
  }

  public static void toggle(Context c) {
    String next = I18n.zh() ? I18n.MODE_EN : I18n.MODE_ZH;
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next).apply();
    I18n.setMode(next);
  }
}

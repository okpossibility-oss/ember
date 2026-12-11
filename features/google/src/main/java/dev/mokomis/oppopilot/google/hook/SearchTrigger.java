// SPDX-License-Identifier: GPL-3.0-only
// Adapted from ColorCTS CSMSHooker/TriggerFeedback (MIT, see THIRD_PARTY_LICENSE_COLORCTS.txt).
package dev.mokomis.oppopilot.google.hook;

import android.os.*;
import dev.mokomis.oppopilot.google.GoogleSettings;
import java.lang.reflect.Method;

/** Caller side (SystemUI or the launcher): wait the chosen delay, then open Circle to Search. */
final class SearchTrigger {
  private SearchTrigger() {}

  private static Handler handler;
  private static Method showSession;

  /** Schedules the search; the caller has already debounced the gesture. */
  static synchronized void schedule(String source) {
    if (handler == null) handler = new Handler(Looper.getMainLooper());
    HookEnv.info("Circle to Search from " + source);
    handler.removeCallbacksAndMessages(null);
    handler.postDelayed(SearchTrigger::invoke, HookEnv.setting(GoogleSettings.DELAY));
  }

  static void invoke() {
    if (startContextualSearch()) return;
    if (viaVoiceInteraction()) return;
    HookEnv.error("every way of opening Circle to Search failed; see errors above", null);
  }

  /** Android 15+ path: IContextualSearchManager.startContextualSearch. */
  private static boolean startContextualSearch() {
    try {
      int entry = 1;
      try {
        entry =
            Class.forName("android.app.contextualsearch.ContextualSearchManager")
                .getField("ENTRYPOINT_LONG_PRESS_NAV_HANDLE")
                .getInt(null);
      } catch (Throwable ignored) {
      }
      Class<?> icsm = Class.forName("android.app.contextualsearch.IContextualSearchManager");
      IBinder binder = service("contextual_search");
      if (binder == null) throw new IllegalStateException("contextual_search service not running");
      Object proxy =
          Class.forName("android.app.contextualsearch.IContextualSearchManager$Stub")
              .getMethod("asInterface", IBinder.class)
              .invoke(null, binder);
      // Android 16: (int). Android 17: (int, ContextualSearchConfig), config nullable.
      Method m = HookEnv.firstMethod(icsm, "startContextualSearch");
      if (m == null) throw new NoSuchMethodException("startContextualSearch");
      long token = Binder.clearCallingIdentity();
      try {
        HookEnv.invokeFlexible(m, proxy, entry);
      } finally {
        Binder.restoreCallingIdentity(token);
      }
      return true;
    } catch (Throwable t) {
      HookEnv.error("contextual search service call failed", t.getCause() != null ? t.getCause() : t);
      return false;
    }
  }

  /** Fallback through the default assistant; Google must be the default digital assistant. */
  private static boolean viaVoiceInteraction() {
    try {
      Class<?> iVims = Class.forName("com.android.internal.app.IVoiceInteractionManagerService");
      Object vims =
          Class.forName("com.android.internal.app.IVoiceInteractionManagerService$Stub")
              .getMethod("asInterface", IBinder.class)
              .invoke(null, service("voiceinteraction"));
      Method m = showSession;
      if (m == null) {
        try {
          for (Object e : org.lsposed.hiddenapibypass.HiddenApiBypass.getDeclaredMethods(iVims))
            if (e instanceof Method
                && ((Method) e).getName().equals("showSessionFromSession")
                && (m == null || ((Method) e).getParameterCount() > m.getParameterCount()))
              m = (Method) e;
        } catch (Throwable ignored) {
        }
        if (m == null) m = HookEnv.firstMethod(iVims, "showSessionFromSession");
        if (m == null) throw new NoSuchMethodException("showSessionFromSession");
        showSession = m;
      }
      Bundle bundle = new Bundle();
      bundle.putLong("invocation_time_ms", SystemClock.elapsedRealtime());
      bundle.putInt("omni.entry_point", 1);
      // flags 7 = SHOW_WITH_ASSIST | SHOW_WITH_SCREENSHOT | SHOW_SOURCE_ASSIST_GESTURE
      Object result = HookEnv.invokeFlexible(m, vims, bundle, 7);
      return !Boolean.FALSE.equals(result);
    } catch (Throwable t) {
      HookEnv.error("assistant fallback failed", t.getCause() != null ? t.getCause() : t);
      return false;
    }
  }

  static IBinder service(String name) throws Exception {
    return (IBinder)
        Class.forName("android.os.ServiceManager")
            .getMethod("getService", String.class)
            .invoke(null, name);
  }
}

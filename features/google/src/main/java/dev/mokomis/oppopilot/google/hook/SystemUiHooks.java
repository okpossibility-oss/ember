// SPDX-License-Identifier: GPL-3.0-only
// Adapted from ColorCTS ColorOSSystemUIHooker and GenericPressHooker
// (MIT, see THIRD_PARTY_LICENSE_COLORCTS.txt) and zopulus/coogle AssistantSystemUiHooks /
// AssistantFeatureHooks (GPL-3.0, see THIRD_PARTY_NOTICES.md).
package dev.mokomis.oppopilot.google.hook;

import android.app.ActivityManager;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import dev.mokomis.oppopilot.google.GoogleSettings;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * SystemUI:
 *
 * <ul>
 *   <li>Restores ColorOS 17 China visible gesture-bar Circle to Search through
 *       {@link VisibleCircleBridge} and suppresses domestic Breeno/OCR long-press handlers.
 *   <li>Scopes {@code AssistManager.startAssist$1} + {@code FeatureOption.isExpRegion} so
 *       bottom-left / bottom-right corner inward swipes (invocation type 1) open the default
 *       digital assistant (Google / Gemini) instead of being blocked or hijacked into Circle to
 *       Search, while Circle to Search invocations (types 8 / 1000) route cleanly to
 *       {@link SearchTrigger}.
 * </ul>
 *
 * <p>All hooks pass through to ColorOS while their switches are off.
 */
final class SystemUiHooks {
  private SystemUiHooks() {}

  private static final int INVOCATION_TYPE_CORNER_ASSIST = 1;
  private static final int INVOCATION_TYPE_POWER_BUTTON = 6;
  private static final int INVOCATION_TYPE_CIRCLE_TO_SEARCH = 8;
  private static final int INVOCATION_TYPE_CIRCLE_TO_SEARCH_ALT = 1000;

  private static final String GOOGLE_ASSISTANT_APP_FEATURE =
      "com.android.systemui.google_assistant_supported";
  private static final String SECURE_ASSISTANT_TUTORIAL = "op_assist_started";
  private static final String SYSTEM_QUICK_TURN_ON_VOICE = "quick_turn_on_voice_assistant";

  private static final String[] FEATURE_OPTION = {
    "com.oplusos.systemui.common.feature.CustomizeFeatureOption",
    "com.oplus.systemui.common.feature.CustomizeFeatureOption",
    "com.oplus.systemui.feature.CustomizeFeatureOption",
  };
  private static final String[] NAVBAR_UTILS = {
    "com.oplus.systemui.navigationbar.utils.OplusNavBarUtils",
    "com.oplus.systemui.navigationbar.util.OplusNavBarUtils",
    "com.oplusos.systemui.navigationbar.utils.OplusNavBarUtils",
  };
  private static final String[] HANDLE_CONTROLLER = {
    "com.oplus.systemui.navigationbar.gesture.otherbusiness.GestureHomeHandleEventController",
    "com.oplus.systemui.navigationbar.gesture.business.GestureHomeHandleEventController",
    "com.oplus.systemui.navigationbar.gesture.GestureHomeHandleEventController",
  };

  /** Views and listeners that belong to the gesture bar. */
  private static final Pattern HANDLE =
      Pattern.compile(
          "(?i)(navigationhandle|homehandle|gesturehandle|navhandle|handleview|navigationbar|navbar|gesturehome|bottomgesture|oplusgesture)");

  /** Intents ColorOS China fires on a handle long-press instead of Circle to Search. */
  private static final Pattern OCR_INTENT =
      Pattern.compile(
          "(?i)(ocr|colordirect|directservice|breeno|xiaobu|screenrecogn|recognize_screen|circletosearch|circle_to_search)");

  private static volatile boolean installed;
  private static volatile boolean attachHooked;
  private static volatile long lastTrigger;
  private static long installedAt;
  private static Field monitorField, innerMonitorField;
  private static Method forcePilfer, pilfer;
  private static volatile Object cachedMonitor, controller;

  @android.annotation.SuppressLint("StaticFieldLeak")
  private static volatile Context systemUiContext;

  private static final ThreadLocal<ArrayDeque<Boolean>> nativeAssistantRouteFrames =
      new ThreadLocal<>();

  private static final XposedInterface.Hooker TRUE_WHEN_ON =
      chain -> HookEnv.on(GoogleSettings.CTS) ? true : chain.proceed();

  static Context appContext() {
    Context c = systemUiContext;
    if (c != null) return c;
    c = HookEnv.application();
    if (c != null) {
      systemUiContext = c.getApplicationContext() != null ? c.getApplicationContext() : c;
      return systemUiContext;
    }
    return HookEnv.systemContext();
  }

  // Runs inside SystemUI (platform-signed), where hidden API restrictions don't apply.
  @android.annotation.SuppressLint({
    "BlockedPrivateApi",
    "PrivateApi",
    "SoonBlockedPrivateApi",
    "DiscouragedPrivateApi"
  })
  static synchronized boolean install(ClassLoader cl) {
    installAttachHook();
    // Skip secondary LoadedApk.updateApplicationInfo callbacks whose ClassLoader has no SystemUI dex.
    Class<?> assist = HookEnv.optionalClass(cl, "com.android.systemui.assist.AssistManager");
    if (assist == null || installed) return false;
    installed = true;
    installedAt = System.currentTimeMillis();

    // Native assistant / corner-swipe / power-key gates in SystemUI.
    HookEnv.hookBreenoFeatureOff(cl);
    hookBreenoPowerFeatureOff(cl);
    hookGoogleAssistantAppFeature(cl);
    hookAssistantTutorialState(cl);
    hookNativeAssistantRoute(cl, assist);

    if (!HookEnv.on(GoogleSettings.CTS)) return true;

    HookEnv.hookContextualSearchFeature(cl, "android.app.ApplicationPackageManager");

    // 1. Feature flags (fields set once at startup; getters hooked, and re-applied after init).
    try {
      Class<?> options = HookEnv.firstClass(cl, FEATURE_OPTION);
      if (options != null) {
        List<Field> ctsFields = new ArrayList<>();
        for (Field f : options.getDeclaredFields())
          if (Modifier.isStatic(f.getModifiers())
              && f.getType() == boolean.class
              && f.getName().toLowerCase(Locale.ROOT).contains("circletosearch")) {
            f.setAccessible(true);
            f.setBoolean(null, true);
            ctsFields.add(f);
          }
        for (Method m : options.getDeclaredMethods())
          if (m.getName().toLowerCase(Locale.ROOT).contains("circletosearch")
              && m.getReturnType() == boolean.class) HookEnv.hook(m, TRUE_WHEN_ON);
        Class<?> featureOption =
            HookEnv.optionalClass(cl, "com.oplusos.systemui.common.feature.FeatureOption");
        if (featureOption != null && !ctsFields.isEmpty()) {
          for (Method m : featureOption.getDeclaredMethods()) {
            if (!m.getName().equals("init") || Modifier.isAbstract(m.getModifiers())) continue;
            HookEnv.hook(
                m,
                chain -> {
                  Object r = chain.proceed();
                  if (HookEnv.on(GoogleSettings.CTS)) {
                    for (Field f : ctsFields) {
                      try {
                        f.setBoolean(null, true);
                      } catch (Throwable ignored) {
                      }
                    }
                  }
                  return r;
                });
          }
        }
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI feature flags", t);
    }

    // 2. ColorOS 17 China visible gesture-bar Circle to Search bridge + domestic business guards.
    VisibleCircleBridge.install(cl, () -> fireWithoutPilfer("visible handle"));
    hookDomesticCircleBusinesses(cl);

    // 3. isEnableOcrScreen: legacy gate for long-pressing the handle.
    try {
      Class<?> utils = HookEnv.firstClass(cl, NAVBAR_UTILS);
      if (utils != null) {
        Set<Method> gates = new LinkedHashSet<>(HookEnv.methods(utils, "isEnableOcrScreen"));
        for (Method m : utils.getDeclaredMethods()) {
          String n = m.getName().toLowerCase(Locale.ROOT);
          if (m.getReturnType() == boolean.class
              && !Modifier.isAbstract(m.getModifiers())
              && (n.contains("circletosearch") || n.contains("enablects"))) gates.add(m);
        }
        for (Method m : gates) HookEnv.hook(m, TRUE_WHEN_ON);
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI long-press gate", t);
    }

    Class<?> handle = HookEnv.firstClass(cl, HANDLE_CONTROLLER);

    // 4. Legacy gesture-handle long-press methods (if present on older builds).
    if (handle != null)
      for (Method m : handle.getDeclaredMethods())
        if (m.getName().equals("onLongClick")
            || m.getName().equals("onLongPress")
            || m.getName().equals("handleLongPress")) HookEnv.hook(m, oemTrigger(m));

    // 5–6. Input monitor, so fallback presses can be pilfered from the app underneath.
    try {
      Class<?> compat = cl.loadClass("com.android.systemui.shared.system.InputMonitorCompat");
      innerMonitorField = HookEnv.field(compat, "mInputMonitor", "inputMonitor");
      forcePilfer = HookEnv.firstMethod(compat, "forcePilferPointers", "pilferPointers");
      pilfer = cl.loadClass("android.view.InputMonitor").getDeclaredMethod("pilferPointers");
      if (handle != null) {
        monitorField = HookEnv.field(handle, "mInputMonitor", "inputMonitor");
        for (Method m : handle.getDeclaredMethods())
          if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == compat)
            HookEnv.hook(
                m,
                chain -> {
                  cachedMonitor = chain.getArg(0);
                  controller = chain.getThisObject();
                  return chain.proceed();
                });
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI input monitor", t);
    }

    installGeneric(cl);
    return true;
  }

  @android.annotation.SuppressLint({"BlockedPrivateApi", "PrivateApi", "DiscouragedPrivateApi"})
  private static void installAttachHook() {
    if (attachHooked) return;
    attachHooked = true;
    try {
      Method attach = Application.class.getDeclaredMethod("attach", Context.class);
      HookEnv.hook(
          attach,
          chain -> {
            Object r = chain.proceed();
            Object arg = chain.getArgs().isEmpty() ? null : chain.getArg(0);
            if (arg instanceof Context && systemUiContext == null) {
              Context c = (Context) arg;
              systemUiContext = c.getApplicationContext() != null ? c.getApplicationContext() : c;
            }
            return r;
          });
    } catch (Throwable t) {
      HookEnv.error("SystemUI Application.attach hook failed", t);
    }
  }

  private static void hookBreenoPowerFeatureOff(ClassLoader cl) {
    Class<?> cls =
        HookEnv.optionalClass(cl, "com.oplusos.systemui.common.feature.ShutdownFeatureOption");
    if (cls == null) return;
    for (Method m : cls.getDeclaredMethods()) {
      if (!m.getName().equals("isBreenoAsVoiceAssistant")
          || Modifier.isAbstract(m.getModifiers())
          || !HookEnv.returnsBoolean(m)) continue;
      HookEnv.hook(
          m,
          chain ->
              (HookEnv.on(GoogleSettings.CORNER_ASSIST) || HookEnv.on(GoogleSettings.POWER_KEY))
                  ? Boolean.FALSE
                  : chain.proceed());
    }
  }

  private static void hookGoogleAssistantAppFeature(ClassLoader cl) {
    try {
      Class<?> provider =
          HookEnv.optionalClass(cl, "com.oplus.coreapp.appfeature.AppFeatureProviderUtils");
      if (provider != null) {
        for (Method m : provider.getDeclaredMethods()) {
          if (!(m.getName().equals("getBoolean") || m.getName().equals("isFeatureSupport"))
              || Modifier.isAbstract(m.getModifiers())
              || m.getReturnType() != boolean.class) continue;
          int strIndex = -1;
          Class<?>[] p = m.getParameterTypes();
          for (int i = 0; i < p.length; i++) {
            if (p[i] == String.class) {
              strIndex = i;
              break;
            }
          }
          if (strIndex < 0) continue;
          final int idx = strIndex;
          HookEnv.hook(
              m,
              chain ->
                  (HookEnv.on(GoogleSettings.CORNER_ASSIST)
                              || HookEnv.on(GoogleSettings.POWER_KEY)
                              || HookEnv.on(GoogleSettings.CTS))
                          && GOOGLE_ASSISTANT_APP_FEATURE.equals(chain.getArg(idx))
                      ? Boolean.TRUE
                      : chain.proceed());
        }
      }
      Class<?> qsOption =
          HookEnv.optionalClass(cl, "com.oplusos.systemui.common.feature.QSFeatureOption");
      if (qsOption != null) {
        Field support = HookEnv.field(qsOption, "isGoogleAssistantSupport");
        if (support != null
            && support.getType() == boolean.class
            && Modifier.isStatic(support.getModifiers())) {
          support.setBoolean(null, true);
          for (Method m : qsOption.getDeclaredMethods()) {
            if (!m.getName().equals("loadAppFeature") || Modifier.isAbstract(m.getModifiers()))
              continue;
            HookEnv.hook(
                m,
                chain -> {
                  Object r = chain.proceed();
                  if (HookEnv.on(GoogleSettings.CORNER_ASSIST)
                      || HookEnv.on(GoogleSettings.POWER_KEY)
                      || HookEnv.on(GoogleSettings.CTS)) {
                    try {
                      support.setBoolean(null, true);
                    } catch (Throwable ignored) {
                    }
                  }
                  return r;
                });
          }
        }
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI Google assistant app feature hooks failed", t);
    }
  }

  private static void hookAssistantTutorialState(ClassLoader cl) {
    try {
      Class<?> observer =
          HookEnv.optionalClass(cl, "com.oplus.systemui.shutdown.observer.AssistSettingObserver");
      if (observer != null) {
        for (Method m : observer.getDeclaredMethods()) {
          if (!m.getName().equals("onChange") || Modifier.isAbstract(m.getModifiers())) continue;
          HookEnv.hook(
              m,
              chain ->
                  (HookEnv.on(GoogleSettings.CORNER_ASSIST) || HookEnv.on(GoogleSettings.POWER_KEY))
                      ? null
                      : chain.proceed());
        }
      }
      Class<?> manager = HookEnv.optionalClass(cl, "com.oplus.systemui.shutdown.AssistManagerImpl");
      if (manager != null) {
        for (Constructor<?> ctor : manager.getDeclaredConstructors()) {
          HookEnv.hook(
              ctor,
              chain -> {
                Object r = chain.proceed();
                if (!(HookEnv.on(GoogleSettings.CORNER_ASSIST)
                    || HookEnv.on(GoogleSettings.POWER_KEY))) return r;
                Context ctx = null;
                if (!chain.getArgs().isEmpty() && chain.getArg(0) instanceof Context) {
                  ctx = (Context) chain.getArg(0);
                }
                if (ctx == null) ctx = appContext();
                if (ctx != null) {
                  try {
                    String stored =
                        Settings.Secure.getString(
                            ctx.getContentResolver(), SECURE_ASSISTANT_TUTORIAL);
                    int quick =
                        Settings.System.getInt(
                            ctx.getContentResolver(), SYSTEM_QUICK_TURN_ON_VOICE, 1);
                    String asst = Settings.Secure.getString(ctx.getContentResolver(), "assistant");
                    if ("0".equals(stored) && quick != 0 && asst != null && !asst.trim().isEmpty()) {
                      Settings.Secure.putInt(
                          ctx.getContentResolver(), SECURE_ASSISTANT_TUTORIAL, 1);
                    }
                  } catch (Throwable ignored) {
                  }
                }
                return r;
              });
        }
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI assistant tutorial state hooks failed", t);
    }
  }

  /**
   * ColorOS 17 native assistant route: scopes {@code FeatureOption.isExpRegion()} to true during
   * enabled {@code AssistManager.startAssist$1(Bundle)} calls so corner-swipe (type 1) and
   * power-key (type 6) invoke the default Google assistant natively, while Circle to Search
   * requests (types 8 / 1000) route directly to {@link SearchTrigger}.
   */
  private static void hookNativeAssistantRoute(ClassLoader cl, Class<?> assistManagerClass) {
    try {
      Field activityManagerField = HookEnv.field(assistManagerClass, "mActivityManager");
      List<Method> targets = new ArrayList<>();
      for (Method m : assistManagerClass.getDeclaredMethods()) {
        if (m.getName().equals("startAssist$1") && !Modifier.isAbstract(m.getModifiers()))
          targets.add(m);
      }
      if (targets.isEmpty()) {
        for (Method m : assistManagerClass.getDeclaredMethods()) {
          if (m.getName().equals("startAssist") && !Modifier.isAbstract(m.getModifiers()))
            targets.add(m);
        }
      }
      for (Method m : targets) {
        HookEnv.hook(
            m,
            chain -> {
              Object firstArg = chain.getArgs().isEmpty() ? null : chain.getArg(0);
              Bundle bundle = firstArg instanceof Bundle ? (Bundle) firstArg : null;
              int type = bundle != null ? bundle.getInt("invocation_type", 0) : 0;
              boolean enabled = isEnabledNativeInvocation(type);
              ArrayDeque<Boolean> frames = nativeAssistantRouteFrames.get();
              if (frames == null) {
                frames = new ArrayDeque<>();
                nativeAssistantRouteFrames.set(frames);
              }
              boolean outerEnabled = Boolean.TRUE.equals(frames.peekLast());
              frames.addLast(enabled || outerEnabled);
              try {
                if (enabled
                    && (type == INVOCATION_TYPE_CIRCLE_TO_SEARCH
                        || type == INVOCATION_TYPE_CIRCLE_TO_SEARCH_ALT)) {
                  if (type == INVOCATION_TYPE_CIRCLE_TO_SEARCH
                      && VisibleCircleBridge.usesDomesticBridge()
                      && VisibleCircleBridge.isGestureNavigation()) {
                    Context ctx = appContext();
                    if (ctx == null || !VisibleCircleBridge.permitsNow(ctx)) return null;
                    fireWithoutPilfer("AssistManager type=8");
                    return null;
                  } else {
                    ActivityManager am = null;
                    if (activityManagerField != null && chain.getThisObject() != null) {
                      Object v = activityManagerField.get(chain.getThisObject());
                      if (v instanceof ActivityManager) am = (ActivityManager) v;
                    }
                    if (am == null || am.getLockTaskModeState() == ActivityManager.LOCK_TASK_MODE_NONE) {
                      fireWithoutPilfer("AssistManager type=" + type);
                      return null;
                    }
                  }
                }
                return chain.proceed();
              } finally {
                frames.pollLast();
                if (frames.isEmpty()) nativeAssistantRouteFrames.remove();
              }
            });
      }

      Class<?> featureClass =
          HookEnv.optionalClass(cl, "com.oplusos.systemui.common.feature.FeatureOption");
      int expHooks = 0;
      if (featureClass != null) {
        for (Method m : featureClass.getDeclaredMethods()) {
          if (!m.getName().equals("isExpRegion")
              || Modifier.isAbstract(m.getModifiers())
              || !HookEnv.returnsBoolean(m)) continue;
          HookEnv.hook(
              m,
              chain -> {
                ArrayDeque<Boolean> frames = nativeAssistantRouteFrames.get();
                if (frames != null && Boolean.TRUE.equals(frames.peekLast())) return Boolean.TRUE;
                return chain.proceed();
              });
          expHooks++;
        }
      }
      HookEnv.info(
          "SystemUI native assistant route hooked (assist=" + targets.size() + " exp=" + expHooks + ")");
    } catch (Throwable t) {
      HookEnv.error("SystemUI native assistant route failed", t);
    }
  }

  private static boolean isEnabledNativeInvocation(int invocationType) {
    switch (invocationType) {
      case INVOCATION_TYPE_CORNER_ASSIST:
        return HookEnv.on(GoogleSettings.CORNER_ASSIST);
      case INVOCATION_TYPE_POWER_BUTTON:
        return HookEnv.on(GoogleSettings.POWER_KEY);
      case INVOCATION_TYPE_CIRCLE_TO_SEARCH:
      case INVOCATION_TYPE_CIRCLE_TO_SEARCH_ALT:
        return HookEnv.on(GoogleSettings.CTS);
      default:
        return false;
    }
  }

  private static void hookDomesticCircleBusinesses(ClassLoader cl) {
    for (String className :
        new String[] {
          "com.oplus.systemui.navigationbar.gesture.otherbusiness.SpeedChassistMainBusiness",
          "com.oplus.systemui.navigationbar.ocrscreen.OplusOcrScreenBusiness"
        }) {
      Class<?> cls = HookEnv.optionalClass(cl, className);
      if (cls == null) continue;
      for (Method m : cls.getDeclaredMethods()) {
        if (!m.getName().equals("onLongPressed") || Modifier.isAbstract(m.getModifiers())) continue;
        String shortName = cls.getSimpleName();
        HookEnv.hook(
            m,
            chain -> {
              if (!HookEnv.on(GoogleSettings.CTS) || !VisibleCircleBridge.isGestureNavigation()) {
                return chain.proceed();
              }
              if (!VisibleCircleBridge.isRegistered()) {
                Context ctx = appContext();
                if (ctx != null) {
                  VisibleCircleBridge.afterRecents(
                      ctx, () -> fireWithoutPilfer("business " + shortName));
                } else {
                  fireWithoutPilfer("business " + shortName);
                }
              }
              return null;
            });
      }
    }
  }

  private static XposedInterface.Hooker oemTrigger(Method m) {
    boolean bool = HookEnv.returnsBoolean(m);
    String label = m.getName();
    return chain -> {
      if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
      if (chain.getThisObject() != null && controller == null) controller = chain.getThisObject();
      Object consumed = bool ? Boolean.TRUE : null;
      long now = System.currentTimeMillis();
      if (now - lastTrigger < 500L) return consumed;
      lastTrigger = now;
      trigger("OEM " + label);
      return consumed;
    };
  }

  private static void trigger(String source) {
    pilferPointers();
    SearchTrigger.schedule("SystemUI: " + source);
  }

  private static void pilferPointers() {
    try {
      Object monitor = cachedMonitor;
      if (monitor == null && monitorField != null) {
        boolean isStatic = Modifier.isStatic(monitorField.getModifiers());
        if (isStatic || controller != null) monitor = monitorField.get(isStatic ? null : controller);
      }
      if (monitor == null) return;
      try {
        if (forcePilfer != null) forcePilfer.invoke(monitor);
      } catch (Throwable ignored) {
      }
      Object inner = innerMonitorField == null ? null : innerMonitorField.get(monitor);
      if (inner != null && pilfer != null) pilfer.invoke(inner);
    } catch (Throwable t) {
      HookEnv.error("pilfer failed", t);
    }
  }

  // ---- Name-independent hooks ----

  @android.annotation.SuppressLint({"SoonBlockedPrivateApi", "PrivateApi"})
  private static void installGeneric(ClassLoader cl) {
    // Any GestureDetector long-press whose listener belongs to the gesture bar (fallback only;
    // skipped while VisibleCircleBridge owns the native OplusNavigationHandle gesture).
    try {
      Class<?> gd = cl.loadClass("android.view.GestureDetector");
      Method dispatch = gd.getDeclaredMethod("dispatchLongPress");
      Field listener = HookEnv.field(gd, "mListener");
      HookEnv.hook(
          dispatch,
          chain -> {
            if (!HookEnv.on(GoogleSettings.CTS)
                || VisibleCircleBridge.isRegistered()
                || listener == null) return chain.proceed();
            Object l = listener.get(chain.getThisObject());
            String name = l == null ? "" : l.getClass().getName();
            if (HANDLE.matcher(name).find() || name.contains("Cui")) {
              fire("GestureDetector " + name);
              return null; // swallow ColorOS's own long-press action
            }
            return chain.proceed();
          });
    } catch (Throwable t) {
      HookEnv.error("GestureDetector hook", t);
    }

    // Any View long-click on the handle (fallback only while VisibleCircleBridge is inactive).
    try {
      for (Method m : HookEnv.methods(View.class, "performLongClick"))
        HookEnv.hook(
            m,
            chain -> {
              if (!HookEnv.on(GoogleSettings.CTS)
                  || VisibleCircleBridge.isRegistered()
                  || !(chain.getThisObject() instanceof View)) return chain.proceed();
              View v = (View) chain.getThisObject();
              String id = "";
              try {
                if (v.getId() != View.NO_ID) id = v.getResources().getResourceEntryName(v.getId());
              } catch (Throwable ignored) {
              }
              boolean isHandle = HANDLE.matcher(id).find();
              for (Class<?> k = v.getClass(); !isHandle && k != null && k != View.class; k = k.getSuperclass())
                isHandle = HANDLE.matcher(k.getName()).find();
              if (!isHandle) return chain.proceed();
              fire("View " + v.getClass().getName());
              return true;
            });
    } catch (Throwable t) {
      HookEnv.error("performLongClick hook", t);
    }

    // ColorOS's own screen-recognition launch, replaced with Circle to Search. Only user-driven
    // ones: starts during SystemUI's first minute are left alone.
    try {
      Class<?> ctx = cl.loadClass("android.app.ContextImpl");
      for (String name :
          new String[] {
            "startActivity", "startActivityAsUser", "startService", "startServiceAsUser",
            "startForegroundService", "startForegroundServiceAsUser"
          })
        for (Method m : HookEnv.methods(ctx, name))
          HookEnv.hook(
              m,
              chain -> {
                if (!HookEnv.on(GoogleSettings.CTS)
                    || System.currentTimeMillis() - installedAt < 60_000L) return chain.proceed();
                Intent intent = null;
                for (Object a : chain.getArgs()) if (a instanceof Intent) intent = (Intent) a;
                if (intent == null || !OCR_INTENT.matcher(describe(intent)).find())
                  return chain.proceed();
                HookEnv.info("replaced ColorOS intent via " + name + ": " + describe(intent));
                fire("intent");
                return null;
              });
    } catch (Throwable t) {
      HookEnv.error("intent hooks", t);
    }
  }

  private static void fire(String source) {
    long now = System.currentTimeMillis();
    if (now - lastTrigger < 800L) return;
    lastTrigger = now;
    trigger(source);
  }

  private static void fireWithoutPilfer(String source) {
    long now = System.currentTimeMillis();
    if (now - lastTrigger < 800L) return;
    lastTrigger = now;
    SearchTrigger.schedule("SystemUI: " + source);
  }

  private static String describe(Intent i) {
    return "action="
        + i.getAction()
        + " pkg="
        + i.getPackage()
        + " cmp="
        + (i.getComponent() == null ? null : i.getComponent().flattenToShortString())
        + " extras="
        + extrasKeys(i);
  }

  private static String extrasKeys(Intent i) {
    try {
      return i.getExtras() == null ? "" : String.join(",", i.getExtras().keySet());
    } catch (Throwable t) {
      return "";
    }
  }
}

// SPDX-License-Identifier: GPL-3.0-only
// Adapted from ColorCTS ColorOSLauncherHooker (MIT, see THIRD_PARTY_LICENSE_COLORCTS.txt) and
// zopulus/coogle AssistantLauncherHooks (GPL-3.0, see THIRD_PARTY_NOTICES.md).
package dev.mokomis.oppopilot.google.hook;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.MotionEvent;
import dev.mokomis.oppopilot.google.GoogleSettings;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;
import java.util.*;

/**
 * System Launcher (quickstep): restore ColorOS 17 corner-swipe assistant availability on
 * {@code TouchInteractionService}, expose {@code CONTEXTUAL_SEARCH}, and (on builds where
 * {@code OplusCuiInputConsumer} isn't R8-obfuscated) route the gesture-bar long-press to Circle to
 * Search. Every hook passes through to ColorOS while its switch is off.
 */
final class LauncherHooks {
  private LauncherHooks() {}

  private static final String[] CUI_CONSUMER = {
    "com.android.quickstep.inputconsumers.OplusCuiInputConsumer",
    "com.oplus.quickstep.inputconsumers.OplusCuiInputConsumer",
    "com.android.quickstep.inputconsumers.oplus.OplusCuiInputConsumer",
  };
  private static final String SECURE_CORNER_ASSIST = "circle_to_search_corner_assist_enable_navi";

  private static volatile boolean installed;
  private static volatile long lastTrigger;
  private static boolean tablet;
  private static Method taskbarContext, stashedHandle, restoreAnimation;
  private static volatile Field detectorField, holdField;

  @android.annotation.SuppressLint("StaticFieldLeak")
  private static volatile Context availabilityContext;

  private static volatile Runnable availabilityCallback;
  private static ContentObserver availabilityObserver;

  private static final XposedInterface.Hooker TRUE_WHEN_ON =
      chain -> HookEnv.on(GoogleSettings.CTS) ? true : chain.proceed();

  static synchronized boolean install(ClassLoader cl) {
    if (installed) return false;
    Class<?> serviceClass =
        HookEnv.optionalClass(cl, "com.android.quickstep.TouchInteractionService");
    Class<?> consumer = firstOptionalClass(cl, CUI_CONSUMER);
    if (serviceClass == null && consumer == null) return false;
    installed = true;

    if (HookEnv.on(GoogleSettings.CTS)) {
      HookEnv.hookContextualSearchFeature(cl, "android.app.ApplicationPackageManager");
    }

    if (HookEnv.on(GoogleSettings.CORNER_ASSIST) && serviceClass != null) {
      installCornerAssistantAvailability(serviceClass);
    }

    if (!HookEnv.on(GoogleSettings.CTS)) return true;

    tablet = HookEnv.optionalClass(cl, "com.android.launcher3.taskbar.TaskbarUtils") != null;

    // 1. Launcher feature flags for Circle to Search (optional; R8-renamed on ColorOS 17.0.1+).
    try {
      Class<?> options =
          firstOptionalClass(
              cl,
              "com.android.common.config.FeatureOption",
              "com.oplus.launcher.common.config.FeatureOption",
              "com.android.launcher.config.FeatureOption");
      if (options != null)
        for (Method m : options.getDeclaredMethods())
          if (m.getName().toLowerCase(Locale.ROOT).contains("circletosearch")
              && m.getReturnType() == boolean.class) HookEnv.hook(m, TRUE_WHEN_ON);
    } catch (Throwable t) {
      HookEnv.error("launcher feature flags", t);
    }

    if (consumer == null) {
      installObfuscatedC17(cl);
      return true;
    }
    Class<?> companion = HookEnv.optionalClass(cl, consumer.getName() + "$Companion");
    List<Class<?>> owners = new ArrayList<>();
    if (companion != null) owners.add(companion);
    owners.add(consumer);

    // 2. CUI (gesture-bar long-press) support checks.
    try {
      for (Class<?> c : owners)
        for (Method m : c.getDeclaredMethods())
          if (m.getName().toLowerCase(Locale.ROOT).startsWith("iscuisupport")
              && m.getReturnType() == boolean.class) HookEnv.hook(m, TRUE_WHEN_ON);
    } catch (Throwable t) {
      HookEnv.error("CUI support hooks", t);
    }

    // 3. ColorOS 16: the consumer's GestureDetector listener. The synthetic name varies by build.
    try {
      List<String> suffixes =
          new ArrayList<>(Arrays.asList("$mGestureDetector$1", "$mGestureListener$1", "$gestureListener$1"));
      for (int i = 1; i <= 12; i++) suffixes.add("$" + i);
      for (String suffix : suffixes) {
        Class<?> c = HookEnv.optionalClass(cl, consumer.getName() + suffix);
        if (c == null) continue;
        Method m;
        try {
          m = c.getDeclaredMethod("onLongPress", MotionEvent.class);
        } catch (NoSuchMethodException e) {
          continue;
        }
        HookEnv.hook(m, LauncherHooks::listenerLongPress);
        break;
      }
    } catch (Throwable t) {
      HookEnv.error("gesture listener hook", t);
    }

    // 3b. ColorOS 17 (China builds): the long-press calls Companion.<start>(int type, Context), which
    //     opens Circle to Search only on export builds and otherwise starts Breeno. Replace it, and
    //     hook the obfuscated callback as a fallback for paths that never reach it.
    try {
      for (Class<?> c : owners)
        for (Method m : c.getDeclaredMethods()) {
          Class<?>[] p = m.getParameterTypes();
          if (m.getReturnType() == void.class
              && p.length == 2
              && p[0] == int.class
              && Context.class.isAssignableFrom(p[1])) {
            HookEnv.hook(
                m,
                chain -> {
                  if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
                  trigger("CUI starter type " + chain.getArg(0));
                  return null;
                });
            HookEnv.deoptimize(m);
          }
        }
      String pkg = consumer.getName().substring(0, consumer.getName().lastIndexOf('.') + 1);
      for (String name : HookEnv.classNames(cl, pkg)) {
        if (name.substring(pkg.length()).contains(".")) continue;
        Class<?> c = HookEnv.optionalClass(cl, name);
        if (c == null) continue;
        boolean holdsConsumer = false;
        for (Field f : c.getDeclaredFields()) holdsConsumer |= f.getType() == consumer;
        if (!holdsConsumer) continue;
        Method m;
        try {
          m = c.getDeclaredMethod("onLongPress", MotionEvent.class);
        } catch (NoSuchMethodException e) {
          continue;
        }
        HookEnv.hook(
            m,
            chain -> {
              if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
              long before = lastTrigger;
              Object result = null;
              try {
                result = chain.proceed();
              } catch (Throwable t) {
                HookEnv.error("ColorOS long-press callback threw", t);
              }
              if (lastTrigger == before) trigger("CUI long-press fallback");
              return result;
            });
        HookEnv.deoptimize(m);
      }
    } catch (Throwable t) {
      HookEnv.error("ColorOS 17 CUI hooks", t);
    }

    // 3c. Hold time: the consumer's gesture detector hard-codes an 800 ms long-press timeout.
    try {
      for (Constructor<?> k : consumer.getDeclaredConstructors())
        HookEnv.hook(
            k,
            chain -> {
              Object r = chain.proceed();
              int hold = HookEnv.setting(GoogleSettings.HOLD);
              if (hold != 0 && HookEnv.on(GoogleSettings.CTS)) setHold(chain.getThisObject(), hold);
              return r;
            });
    } catch (Throwable t) {
      HookEnv.error("hold-time hook", t);
    }

    // 4. Tablet: cache the taskbar context to reset the handle's press animation.
    if (tablet)
      try {
        Class<?> utils = cl.loadClass("com.android.launcher3.taskbar.TaskbarUtils");
        for (Method m : HookEnv.methods(utils, "getTaskbarActivityContext"))
          if (m.getParameterCount() == 0) taskbarContext = m;
      } catch (Throwable t) {
        HookEnv.error("taskbar lookup", t);
      }
    return true;
  }

  /**
   * ColorOS 17.0.1+ (R8-obfuscated OplusLauncher, including tablet Taskbar stashed handle):
   * resolves the renamed {@code FeatureOption} gates, {@code OplusHideNavHandleController$INSTANCE},
   * {@code OplusCuiInputConsumer} companion starter/support check, and long-press listener via
   * {@link LauncherDexScanner}, hooks them, and deoptimizes all callers so ART inlining doesn't
   * bypass the hooks.
   */
  private static void installObfuscatedC17(ClassLoader cl) {
    LauncherDexScanner.Result r = LauncherDexScanner.resolve(cl);
    if (r == null) {
      HookEnv.info("obfuscated launcher CUI targets not found");
      return;
    }
    try {
      // Deoptimize callers first so boot/odex inlining never skips our gate hooks.
      for (Executable caller : r.callers) HookEnv.deoptimize(caller);

      HookEnv.hook(r.circleGate, TRUE_WHEN_ON);
      HookEnv.hook(r.hiddenGate, TRUE_WHEN_ON);
      if (r.geminiGate != null) {
        HookEnv.hook(
            r.geminiGate,
            chain ->
                (HookEnv.on(GoogleSettings.CTS) || HookEnv.on(GoogleSettings.CORNER_ASSIST))
                    ? true
                    : chain.proceed());
      }
      HookEnv.hook(
          r.handleSupport,
          chain -> {
            if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
            try {
              return r.navEligible();
            } catch (Throwable t) {
              HookEnv.error("launcher navEligible check failed", t);
              return false;
            }
          });
      if (r.cuiSupportGate != null) HookEnv.hook(r.cuiSupportGate, TRUE_WHEN_ON);

      // Replace startCircleToSearch(int type, Context) so long-press opens Circle to Search
      // directly (instead of trying to launch disabled Breeno SpeechService).
      HookEnv.hook(
          r.cuiStarter,
          chain -> {
            if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
            trigger("CUI starter type " + chain.getArg(0));
            return null;
          });
      HookEnv.deoptimize(r.cuiStarter);

      if (r.cuiLongPress != null) {
        HookEnv.hook(
            r.cuiLongPress,
            chain -> {
              if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
              long before = lastTrigger;
              Object res = null;
              try {
                res = chain.proceed();
              } catch (Throwable t) {
                HookEnv.error("obfuscated CUI long-press callback threw", t);
              }
              if (lastTrigger == before) trigger("CUI long-press fallback");
              return res;
            });
        HookEnv.deoptimize(r.cuiLongPress);
      }

      if (r.cuiConsumerClass != null) {
        for (Constructor<?> k : r.cuiConsumerClass.getDeclaredConstructors()) {
          HookEnv.hook(
              k,
              chain -> {
                Object res = chain.proceed();
                int hold = HookEnv.setting(GoogleSettings.HOLD);
                if (hold != 0 && HookEnv.on(GoogleSettings.CTS)) setHold(chain.getThisObject(), hold);
                return res;
              });
        }
      }

      HookEnv.info(
          "obfuscated C17 launcher CUI hooks installed (callers="
              + r.callers.size()
              + " support="
              + (r.cuiSupportGate != null)
              + " lp="
              + (r.cuiLongPress != null)
              + " consumer="
              + (r.cuiConsumerClass != null)
              + ")");
    } catch (Throwable t) {
      HookEnv.error("obfuscated C17 launcher CUI hook install failed", t);
    }
  }

  private static Class<?> firstOptionalClass(ClassLoader cl, String... names) {
    for (String n : names) {
      Class<?> c = HookEnv.optionalClass(cl, n);
      if (c != null) return c;
    }
    return null;
  }

  /**
   * Restores ColorOS 17's launcher corner-assistant availability signal on
   * {@code TouchInteractionService} (and its inner / Binder-proxy classes, which remain discoverable
   * through non-static fields even when R8 renames the proxy class).
   */
  private static void installCornerAssistantAvailability(Class<?> serviceClass) {
    try {
      Set<Class<?>> candidates = new LinkedHashSet<>();
      candidates.add(serviceClass);
      candidates.addAll(Arrays.asList(serviceClass.getDeclaredClasses()));
      for (Field f : serviceClass.getDeclaredFields()) {
        if (!Modifier.isStatic(f.getModifiers())) candidates.add(f.getType());
      }
      int hooked = 0;
      for (Class<?> candidate : candidates) {
        for (Method m : candidate.getDeclaredMethods()) {
          if (!m.getName().equals("onAssistantAvailable")
              || m.getReturnType() != void.class
              || Modifier.isStatic(m.getModifiers())
              || Modifier.isAbstract(m.getModifiers())
              || Modifier.isNative(m.getModifiers())) continue;
          Class<?>[] p = m.getParameterTypes();
          if (p.length != 2 || p[0] != boolean.class || p[1] != boolean.class) continue;
          m.setAccessible(true);
          HookEnv.hook(
              m,
              chain -> {
                if (!HookEnv.on(GoogleSettings.CORNER_ASSIST)) return chain.proceed();
                Object receiver = chain.getThisObject();
                if (receiver == null) return chain.proceed();
                Context ctx = availabilityContext;
                if (ctx == null) ctx = findContext(receiver, 0);
                if (ctx == null) ctx = HookEnv.application();
                if (ctx == null) return chain.proceed();
                availabilityContext =
                    ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
                boolean longPressAvailable = Boolean.TRUE.equals(chain.getArg(1));
                boolean cornerAvailable =
                    isCornerSettingEnabled(availabilityContext)
                        && hasDefaultAssistant(availabilityContext);
                observeCornerAvailability(availabilityContext, receiver, m, longPressAvailable);
                return chain.proceed(new Object[] {cornerAvailable, longPressAvailable});
              });
          hooked++;
        }
      }
      HookEnv.info("corner-assistant availability hooks: " + hooked);
    } catch (Throwable t) {
      HookEnv.error("corner-assistant availability hooks failed", t);
    }
  }

  private static synchronized void observeCornerAvailability(
      Context context, Object receiver, Method method, boolean longPressAvailable) {
    availabilityCallback =
        () -> {
          try {
            method.invoke(receiver, false, longPressAvailable);
          } catch (Throwable t) {
            HookEnv.error("refreshing launcher corner-assistant availability failed", t);
          }
        };
    if (availabilityObserver != null) return;
    ContentObserver observer =
        new ContentObserver(new Handler(Looper.getMainLooper())) {
          @Override
          public void onChange(boolean selfChange) {
            Runnable cb = availabilityCallback;
            if (cb != null) cb.run();
          }
        };
    try {
      context
          .getContentResolver()
          .registerContentObserver(
              Settings.Secure.getUriFor(SECURE_CORNER_ASSIST), false, observer);
      availabilityObserver = observer;
    } catch (Throwable t) {
      HookEnv.error("registering corner-assistant observer failed", t);
    }
  }

  private static boolean isCornerSettingEnabled(Context context) {
    try {
      return Settings.Secure.getInt(context.getContentResolver(), SECURE_CORNER_ASSIST, 1) == 1;
    } catch (Throwable ignored) {
      return true;
    }
  }

  private static boolean hasDefaultAssistant(Context context) {
    try {
      String assistant = Settings.Secure.getString(context.getContentResolver(), "assistant");
      if (assistant != null && !assistant.trim().isEmpty()) return true;
      String voice =
          Settings.Secure.getString(context.getContentResolver(), "voice_interaction_service");
      return voice != null && !voice.trim().isEmpty();
    } catch (Throwable ignored) {
      return false;
    }
  }

  private static Context findContext(Object source, int depth) {
    if (source == null || depth > 2) return null;
    if (source instanceof Context) return (Context) source;
    for (Class<?> c = source.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
      for (Field f : c.getDeclaredFields()) {
        try {
          f.setAccessible(true);
          Object v = f.get(source);
          if (v instanceof Context) return (Context) v;
          if ("this$0".equals(f.getName())) {
            Context nested = findContext(v, depth + 1);
            if (nested != null) return nested;
          }
        } catch (Throwable ignored) {
        }
      }
    }
    return null;
  }

  /** Debounced: open Circle to Search after the configured delay. */
  private static boolean trigger(String source) {
    long now = System.currentTimeMillis();
    if (now - lastTrigger < 500L) return false;
    lastTrigger = now;
    SearchTrigger.schedule("launcher: " + source);
    return true;
  }

  private static Object listenerLongPress(XposedInterface.Chain chain) throws Throwable {
    if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
    if (!trigger("gesture listener")) return null;
    Object event = chain.getArg(0);
    // Mark the consumer active so the press doesn't fall through to the app below.
    try {
      Field outer = HookEnv.field(chain.getThisObject().getClass(), "this$0");
      Object consumer = outer == null ? null : outer.get(chain.getThisObject());
      Method setActive = consumer == null ? null : HookEnv.firstMethod(consumer.getClass(), "setActive");
      if (setActive != null && event instanceof MotionEvent)
        HookEnv.invokeFlexible(setActive, consumer, event);
    } catch (Throwable t) {
      HookEnv.error("setActive failed", t);
    }
    if (tablet) resetHandleAnimation();
    return null;
  }

  private static void resetHandleAnimation() {
    try {
      Object context = taskbarContext == null ? null : taskbarContext.invoke(null);
      if (context == null) return;
      if (stashedHandle == null)
        stashedHandle = HookEnv.firstMethod(context.getClass(), "getStashedHandleController");
      Object controller = stashedHandle == null ? null : stashedHandle.invoke(context);
      if (controller == null) return;
      if (restoreAnimation == null)
        restoreAnimation =
            HookEnv.firstMethod(controller.getClass(), "startPressRestoreAnimation", "startRestoreAnimation");
      if (restoreAnimation != null) restoreAnimation.invoke(controller);
    } catch (Throwable t) {
      HookEnv.error("handle animation reset failed", t);
    }
  }

  /** Finds (once) the detector field and its 800 ms int field, then writes the chosen hold time. */
  private static void setHold(Object consumer, int hold) {
    try {
      if (consumer == null) return;
      if (detectorField == null || holdField == null) {
        for (Field f : consumer.getClass().getDeclaredFields()) {
          String type = f.getType().getName();
          if (f.getType().isPrimitive() || type.startsWith("java.") || type.startsWith("android."))
            continue;
          f.setAccessible(true);
          Object detector = f.get(consumer);
          if (detector == null) continue;
          for (Field inner : detector.getClass().getDeclaredFields()) {
            if (inner.getType() != int.class) continue;
            inner.setAccessible(true);
            if (inner.getInt(detector) == GoogleSettings.STOCK_HOLD_MS) {
              detectorField = f;
              holdField = inner;
              HookEnv.info("hold-time field " + detector.getClass().getName() + "." + inner.getName());
              break;
            }
          }
          if (holdField != null) break;
        }
        if (holdField == null) return;
      }
      Object detector = detectorField.get(consumer);
      if (detector != null) holdField.setInt(detector, hold);
    } catch (Throwable t) {
      HookEnv.error("setting hold time failed", t);
    }
  }
}

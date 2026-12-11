// SPDX-License-Identifier: GPL-3.0-only
// Reflection helpers adapted from ColorCTS (MIT, see THIRD_PARTY_LICENSE_COLORCTS.txt).
package dev.mokomis.oppopilot.google.hook;

import android.content.Context;
import android.util.Log;
import dev.mokomis.oppopilot.google.GoogleSettings;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;
import java.util.*;

/**
 * Shared state for the Google hooks in one process: the framework handle, logging, the settings
 * Ember wrote, and reflection helpers that tolerate class and method renames between ColorOS 16
 * and 17.
 */
final class HookEnv {
  private HookEnv() {}

  private static final String TAG = "EmberGoogle";
  private static volatile XposedInterface framework;
  private static volatile Method getProperty;

  static void init(XposedInterface x) {
    framework = x;
  }

  /** Installs a hook that falls back to the original method if the hooker throws. */
  static void hook(Executable target, XposedInterface.Hooker hooker) {
    if (Modifier.isAbstract(target.getModifiers())) return;
    framework
        .hook(target)
        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
        .intercept(hooker);
  }

  static void deoptimize(Executable target) {
    try {
      framework.deoptimize(target);
    } catch (Throwable ignored) {
    }
  }

  /**
   * Logs through Vector with a null tag (Vector keeps it as VectorContext, with the module name in
   * front), so lines survive logcat's short boot buffer; falls back to logcat.
   */
  static void info(String message) {
    log(Log.INFO, message, null);
  }

  static void error(String message, Throwable t) {
    log(Log.ERROR, message, t);
  }

  private static void log(int priority, String message, Throwable t) {
    String line = "Google: " + message;
    try {
      if (t == null) framework.log(priority, null, line);
      else framework.log(priority, null, line, t);
    } catch (Throwable e) {
      Log.println(priority, TAG, t == null ? line : line + "\n" + Log.getStackTraceString(t));
    }
  }

  // ---- Settings ----

  /** The value Ember saved for a key; unset, unreadable or invalid reads as the default. */
  static int setting(String key) {
    String raw = "";
    try {
      Method get = getProperty;
      if (get == null) {
        get = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class);
        getProperty = get;
      }
      raw = (String) get.invoke(null, key, "");
    } catch (Throwable ignored) {
    }
    return GoogleSettings.value(key, raw);
  }

  static boolean on(String key) {
    return setting(key) == 1;
  }

  // ---- Reflection ----

  static Class<?> firstClass(ClassLoader cl, String... names) {
    for (String n : names)
      try {
        return cl.loadClass(n);
      } catch (Throwable ignored) {
      }
    info("none of these classes found: " + String.join(", ", names));
    return null;
  }

  static Class<?> optionalClass(ClassLoader cl, String name) {
    try {
      return cl.loadClass(name);
    } catch (Throwable t) {
      return null;
    }
  }

  /** All methods with this name declared on the class or its superclasses, made accessible. */
  static List<Method> methods(Class<?> cls, String name) {
    List<Method> out = new ArrayList<>();
    for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass())
      for (Method m : c.getDeclaredMethods())
        if (m.getName().equals(name)) {
          m.setAccessible(true);
          out.add(m);
        }
    return out;
  }

  static Method firstMethod(Class<?> cls, String... names) {
    for (String n : names) {
      List<Method> found = methods(cls, n);
      if (!found.isEmpty()) return found.get(0);
    }
    return null;
  }

  static Field field(Class<?> cls, String... names) {
    for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass())
      for (String n : names)
        try {
          Field f = c.getDeclaredField(n);
          f.setAccessible(true);
          return f;
        } catch (Throwable ignored) {
        }
    return null;
  }

  static boolean returnsBoolean(Method m) {
    return m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class;
  }

  /**
   * Invokes a method filling each parameter from the given values by type, and anything left with
   * the type's default (0, false or null). Lets one call cover signature changes between releases.
   */
  static Object invokeFlexible(Method m, Object receiver, Object... byType) throws Exception {
    List<Object> pool = new ArrayList<>(Arrays.asList(byType));
    Class<?>[] types = m.getParameterTypes();
    Object[] args = new Object[types.length];
    for (int i = 0; i < types.length; i++) {
      Class<?> boxed = boxed(types[i]);
      int found = -1;
      for (int j = 0; j < pool.size(); j++)
        if (pool.get(j) != null && boxed.isInstance(pool.get(j))) {
          found = j;
          break;
        }
      args[i] = found >= 0 ? pool.remove(found) : defaultFor(types[i]);
    }
    m.setAccessible(true);
    return m.invoke(receiver, args);
  }

  private static Class<?> boxed(Class<?> t) {
    if (t == int.class) return Integer.class;
    if (t == long.class) return Long.class;
    if (t == boolean.class) return Boolean.class;
    if (t == float.class) return Float.class;
    if (t == double.class) return Double.class;
    return t;
  }

  private static Object defaultFor(Class<?> t) {
    if (t == int.class) return 0;
    if (t == long.class) return 0L;
    if (t == boolean.class) return false;
    if (t == float.class) return 0f;
    if (t == double.class) return 0.0;
    if (t == short.class) return (short) 0;
    if (t == byte.class) return (byte) 0;
    if (t == char.class) return (char) 0;
    return null;
  }

  /** Class names in a loader's dex files that start with a prefix. Names only; nothing loads. */
  @SuppressWarnings("unchecked")
  static List<String> classNames(ClassLoader cl, String prefix) {
    List<String> out = new ArrayList<>();
    try {
      Object pathList = field(Class.forName("dalvik.system.BaseDexClassLoader"), "pathList").get(cl);
      Object[] elements = (Object[]) field(pathList.getClass(), "dexElements").get(pathList);
      for (Object el : elements) {
        Field df = el == null ? null : field(el.getClass(), "dexFile");
        Object dexFile = df == null ? null : df.get(el);
        if (dexFile == null) continue;
        Enumeration<String> entries =
            (Enumeration<String>) dexFile.getClass().getMethod("entries").invoke(dexFile);
        while (entries.hasMoreElements()) {
          String n = entries.nextElement();
          if (n.startsWith(prefix)) out.add(n);
        }
      }
    } catch (Throwable t) {
      error("class scan failed for " + prefix, t);
    }
    return out;
  }

  /** The hooked app's Application, or null this early in startup. */
  static Context application() {
    try {
      return (Context)
          Class.forName("android.app.ActivityThread")
              .getDeclaredMethod("currentApplication")
              .invoke(null);
    } catch (Throwable t) {
      return null;
    }
  }

  /** Exposes Android's contextual-search system feature while Circle to Search is enabled. */
  static void hookContextualSearchFeature(ClassLoader cl, String... classNames) {
    for (String className : classNames) {
      Class<?> cls = optionalClass(cl, className);
      if (cls == null) continue;
      for (Method m : cls.getDeclaredMethods()) {
        if (!m.getName().equals("hasSystemFeature")
            || Modifier.isAbstract(m.getModifiers())
            || m.getParameterCount() < 1
            || m.getParameterTypes()[0] != String.class
            || !returnsBoolean(m)) continue;
        hook(
            m,
            chain ->
                on(GoogleSettings.CTS)
                        && "com.android.feature.CONTEXTUAL_SEARCH".equals(chain.getArg(0))
                    ? Boolean.TRUE
                    : chain.proceed());
      }
    }
  }

  /** Reports Breeno speech feature off while any Ember assistant or gesture feature is enabled. */
  static void hookBreenoFeatureOff(ClassLoader cl) {
    for (String className :
        new String[] {
          "com.oplus.content.OplusFeatureConfigManager",
          "com.android.server.content.OplusFeatureConfigManagerService"
        }) {
      Class<?> cls = optionalClass(cl, className);
      if (cls == null) continue;
      for (Method m : cls.getDeclaredMethods()) {
        if (!(m.getName().equals("hasFeature") || m.getName().equals("hasFeatureMap"))
            || Modifier.isAbstract(m.getModifiers())
            || m.getParameterCount() < 1
            || m.getParameterTypes()[0] != String.class
            || !returnsBoolean(m)) continue;
        hook(
            m,
            chain ->
                (on(GoogleSettings.CTS)
                            || on(GoogleSettings.CORNER_ASSIST)
                            || on(GoogleSettings.POWER_KEY))
                        && "oplus.software.speech_assist_for_breeno".equals(chain.getArg(0))
                    ? Boolean.FALSE
                    : chain.proceed());
      }
    }
  }

  /** system_server's system context. */
  static Context systemContext() {
    try {
      Class<?> at = Class.forName("android.app.ActivityThread");
      Object cur = at.getMethod("currentActivityThread").invoke(null);
      return (Context) at.getMethod("getSystemContext").invoke(cur);
    } catch (Throwable t) {
      return null;
    }
  }
}

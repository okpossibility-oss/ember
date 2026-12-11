// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import java.util.Locale;

/**
 * Lightweight bilingual localization (English / Simplified Chinese) with zero Android dependencies
 * so core and headless JVM tests stay decoupled from Android resources.
 */
public final class I18n {
  public static final String MODE_SYSTEM = "";
  public static final String MODE_ZH = "zh";
  public static final String MODE_EN = "en";

  private static volatile String mode = MODE_SYSTEM;

  private I18n() {}

  public static void setMode(String value) {
    if (MODE_ZH.equals(value) || MODE_EN.equals(value)) mode = value;
    else mode = MODE_SYSTEM;
  }

  public static String mode() {
    return mode;
  }

  public static boolean zh() {
    String m = mode;
    if (MODE_ZH.equals(m)) return true;
    if (MODE_EN.equals(m)) return false;
    Locale locale = Locale.getDefault();
    return locale != null && "zh".equalsIgnoreCase(locale.getLanguage());
  }

  public static String t(String en, String zh) {
    return zh() ? zh : en;
  }

  /** Translates short status tokens returned by backend repositories. */
  public static String statusToken(String raw) {
    if (raw == null || !zh()) return raw == null ? "" : raw;
    switch (raw) {
      case "Connected":
        return "已连接";
      case "Disconnected":
        return "未连接";
      case "Unknown":
        return "未知";
      case "enabled":
        return "已启用";
      case "disabled":
        return "已禁用";
      case "absent":
        return "未安装";
      default:
        return raw;
    }
  }

  /**
   * Translates known dynamic diagnostic messages produced by repositories (whose English output is
   * asserted by JVM unit tests) when rendering in Chinese.
   */
  public static String translateDynamic(String text) {
    if (text == null || text.isEmpty() || !zh()) return text == null ? "" : text;
    if (text.equals("Stock policy")) return "正在使用系统原厂音频策略";
    if (text.equals("Online override loaded; other selections are preserved"))
      return "已加载覆写音频策略，其他应用的原有条目已保留";
    if (text.equals("Ember's hook loaded since the last soft reboot."))
      return "自上次软重启以来，Ember 钩子已成功加载。";
    if (text.equals(
        "Ember's hook is loaded, but OPD2515 Refresh Manager is also turned on in Vector. Turn it"
            + " off and soft reboot."))
      return "Ember 钩子已加载，但 Vector 中仍同时启用了 OPD2515 Refresh Manager，请将其关闭并软重启。";
    if (text.equals(
        "Ember's hook loaded but couldn't attach. This firmware may not be supported."))
      return "Ember 钩子已加载但未能成功挂接，当前固件版本可能不受支持。";
    if (text.equals(
        "Couldn't ask Vector, and there's no sign of Ember's hook in the recent system log. Turn"
            + " it on in Vector and soft reboot."))
      return "无法查询 Vector，且最近系统日志中未发现 Ember 钩子记录。请在 Vector 中启用 Ember 并软重启。";
    if (text.equals("Vector doesn't list Ember as a module. Soft reboot, then check."))
      return "Vector 模块列表中尚未出现 Ember，请软重启后再检查。";
    if (text.equals("Ember is turned off in Vector.")) return "Ember 在 Vector 中处于关闭状态。";
    if (text.equals("Ember is off in Vector.")) return "Ember 在 Vector 中未开启。";
    if (text.equals(
        "OPD2515 Refresh Manager is also turned on in Vector. Turn it off and soft reboot."))
      return "Vector 中同时启用了 OPD2515 Refresh Manager，请将其关闭并软重启。";
    if (text.equals("Couldn't read Ember's scope from Vector."))
      return "无法从 Vector 读取 Ember 的作用域配置。";
    if (text.equals("Ember is on in Vector, but System Framework isn't ticked in its scope."))
      return "Ember 已在 Vector 中开启，但尚未勾选「系统框架 (System Framework)」作用域。";
    if (text.equals("Vector loaded Ember into the system framework at this boot."))
      return "本次开机中 Vector 已将 Ember 加载到系统框架。";
    if (text.equals(
        "Ember is on in Vector for System Framework but hasn't loaded since the last soft reboot."
            + " Soft reboot to load it."))
      return "Ember 已在 Vector 中勾选系统框架，但自上次软重启以来尚未加载，请执行软重启以生效。";
    if (text.equals(
        "ColorCTS is also enabled in Vector. Turn it off there and do a soft reboot so only Ember"
            + " hooks these apps."))
      return "Vector 中同时启用了 ColorCTS，请先在 Vector 中关闭它并软重启，确保仅由 Ember 接管。";
    if (text.equals("Couldn't ask Vector, and the hooks haven't logged this boot."))
      return "无法查询 Vector，且本次开机尚未检测到钩子日志。";
    if (text.equals("Hooks loaded since the last soft reboot."))
      return "自上次软重启以来，Google 集成钩子已加载。";
    if (text.equals("Ember's scope is set, but the hooks haven't loaded yet. Do a soft reboot."))
      return "Ember 作用域已配置完成，但钩子尚未加载，请执行一次软重启。";
    if (text.startsWith("Ready in: "))
      return "已就绪进程：" + text.substring("Ready in: ".length());
    if (text.startsWith("Tick these in Ember's scope in Vector, then do a soft reboot: "))
      return "请在 Vector 中为 Ember 勾选以下作用域并软重启："
          + text.substring("Tick these in Ember's scope in Vector, then do a soft reboot: ".length());
    return text;
  }
}

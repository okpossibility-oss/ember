// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import android.widget.LinearLayout;

/**
 * KernelSU soft reboot: restarts Android's userspace (zygote, system_server and apps) without
 * restarting the kernel, so Vector's hooks load again while a temporary (non-persistent) root
 * stays in place. Ember never starts a full reboot: on a temporary root that would lose root
 * until it's obtained again. Soft reboots are only ever started by the user, after a
 * confirmation; settings that need one call {@link FeatureHost#softRebootPending}.
 */
public final class SoftReboot {
  private SoftReboot() {}

  /** Where to do it by hand when Ember can't. */
  public static final String MANUAL =
      "Open KernelSU and choose Reboot → Soft reboot. Don't use a full reboot: with a temporary"
          + " root it would lose root.";

  public static String manual() {
    return I18n.t(
        MANUAL,
        "请打开 KernelSU 并选择「重启 → 软重启」。临时 Root 环境下请勿执行完整重启，否则会丢失 Root。");
  }

  /** The command Ember runs; see {@link Shell#softReboot(String)}. */
  public static String script() {
    return Shell.softReboot(manual());
  }

  /** Asks first, then starts a soft reboot. {@code why} says what it will apply, or null. */
  public static void offer(FeatureHost host, String why) {
    host.confirm(
        I18n.t("Soft reboot now?", "立即执行软重启？"),
        (why == null || why.isEmpty() ? "" : why + "\n\n")
            + I18n.t(
                "Android's apps and system services restart through KernelSU; the kernel and root"
                    + " stay. Unsaved work in open apps is lost. This is not a full reboot.",
                "将通过 KernelSU 仅重启 Android 应用与系统服务，内核和 Root 会保持不变。已打开应用中未保存的内容将会丢失。这不是完整重启。"),
        I18n.t("Soft reboot", "软重启"),
        () ->
            host.task(
                I18n.t("Starting soft reboot", "正在执行软重启"),
                () -> host.root().run(script(), 20),
                r -> host.message(I18n.t("Soft reboot starting…", "正在软重启…"))));
  }

  /** Adds a confirmed "Soft reboot…" button to an actions row. */
  public static void button(LinearLayout actions, FeatureHost host, String why) {
    Views.button(actions, I18n.t("Soft reboot…", "软重启…"), () -> offer(host, why));
  }
}

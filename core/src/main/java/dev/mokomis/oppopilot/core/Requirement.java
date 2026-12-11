// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import android.content.Context;

/**
 * Something that must be in place before a fix can work, with a read-only check and plain
 * directions for when it is missing. Shown on the first-start setup checklist.
 */
public final class Requirement {
  /** Must not change the device. Runs off the UI thread. */
  public interface Check {
    CheckResult run(Context context, RootExecutor root) throws Exception;
  }

  /** Helps the user carry out the directions, e.g. by bringing up another app's screen. */
  public interface Action {
    void run(Context context, RootExecutor root) throws Exception;
  }

  /**
   * Directions, one step per line; the checklist numbers them when there is more than one.
   * {@code actionLabel}/{@code action} add an optional button beside the download and open ones.
   */
  public final String key, title, why, howTo, linkLabel, link, openPackage, actionLabel;

  /** Required for Ember to work at all; otherwise only for the feature that declares it. */
  public final boolean required;

  public final Check check;
  public final Action action;

  public Requirement(
      String key,
      boolean required,
      String title,
      String why,
      String howTo,
      String linkLabel,
      String link,
      String openPackage,
      Check check) {
    this(key, required, title, why, howTo, linkLabel, link, openPackage, null, null, check);
  }

  public Requirement(
      String key,
      boolean required,
      String title,
      String why,
      String howTo,
      String linkLabel,
      String link,
      String openPackage,
      String actionLabel,
      Action action,
      Check check) {
    this.key = key;
    this.required = required;
    this.title = title;
    this.why = why;
    this.howTo = howTo;
    this.linkLabel = linkLabel;
    this.link = link;
    this.openPackage = openPackage;
    this.actionLabel = actionLabel;
    this.action = action;
    this.check = check;
  }

  /** Runs the check, turning a failure into an undecided result rather than an error. */
  public CheckResult evaluate(Context context, RootExecutor root) {
    try {
      return check.run(context, root);
    } catch (Exception e) {
      return CheckResult.unknown(
          I18n.t("Couldn't check: ", "检查失败：")
              + (e.getMessage() == null ? e.toString() : e.getMessage()));
    }
  }

  /** Checks for a KernelSU module that is installed and not disabled or pending removal. */
  public static CheckResult module(RootExecutor root, String id, String name) throws Exception {
    if (!id.matches("[A-Za-z0-9_.-]+")) throw new IllegalArgumentException("Invalid module id");
    String out;
    try {
      out =
          root.run(
              Shell.guard()
                  + "M=/data/adb/modules/"
                  + id
                  + "\nif [ ! -d \"$M\" ]; then echo absent; elif [ -f \"$M/remove\" ]; then echo"
                  + " removing; elif [ -f \"$M/disable\" ]; then echo disabled; else echo"
                  + " enabled; fi\n");
    } catch (Exception e) {
      return CheckResult.unknown(
          I18n.t("Can't check until Ember has root access.", "需先授予 Ember Root 权限后才能检查。"));
    }
    switch (out.trim()) {
      case "enabled":
        return CheckResult.met(
            I18n.t(name + " is installed and enabled.", name + " 已安装并启用。"));
      case "disabled":
        return CheckResult.missing(
            I18n.t(
                name + " is installed but turned off in KernelSU → Modules.",
                name + " 已安装，但在 KernelSU → 模块中处于关闭状态。"));
      case "removing":
        return CheckResult.missing(
            I18n.t(
                name + " is marked for removal at the next reboot.",
                name + " 已被标记为下次重启时卸载。"));
      default:
        return CheckResult.missing(I18n.t(name + " isn't installed.", name + " 尚未安装。"));
    }
  }
}

// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

/** Feature-owned state and action; the dashboard only renders and confirms it. */
public final class DashboardControl {
  public interface Change {
    String set(boolean enabled) throws Exception;
  }

  public final String title, detail, status, destination, onMessage, offMessage;
  public final Boolean enabled;
  public final Change change;

  /** The problem this control addresses, shown on its card; null for plain settings. */
  public final Fix fix;

  public DashboardControl(
      String title,
      String detail,
      String status,
      Boolean enabled,
      String destination,
      String onMessage,
      String offMessage,
      Change change) {
    this(title, detail, status, enabled, destination, onMessage, offMessage, change, null);
  }

  private DashboardControl(
      String title,
      String detail,
      String status,
      Boolean enabled,
      String destination,
      String onMessage,
      String offMessage,
      Change change,
      Fix fix) {
    this.title = title;
    this.detail = detail;
    this.status = status;
    this.enabled = enabled;
    this.destination = destination;
    this.onMessage = onMessage;
    this.offMessage = offMessage;
    this.change = change;
    this.fix = fix;
  }

  /** The same control, explained by the given fix. */
  public DashboardControl fixes(Fix fix) {
    return new DashboardControl(
        title, detail, status, enabled, destination, onMessage, offMessage, change, fix);
  }

  public static DashboardControl link(String title, String detail, String destination) {
    return new DashboardControl(
        title, detail, I18n.t("Per-app settings", "按应用单独设置"), null, destination, "", "", null);
  }
}

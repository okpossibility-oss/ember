// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.tools;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/** Optional developer behavior is isolated from normal device tuning and defaults to no change. */
public final class DeveloperFeature implements Feature {
  static final Fix WIRELESS_DEBUG =
      new Fix(
          "developer.adb",
          "Wireless debugging that survives reboots",
          "Android switches wireless debugging off at every boot, so a paired computer can't"
              + " reconnect until you turn it on again by hand.",
          "Wireless debugging (ADB over Wi-Fi) is reset to off whenever the tablet restarts, and"
              + " again when Wi-Fi is reset. Each time, you have to open Developer options and turn"
              + " it back on before a computer you've already paired can connect.",
          "An optional startup helper waits until Wi-Fi is connected after a reboot (in practice,"
              + " after the first unlock) and turns the same Wireless debugging switch back on,"
              + " checking that it stays on. Optionally, Ember's Wi-Fi helper also turns it"
              + " back on after it reloads the driver.",
          "Android's own rules still apply: it only works on Wi-Fi networks you've approved for"
              + " debugging, and only for computers that are already paired. Nothing is paired or"
              + " switched on right now. Behavior at boot hasn't been re-verified since the last"
              + " helper change.")
          .zh(
              "重启后保持无线调试",
              "Android 每次开机都会自动关闭无线调试，导致已配对电脑无法直接重连。",
              "每次平板重启或 Wi-Fi 重置后，系统都会将无线调试（ADB over Wi-Fi）重置为关闭，需要手动进开发者选项重新开启。",
              "可选的开机脚本会在重启连上 Wi-Fi（首次解锁）后自动重新打开无线调试开关；也可让 Ember 的 Wi-Fi 助手在重载驱动后顺手恢复。",
              "仍严格遵循 Android 原生安全规则：仅对已信任的 Wi-Fi 网络和已配对的电脑有效，不会擅自配对任何设备。");

  public String id() {
    return "developer";
  }

  public String title() {
    return I18n.t("Developer", "开发者");
  }

  public String description() {
    return I18n.t(
        "Optional. Keep wireless debugging available after reboots.",
        "可选项：重启或 Wi-Fi 重载后自动恢复无线调试。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_tools;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(WIRELESS_DEBUG);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    return DeveloperDashboard.read(c, h);
  }

  public View createPage(Context c, FeatureHost host) {
    LinearLayout l = Views.page(c);
    DeveloperRepository repo = new DeveloperRepository(new AndroidAssets(c), host.root());
    LinearLayout state = new LinearLayout(c);
    state.setOrientation(LinearLayout.VERTICAL);
    Runnable[] read = new Runnable[1];
    read[0] =
        () ->
            host.task(
                I18n.t("Checking wireless debugging", "正在检查无线调试状态"),
                () -> DeveloperDashboard.read(c, host),
                controls -> render(state, controls, repo, host, read[0]));
    Views.header(l, title(), description(), read[0]);
    LinearLayout card = Views.fixCard(l, WIRELESS_DEBUG);
    card.addView(state);

    LinearLayout details = Views.card(l);
    LinearLayout more =
        Views.disclosure(details, I18n.t("Technical details", "技术详情"), "developer.details", false);
    TextView output = Views.output(more, I18n.t("Not read yet.", "尚未读取。"));
    Views.button(
        Views.actions(more),
        I18n.t("Read details", "读取详情"),
        () -> host.task(I18n.t("Reading helper status", "正在读取助手状态"), repo::inspect, output::setText));
    read[0].run();
    return Views.scroll(l);
  }

  private static void render(
      LinearLayout state,
      List<DashboardControl> controls,
      DeveloperRepository repo,
      FeatureHost h,
      Runnable refresh) {
    state.removeAllViews();
    boolean boot = Boolean.TRUE.equals(controls.get(0).enabled);
    boolean reset = Boolean.TRUE.equals(controls.get(1).enabled);

    Views.heading(state, I18n.t("After a reboot", "重启后自动恢复"));
    Views.statusRow(
        state,
        I18n.t("Turn wireless debugging back on", "自动打开无线调试"),
        boot,
        boot ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"));
    Views.button(
        Views.actions(state),
        boot ? I18n.t("Turn off…", "关闭…") : I18n.t("Turn on…", "开启…"),
        () ->
            h.confirm(
                boot
                    ? I18n.t("Stop restoring debugging at boot?", "关闭开机自动恢复无线调试？")
                    : I18n.t("Restore debugging after reboots?", "开启开机自动恢复无线调试？"),
                boot
                    ? I18n.t(
                        "The startup helper is backed up and removed, and any copy waiting for"
                            + " Wi-Fi is stopped. The current Wireless debugging switch stays as"
                            + " it is.",
                        "将备份并移除开机脚本，当前无线调试开关状态不变。")
                    : I18n.t(
                        "Any older helper is backed up and Ember's helper is installed. It turns"
                            + " wireless debugging on after Wi-Fi connects on future boots. The"
                            + " current switch isn't changed now.",
                        "将安装 Ember 开机脚本，后续每次开机连上 Wi-Fi 后自动打开无线调试。当前开关不会立即变动。"),
                boot ? I18n.t("Turn off", "关闭") : I18n.t("Turn on", "开启"),
                () ->
                    h.task(
                        boot
                            ? I18n.t("Removing debugging helper", "正在移除无线调试脚本")
                            : I18n.t("Installing debugging helper", "正在安装无线调试脚本"),
                        () -> repo.configure(!boot),
                        r -> refresh.run())));

    Views.divider(state);
    Views.heading(state, I18n.t("After the Wi-Fi driver reloads", "Wi-Fi 驱动重载后恢复"));
    Views.statusRow(
        state,
        I18n.t("Turn wireless debugging back on", "自动打开无线调试"),
        reset,
        reset ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"));
    Views.caption(
        state,
        I18n.t(
            "Needs the custom Wi-Fi driver from the Wi-Fi page.", "需要先在「Wi-Fi」页安装自定义驱动。"));
    Views.button(
        Views.actions(state),
        reset ? I18n.t("Turn off…", "关闭…") : I18n.t("Turn on…", "开启…"),
        () ->
            h.confirm(
                reset
                    ? I18n.t(
                        "Stop restoring debugging after Wi-Fi reloads?", "关闭 Wi-Fi 重载后自动恢复无线调试？")
                    : I18n.t(
                        "Restore debugging after Wi-Fi reloads?", "开启 Wi-Fi 重载后自动恢复无线调试？"),
                reset
                    ? I18n.t(
                        "The Wi-Fi helper stops turning wireless debugging back on.",
                        "Wi-Fi 助手将不再自动打开无线调试。")
                    : I18n.t(
                        "The Wi-Fi helper turns wireless debugging back on after it reloads the"
                            + " driver. Android's approved-network rules still apply.",
                        "Wi-Fi 助手在重载驱动后自动打开无线调试，仍遵循 Android 信任网络规则。"),
                reset ? I18n.t("Turn off", "关闭") : I18n.t("Turn on", "开启"),
                () ->
                    h.task(
                        I18n.t("Saving Wi-Fi debugging choice", "正在保存无线调试设置"),
                        () -> repo.keepAfterReset(!reset),
                        r -> refresh.run())));
  }
}

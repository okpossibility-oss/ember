// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class DisplayFeature implements Feature {
  public static final Fix REFRESH =
      new Fix(
          "display.refresh",
          "Per-app refresh rate",
          "ColorOS picks each app's refresh rate itself, and there's no setting to choose it per"
              + " app.",
          "The panel can run at 60, 120 or 144 Hz, but ColorOS's display service decides the rate"
              + " for each app on its own. Games and streaming apps can end up at a lower rate"
              + " than the panel supports, or switch rates unexpectedly, and ColorOS has no"
              + " per-app control.",
          "A small hook loaded into Android's system framework (through Vector) reads the rate you"
              + " pick for each app and requests that display mode while the app is in the"
              + " foreground. Choices are stored in the same system properties the older Refresh"
              + " Manager used, so existing choices carry over.",
          "Needs Zygisk Next and Vector, with Ember enabled for System Framework, and a KernelSU"
              + " soft reboot. Never enable the old Refresh Manager hook at the same time. This sets the"
              + " screen's refresh rate, not the frame rate the app renders.")
          .zh(
              "分应用刷新率",
              "ColorOS 自行决定各应用刷新率，系统未提供按应用锁定 144 Hz 的入口。",
              "屏幕支持 60、120 与 144 Hz，但 ColorOS 显示服务会自动给应用分配刷新率。游戏和串流应用常被限制在较低刷新率或频繁跳档，且系统没有分应用控制开关。",
              "通过 Vector 注入系统框架的小型钩子读取你为各应用设定的档位，在应用处于前台时自动请求对应显示模式。配置沿用旧版 Refresh Manager 的系统属性，原有设置可直接继承。",
              "需安装 Zygisk Next 与 Vector，并在 Vector 中为 Ember 勾选「系统框架」后执行软重启。切勿与旧版 Refresh Manager 同时启用。此处设置的是屏幕刷新率，而非应用渲染帧率。");

  public String id() {
    return "display";
  }

  public String title() {
    return I18n.t("Display", "显示");
  }

  public String description() {
    return I18n.t("Choose the screen refresh rate for each app.", "为每个应用单独设定屏幕刷新率与动画速度。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_display;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(REFRESH);
  }

  public List<Requirement> requirements() {
    return Arrays.asList(
        new Requirement(
            "display.zygisknext",
            false,
            "Zygisk Next",
            I18n.t(
                "Lets modules such as Vector load code into Android's system processes. KernelSU"
                    + " doesn't include this itself.",
                "允许 Vector 等模块注入 Android 系统进程（KernelSU 本体不包含 Zygisk）。"),
            I18n.t(
                "Tap Download Zygisk Next and save the zip.\n"
                    + "Tap Open KernelSU, go to Modules → Install from storage and pick the zip.\n"
                    + "Soft reboot when KernelSU asks, then open Ember again.",
                "点击「下载 Zygisk Next」保存安装包。\n打开 KernelSU → 模块 → 从本地安装并选择压缩包。\n按提示软重启后重新打开 Ember。"),
            I18n.t("Download Zygisk Next", "下载 Zygisk Next"),
            "https://github.com/Dr-TSNG/ZygiskNext/releases",
            "me.weishu.kernelsu",
            (c, root) -> Requirement.module(root, "zygisksu", "Zygisk Next")),
        new Requirement(
            "display.vector",
            false,
            "Vector",
            I18n.t(
                "The Xposed framework that loads Ember's per-app refresh rate hook into the system"
                    + " framework. Formerly called LSPosed.",
                "用于向系统框架加载 Ember 刷新率与 Google 钩子的 Xposed 框架（LSPosed 继任者）。"),
            I18n.t(
                "Tap Download Vector and save the release zip.\n"
                    + "Tap Open KernelSU, go to Modules → Install from storage and pick the zip.\n"
                    + "Soft reboot, then open Ember again. Vector has no app icon: its settings"
                    + " open from the Vector notification it shows after the soft reboot.",
                "点击「下载 Vector」保存发布包。\n打开 KernelSU → 模块 → 从本地安装并选择压缩包。\n软重启后重新打开 Ember。Vector 无桌面图标，可从通知栏的 Vector 通知进入设置。"),
            I18n.t("Download Vector", "下载 Vector"),
            "https://github.com/JingMatrix/Vector/releases",
            "me.weishu.kernelsu",
            (c, root) -> Requirement.module(root, "zygisk_vector", "Vector")),
        new Requirement(
            "display.hook",
            false,
            I18n.t("Ember turned on in Vector", "已在 Vector 中启用 Ember"),
            I18n.t(
                "Vector only loads modules you turn on, and only into the processes you choose.",
                "Vector 仅会向你勾选的作用域进程加载已启用的模块。"),
            I18n.t(
                "Tap Show Vector's notification, then tap the Vector notification to open its"
                    + " settings. If there isn't one, soft reboot once after installing Vector.\n"
                    + "Go to Modules → Ember, turn it on and tick System Framework (and System UI,"
                    + " System Launcher and Google if you use Google Integrations).\n"
                    + "If OPD2515 Refresh Manager is listed there, turn it off.\n"
                    + "Do a soft reboot (Ember's side bar, or KernelSU → Reboot → Soft reboot),"
                    + " then open Ember again.",
                "点击「展开 Vector 通知」并点按通知进入 Vector 设置（若无通知请先软重启一次）。\n进入 模块 → Ember，打开开关并勾选「系统框架」（使用 Google 集成还需勾选系统界面、系统桌面与 Google）。\n如安装了旧版 OPD2515 Refresh Manager，请将其关闭。\n执行一次软重启，再回到 Ember。"),
            null,
            null,
            null,
            I18n.t("Show Vector's notification", "展开 Vector 通知"),
            // Vector has no launcher icon; its settings only open from its notification.
            (c, root) -> root.run(Shell.guard() + "cmd statusbar expand-notifications\n"),
            (c, root) -> new DisplayRepository(root).hookStatus()));
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) {
    return Collections.singletonList(
        DashboardControl.link(
                I18n.t("Per-app refresh rate", "分应用刷新率"),
                I18n.t("Adaptive, 60, 120 or 144 Hz, chosen per app.", "按应用单独选择自适应、60、120 或 144 Hz。"),
                "apps")
            .fixes(REFRESH));
  }

  private static void renderAnimation(
      LinearLayout box, Map<String, String> scales, DisplayRepository repo, FeatureHost h, Runnable reload) {
    box.removeAllViews();
    Set<String> distinct = new HashSet<>();
    for (String v : scales.values()) distinct.add(String.valueOf(Float.parseFloat(v)));
    String current = distinct.size() == 1 ? scales.values().iterator().next() : null;
    Views.statusRow(
        box,
        I18n.t("Current scale", "当前动画缩放"),
        null,
        current == null
            ? I18n.t("Mixed: ", "混合：") + String.join(" / ", scales.values())
            : current + "×");
    LinearLayout row = Views.actions(box);
    for (String scale : DisplayRepository.ANIMATION_SCALES) {
      boolean on = current != null && Float.parseFloat(current) == Float.parseFloat(scale);
      String label = scale.equals("0") ? I18n.t("Off", "关闭") : scale + "×";
      Runnable pick =
          () ->
              h.task(
                  I18n.t("Setting animation speed", "正在设置动画速度"),
                  () -> repo.setAnimationScale(scale),
                  r -> {
                    h.message(r);
                    reload.run();
                  });
      if (on) Views.primaryButton(row, "✓ " + label, pick);
      else Views.button(row, label, pick);
    }
    Views.caption(
        box,
        I18n.t(
            "At 0.25× or lower the Circle to Search hold animation finishes early; set Hold time on"
                + " Google Integrations to match.",
            "缩放为 0.25× 及以下时，圈定即搜长按动画会提前结束；可在「Google 集成」页相应调整长按时长。"));
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    DisplayRepository repo = new DisplayRepository(h.root());
    TextView[] status = new TextView[1];
    Runnable read =
        () ->
            h.task(
                I18n.t("Reading display state", "正在读取显示状态"),
                repo::inspect,
                out -> status[0].setText(out.trim()));
    Views.header(l, title(), description(), read);
    LinearLayout card = Views.fixCard(l, REFRESH);
    Views.primaryButton(
        Views.actions(card), I18n.t("Choose apps", "选择应用"), () -> h.openFeature("apps"));

    LinearLayout setup = Views.card(l);
    Views.title(setup, I18n.t("One-time setup", "首次配置步骤"));
    Views.body(
        setup,
        I18n.t(
            "1.  In Vector, turn off OPD2515 Refresh Manager if it's installed.\n"
                + "2.  Turn on Ember with System Framework in its scope (Google Integrations adds"
                + " more).\n"
                + "3.  Soft reboot when convenient, then open an app you've set and check its"
                + " rate.",
            "1.  若安装了旧版 OPD2515 Refresh Manager，请先在 Vector 中将其关闭。\n"
                + "2.  在 Vector 中启用 Ember 并勾选「系统框架」（使用 Google 集成时需一并勾选对应作用域）。\n"
                + "3.  执行一次软重启，然后打开已设置的应用验证刷新率。"));
    Views.callout(
        setup,
        Views.Tone.WARNING,
        null,
        I18n.t(
            "Never run both refresh hooks together. Ember doesn't change Vector's settings or"
                + " reboot for you; soft reboot from the side bar when you're ready.",
            "切勿同时运行两个刷新率钩子。Ember 不会自动为你重启，准备就绪后请点击侧边栏的「软重启」。"));

    LinearLayout anim = Views.card(l);
    Views.title(anim, I18n.t("Animation speed", "系统动画速度"));
    Views.body(
        anim,
        I18n.t(
            "Android's window, transition and animator scales (also in Developer options). Lower is"
                + " snappier. Applies straight away, no soft reboot. ColorOS can reset them when"
                + " some display or performance settings change; check here if animations slow down"
                + " again.",
            "同时调整窗口、过渡与程序动画时长缩放（与开发者选项同步）。数值越小越跟手，立即生效无需重启。若修改显示或性能模式后被 ColorOS 重置，可回到这里重新设置。"));
    LinearLayout animState = new LinearLayout(c);
    animState.setOrientation(LinearLayout.VERTICAL);
    anim.addView(animState);
    Runnable[] readAnim = new Runnable[1];
    readAnim[0] =
        () ->
            h.task(
                I18n.t("Reading animation speed", "正在读取动画速度"),
                repo::animationScales,
                scales -> renderAnimation(animState, scales, repo, h, readAnim[0]));
    readAnim[0].run();

    LinearLayout state = Views.card(l);
    Views.title(state, I18n.t("What's running now", "当前运行状态"));
    Views.body(
        state,
        I18n.t(
            "Installed modules and the display's current mode. A module being present doesn't prove"
                + " the hook loaded; compare the active rate with an app you've set.",
            "列出已安装模块与屏幕当前显示模式。模块存在不代表钩子一定生效，请切入目标应用核对实际刷新率。"));
    status[0] = Views.output(state, I18n.t("Not read yet.", "尚未读取。"));
    read.run();
    return Views.scroll(l);
  }
}

// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.gpu;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class GpuFeature implements Feature {
  static final Fix FLOOR =
      new Fix(
          "gpu.floor",
          "GPU clock floor",
          "Between frames the GPU slows down and powers off, so each new frame starts on a cold"
              + " GPU.",
          "To save power, the Adreno GPU lowers its clock when it's lightly loaded and fully"
              + " powers down between frames (inter-frame power collapse, IFPC). Every frame then"
              + " starts by waking it and ramping the clock back up. For work that has to finish"
              + " on a tight, regular schedule, such as decoding a game stream at 144 Hz, that"
              + " ramp-up can add uneven frame times.",
          "Sets a minimum GPU clock (1025, 1150 or 1225 MHz) and turns IFPC off, so the GPU stays"
              + " awake and already fast when the next frame arrives. Every write is read back and"
              + " rolled back if it doesn't match, and the original values are saved. Manual"
              + " settings reset at reboot unless you choose to apply them at startup.",
          "Increases heat and battery use in every app, not just games. It doesn't raise the"
              + " maximum clock or help video decoding hardware, and the firmware's thermal"
              + " protection stays active. No latency improvement has been measured on this"
              + " tablet yet, so treat it as an experiment.")
          .zh(
              "GPU 最低频率下限",
              "GPU 在帧间会自动降频甚至断电，导致每一新帧都在冷启动状态拉频。",
              "为了省电，Adreno GPU 在轻负载时会降频，并在帧间隙进入帧间断电（IFPC）。对于 144 Hz 游戏串流这类对时间精度敏感的任务，反复唤醒与拉频可能带来帧时间波动。",
              "设置 GPU 最低频率（1025 / 1150 / 1225 MHz）并关闭 IFPC，让 GPU 始终保持唤醒和高频就绪。每次写入都会读回校验，并保留原始值，手动设置在重启后自动恢复默认（除非开启开机自启）。",
              "所有应用下都会增加发热和耗电，不会提高最高频率，也不改变硬解视频表现；系统温控保护仍然有效。属于实验性调优项。");

  private static final int[] FLOORS = {1025, 1150, 1225};

  public String id() {
    return "gpu";
  }

  public String title() {
    return "GPU";
  }

  public String description() {
    return I18n.t(
        "Keep the graphics processor awake and clocked up for steadier frame times.",
        "保持 GPU 唤醒与最低频率，减少高刷串流帧时间波动。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_gpu;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(FLOOR);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    return GpuDashboard.read(c, h);
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    GpuRepository repo = new GpuRepository(h.root(), new AndroidAssets(c));
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(LinearLayout.VERTICAL);
    Runnable[] refresh = new Runnable[1];
    refresh[0] =
        () ->
            h.task(
                I18n.t("Reading GPU state", "正在读取 GPU 状态"),
                () -> new State(repo.inspect(), repo.startupEnabled()),
                s -> render(body, s, repo, h, refresh[0]));
    Views.header(l, title(), description(), refresh[0]);
    l.addView(body);
    refresh[0].run();
    return Views.scroll(l);
  }

  /** Parsed read-only snapshot; raw text is kept for the details box. */
  private static final class State {
    final String raw;
    final int floor;
    final String ifpc;
    final boolean startup;

    State(String raw, boolean startup) {
      this.raw = raw;
      this.startup = startup;
      int f = Integer.MIN_VALUE;
      String i = "?";
      for (String line : raw.split("\n")) {
        if (line.startsWith("Floor MHz:"))
          try {
            f = Integer.parseInt(line.substring(10).trim());
          } catch (NumberFormatException ignored) {
          }
        if (line.startsWith("IFPC:")) i = line.substring(5).trim();
      }
      floor = f;
      ifpc = i;
    }
  }

  private void render(
      LinearLayout body, State s, GpuRepository repo, FeatureHost h, Runnable refresh) {
    body.removeAllViews();
    LinearLayout card = Views.fixCard(body, FLOOR);
    boolean known = s.floor != Integer.MIN_VALUE;
    boolean stock = s.floor == -1;
    Views.statusRow(
        card,
        I18n.t("Minimum clock", "最低频率"),
        known ? !stock : null,
        !known
            ? I18n.t("Unknown", "未知")
            : stock
                ? I18n.t("OFF · automatic", "关闭 · 自动变频")
                : I18n.t("ON · ", "已开启 · ") + s.floor + " MHz");
    Views.statusRow(
        card,
        I18n.t("Power collapse between frames", "帧间断电 (IFPC)"),
        s.ifpc.equals("0") ? Boolean.TRUE : s.ifpc.equals("1") ? Boolean.FALSE : null,
        s.ifpc.equals("0")
            ? I18n.t("Disabled", "已禁用")
            : s.ifpc.equals("1") ? I18n.t("Stock (enabled)", "原厂（开启）") : I18n.t("Unknown", "未知"));
    Views.caption(
        card,
        I18n.t(
            "Choose a floor. Higher floors use more power and run hotter.",
            "选择频率下限，档位越高功耗与发热越明显。"));
    LinearLayout choices = Views.actions(card);
    for (int mhz : FLOORS) {
      String label = mhz + " MHz" + (mhz == 1225 ? I18n.t(" (max)", "（最高）") : "");
      Runnable pick =
          () ->
              h.confirm(
                  I18n.t("Set a " + mhz + " MHz GPU floor?", "将 GPU 最低频率设为 " + mhz + " MHz？"),
                  (mhz == 1225
                          ? I18n.t(
                              "1225 MHz is the GPU's maximum stock clock. Holding it can cause"
                                  + " considerable heat and throttling.\n\n",
                              "1225 MHz 是原厂最高频，长期锁定会导致显著发热与温控降频。\n\n")
                          : "")
                      + I18n.t(
                          "Applies to every app and turns off power collapse between frames until"
                              + " you restore stock or reboot.",
                          "对所有应用生效并关闭帧间断电，直到你手动恢复原厂或重启。"),
                  I18n.t("Set " + mhz + " MHz", "设为 " + mhz + " MHz"),
                  () ->
                      h.task(
                          I18n.t("Setting GPU floor", "正在设置 GPU 频率下限"),
                          () -> repo.set(mhz),
                          r -> refresh.run()));
      if (mhz == s.floor) Views.primaryButton(choices, "✓ " + label, pick);
      else Views.button(choices, label, pick);
    }
    if (!stock && known)
      Views.dangerButton(
          Views.actions(card),
          I18n.t("Restore stock GPU…", "恢复原厂 GPU…"),
          () ->
              h.confirm(
                  I18n.t("Restore stock GPU behavior?", "恢复原厂 GPU 调度？"),
                  I18n.t(
                      "The GPU goes back to automatic clocks with power collapse enabled. Ember's"
                          + " apply-at-startup setting is turned off too.",
                      "GPU 将恢复自动变频并重新开启帧间断电，同时关闭 Ember 的开机自动应用。"),
                  I18n.t("Restore", "恢复"),
                  () ->
                      h.task(
                          I18n.t("Restoring stock GPU", "正在恢复原厂 GPU"),
                          () -> repo.set(-1),
                          r -> refresh.run())));

    Views.divider(card);
    Views.heading(card, I18n.t("Apply at startup", "开机自动应用"));
    Views.statusRow(
        card,
        I18n.t("Reapply the floor after reboot", "重启后自动恢复此频率下限"),
        s.startup,
        s.startup ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"));
    Views.caption(
        card,
        I18n.t(
            "Optional. Uses whatever floor is set when you turn it on. Turn off the old GPU app's"
                + " startup option first.",
            "可选项，开启时会记住当前所选频率。请先关闭旧版独立 GPU 工具的开机自启。"));
    LinearLayout startup = Views.actions(card);
    if (s.startup)
      Views.button(
          startup,
          I18n.t("Stop applying at startup…", "关闭开机自动应用…"),
          () ->
              h.confirm(
                  I18n.t("Stop applying the GPU floor at startup?", "关闭 GPU 频率开机自动应用？"),
                  I18n.t(
                      "Only Ember's startup helper is removed. The current GPU settings stay until"
                          + " you restore stock or reboot.",
                      "仅移除 Ember 开机脚本，当前 GPU 频率保持到手动恢复或下次重启。"),
                  I18n.t("Stop", "关闭"),
                  () ->
                      h.task(
                          I18n.t("Turning off GPU startup", "正在关闭 GPU 开机自启"),
                          () -> repo.configureStartup(false),
                          r -> refresh.run())));
    else if (!stock && known)
      Views.button(
          startup,
          I18n.t("Apply " + s.floor + " MHz at startup…", "开机自动应用 " + s.floor + " MHz…"),
          () ->
              h.confirm(
                  I18n.t(
                      "Apply " + s.floor + " MHz after every reboot?",
                      "每次开机自动锁定 " + s.floor + " MHz？"),
                  I18n.t(
                      "The floor is reapplied to all apps after future boots, with the same heat"
                          + " and battery cost. Nothing is rebooted now.",
                      "后续每次开机都会自动应用此频率下限（带来同样的发热和耗电）。现在不会触发重启。"),
                  I18n.t("Turn on", "开启"),
                  () ->
                      h.task(
                          I18n.t("Turning on GPU startup", "正在开启 GPU 开机自启"),
                          () -> repo.configureStartup(true),
                          r -> refresh.run())));

    Views.callout(
        body,
        Views.Tone.INFO,
        I18n.t("The old \"only while streaming\" watcher isn't included", "未包含旧版「仅串流时生效」监听"),
        I18n.t(
            "The previous GPU app's background watcher was unreliable, so Ember doesn't switch the"
                + " floor on and off by itself. Turn the old watcher off before using these"
                + " controls.",
            "旧版工具的后台自动切换不稳定，因此 Ember 不自动开关频率下限。使用此处控制前请先关闭旧工具的监听。"));
    LinearLayout details = Views.card(body);
    LinearLayout more =
        Views.disclosure(details, I18n.t("Technical details", "技术详情"), "gpu.details", false);
    Views.output(more, s.raw.trim());
  }
}

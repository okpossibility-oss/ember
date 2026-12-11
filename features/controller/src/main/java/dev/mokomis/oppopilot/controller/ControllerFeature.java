// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.controller;

import android.content.Context;
import android.os.*;
import android.view.*;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class ControllerFeature implements Feature {
  static final Fix RUMBLE =
      new Fix(
          "controller.rumble",
          "Kishi rumble (Rumblebridge)",
          "Android sees the Razer Kishi V3 Pro as a gamepad with no rumble motors, so games can't"
              + " make it vibrate.",
          "The Kishi's haptics sit on a separate USB interface that speaks Razer's own protocol."
              + " Android doesn't know about it, so when a game asks the controller to vibrate,"
              + " nothing happens.",
          "Rumblebridge is a small native service that starts at boot. It mirrors the Kishi onto a"
              + " virtual gamepad that does support rumble, and plays any rumble sent to that"
              + " gamepad on the Kishi's haptics interface. The virtual gamepad also stays while"
              + " the Kishi sleeps, so games don't see it disconnect and reconnect.",
          "Razer's own app and Rumblebridge can't share the haptics interface; use the hand-over"
              + " buttons below to switch. Physical vibration with Ember's build of the service"
              + " hasn't been checked on real hardware yet.")
          .zh(
              "雷蛇 Kishi 震动服务（Rumblebridge）",
              "Android 将雷蛇 Kishi V3 Pro 识别为无马达手柄，游戏无法触发震动。",
              "Kishi 的触觉反馈位于使用雷蛇私有协议的独立 USB 接口上，Android 默认无法识别，因此游戏请求震动时不会有任何响应。",
              "Rumblebridge 是在开机时启动的轻量原生服务，它把 Kishi 映射为支持震动的虚拟手柄，并将震动指令转发给 Kishi 触觉接口。同时在 Kishi 休眠时保持虚拟手柄在线，避免游戏断连。",
              "雷蛇官方应用与 Rumblebridge 不能同时占用触觉接口，可通过下方「移交/收回」按钮切换。");

  public String id() {
    return "controller";
  }

  public String title() {
    return I18n.t("Controller", "手柄");
  }

  public String description() {
    return I18n.t(
        "Rumble for the Razer Kishi V3 Pro, and hand-over to Razer's app.",
        "为雷蛇 Kishi V3 Pro 启用震动，并支持与雷蛇官方应用切换控制权。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_controller;
  }

  public List<Fix> fixes() {
    return Collections.singletonList(RUMBLE);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    return ControllerDashboard.read(c, h);
  }

  public View createPage(Context c, FeatureHost h) {
    return new Page(c, h, this).view();
  }

  private static final class Page {
    final Context c;
    final FeatureHost h;
    final ControllerRepository repo;
    final ControllerClient client;
    final LinearLayout page, status, settings;

    Page(Context c, FeatureHost h, Feature feature) {
      this.c = c;
      this.h = h;
      repo = new ControllerRepository(new AndroidAssets(c), h.root());
      client = new ControllerClient(h.root());
      page = Views.page(c);
      Views.header(page, feature.title(), feature.description(), this::refresh);

      Views.callout(
          page,
          Views.Tone.INFO,
          I18n.t("You may not need Rumblebridge", "你可能并不需要 Rumblebridge"),
          I18n.t(
              "Switching the Kishi to XInput mode (Auto XInput Mode off in Razer Nexus) makes it an"
                  + " Xbox-style pad, but this tablet's kernel has no Xbox-pad rumble"
                  + " (CONFIG_JOYSTICK_XPAD_FF), so Android still finds no motors. Moonlight and"
                  + " its forks, such as Artemis and Artemide, get around that with their own"
                  + " driver: turn on \"Xbox 360/One USB gamepad driver\" and \"Override native"
                  + " Xbox gamepad support\" in their settings. That needs no root; a user reports"
                  + " it works, but it hasn't been tested here. Rumblebridge is for apps without"
                  + " their own controller driver, and needs the Kishi in HID mode.",
              "在 Moonlight / Artemis 等支持自带 USB 手柄驱动的串流应用中，将 Kishi 切换至 XInput 模式并开启应用内「Xbox 360/One USB 手柄驱动」与「覆写原生 Xbox 手柄支持」即可免 Root 震动。Rumblebridge 适用于不自带手柄驱动的游戏和应用（需 Kishi 处于 HID 模式）。"));

      LinearLayout card = Views.fixCard(page, RUMBLE);
      status = new LinearLayout(c);
      status.setOrientation(LinearLayout.VERTICAL);
      card.addView(status);
      LinearLayout service =
          Views.disclosure(card, I18n.t("Manage the service", "管理服务"), "controller.service", false);
      Views.caption(
          service,
          I18n.t(
              "Install sets up Ember's copy and backs up the old Rumblebridge startup entry and"
                  + " settings. The running service is only replaced when you press Start or"
                  + " reboot.",
              "「安装」会部署 Ember 内置服务并备份旧版 Rumblebridge 开机脚本和设置。仅在点击「启动」或重启后才会替换正在运行的服务。"));
      LinearLayout a = Views.actions(service);
      Views.button(
          a,
          I18n.t("Install…", "安装…"),
          () ->
              run(
                  I18n.t("Install the controller service?", "安装手柄震动服务？"),
                  I18n.t(
                      "The old startup entry and settings are backed up and Ember's service is"
                          + " prepared. The service that's running now keeps running until you"
                          + " press Start or reboot. Your Punktfunk client is not affected.",
                      "将备份旧版开机脚本与设置，并准备好 Ember 服务。当前运行中的服务不会中断，直到你点「启动」或重启。"),
                  I18n.t("Install", "安装"),
                  repo::install));
      Views.button(
          a,
          I18n.t("Update…", "更新…"),
          () ->
              run(
                  I18n.t("Update the controller service?", "更新手柄震动服务？"),
                  I18n.t(
                      "This app's version is prepared; your settings and the running service stay"
                          + " as they are. Press Start afterwards to switch to it.",
                      "将更新为本应用内置版本，原有设置和运行中的服务保持不变；更新后点击「启动」即可切换。"),
                  I18n.t("Update", "更新"),
                  repo::update));
      LinearLayout b = Views.actions(service);
      Views.primaryButton(
          b,
          I18n.t("Start…", "启动…"),
          () ->
              run(
                  I18n.t("Start the controller service?", "启动手柄震动服务？"),
                  I18n.t(
                      "Any running copy is stopped and Ember's service starts. The virtual"
                          + " controller disappears for a moment, so reopen games if they lose it.",
                      "将停止旧实例并启动 Ember 服务。虚拟手柄会短暂断开，若游戏丢失手柄请重进。"),
                  I18n.t("Start", "启动"),
                  repo::start));
      Views.button(
          b,
          I18n.t("Stop…", "停止…"),
          () ->
              run(
                  I18n.t("Stop the controller service?", "停止手柄震动服务？"),
                  I18n.t(
                      "The Kishi is released and the service won't start at boot.",
                      "将释放 Kishi 手柄并取消开机自启。"),
                  I18n.t("Stop", "停止"),
                  repo::stopService));
      Views.dangerButton(
          Views.actions(service),
          I18n.t("Uninstall…", "卸载…"),
          () ->
              run(
                  I18n.t("Uninstall the controller service?", "卸载手柄震动服务？"),
                  I18n.t(
                      "Ember's service is stopped and removed. Its settings and the backup of the"
                          + " original startup entry are kept for recovery.",
                      "将停止并移除 Ember 的服务，保留设置和原始开机脚本备份以备恢复。"),
                  I18n.t("Uninstall", "卸载"),
                  repo::uninstall));

      LinearLayout tuning = Views.card(page);
      Views.title(tuning, I18n.t("Rumble feel", "震动手感调节"));
      Views.body(
          tuning,
          I18n.t(
              "Changes are sent to the running service and saved as soon as you let go.",
              "松手后即实时发送至运行中的服务并保存。"));
      settings = new LinearLayout(c);
      settings.setOrientation(LinearLayout.VERTICAL);
      tuning.addView(settings);

      LinearLayout razer = Views.card(page);
      Views.title(razer, I18n.t("Use Razer's app instead", "与雷蛇官方应用切换"));
      Views.body(
          razer,
          I18n.t(
              "Only one of Rumblebridge and Razer's own app can drive the Kishi's haptics. Hand"
                  + " over to use Razer's app; take back to return rumble to games.",
              "Rumblebridge 与雷蛇官方应用不能同时控制触觉反馈。需要用雷蛇 App 时点「移交」，玩游戏时点「收回」。"));
      LinearLayout r = Views.actions(razer);
      Views.button(
          r,
          I18n.t("Hand over to Razer…", "移交给雷蛇应用…"),
          () ->
              run(
                  I18n.t("Hand the Kishi to Razer's app?", "将 Kishi 移交给雷蛇应用？"),
                  I18n.t(
                      "Rumblebridge releases the controller and Razer's app is enabled.",
                      "Rumblebridge 将释放手柄并重新启用雷蛇应用。"),
                  I18n.t("Hand over", "移交"),
                  () -> client.set("razer_app", 1)));
      Views.button(
          r,
          I18n.t("Take back…", "收回控制权…"),
          () ->
              run(
                  I18n.t("Take the Kishi back?", "收回 Kishi 控制权？"),
                  I18n.t(
                      "Razer's app is disabled and Rumblebridge takes the controller again. If"
                          + " rumble stays silent, unplug and reconnect the Kishi.",
                      "将禁用雷蛇应用并由 Rumblebridge 重新接管手柄。若仍无震动，请重新插拔 Kishi。"),
                  I18n.t("Take back", "收回"),
                  () -> client.set("razer_app", 0)));

      LinearLayout test = Views.card(page);
      Views.title(test, I18n.t("Test rumble", "测试震动"));
      Views.body(
          test,
          I18n.t(
              "Sends a short pulse to the Kishi. Hold it: Ember can only tell that the pulse was"
                  + " sent, not that you felt it.",
              "向 Kishi 发送一次短促震动脉冲。请握住手柄感受（Ember 只能确认指令已发出）。"));
      Views.caption(
          test,
          I18n.t(
              "Test like a game asks Android to rumble the controller, exactly as a game does. If"
                  + " you feel it, games will rumble too. If you don't, try Test the service only:"
                  + " it skips Android and goes straight to Rumblebridge. If only that one works,"
                  + " restart the service or reconnect the Kishi.",
              "「按游戏方式测试」通过 Android 标准手柄震动接口触发；若无感可尝试「仅测服务直连」跳过 Android 直接测试服务。若仅后者有效，请重启服务或重插手柄。"));
      LinearLayout t = Views.actions(test);
      Views.primaryButton(
          t,
          I18n.t("Test like a game", "按游戏方式测试"),
          () ->
              h.task(
                  I18n.t("Sending test rumble", "正在发送测试震动"),
                  () -> {
                    for (int id : InputDevice.getDeviceIds()) {
                      InputDevice d = InputDevice.getDevice(id);
                      if (d != null
                          && (d.getSources() & InputDevice.SOURCE_GAMEPAD)
                              == InputDevice.SOURCE_GAMEPAD) {
                        VibratorManager vm = d.getVibratorManager();
                        if (vm.getVibratorIds().length > 0) {
                          vm.getDefaultVibrator()
                              .vibrate(VibrationEffect.createOneShot(250, 128));
                          return I18n.t(
                              "Pulse sent to " + d.getName() + ", the way a game would.",
                              "已按游戏方式向 " + d.getName() + " 发送震动脉冲。");
                        }
                      }
                    }
                    return I18n.t(
                        "Android sees no controller that can rumble, so games can't either. Check"
                            + " that the service is running and the Kishi is plugged in.",
                        "Android 未检测到支持震动的手柄。请确认服务已启动且 Kishi 已连接。");
                  },
                  h::message));
      Views.button(
          t,
          I18n.t("Test the service only", "仅测服务直连"),
          () ->
              h.task(
                  I18n.t("Sending test rumble", "正在发送测试震动"),
                  () -> {
                    // The pulse itself is fire-and-forget UDP, so ask first whether anyone is
                    // listening; otherwise a stopped service would still read as "sent".
                    try {
                      client.query();
                    } catch (Exception e) {
                      return I18n.t(
                          "Rumblebridge isn't answering, so nothing was sent. Start it under Manage"
                              + " the service.",
                          "Rumblebridge 未响应，未发送脉冲。请先在「管理服务」中启动。");
                    }
                    client.testRumble();
                    return I18n.t(
                        "Pulse sent straight to Rumblebridge.", "已直接向 Rumblebridge 发送测试脉冲。");
                  },
                  h::message));

      LinearLayout standalone = Views.card(page);
      Views.title(standalone, I18n.t("Rumblebridge on its own", "关于独立版 Rumblebridge"));
      Views.body(
          standalone,
          I18n.t(
              "Ember's service is adapted from Rumblebridge, which is open source (MIT). Its own"
                  + " app is a control panel that shows the service's status and has the same"
                  + " rumble settings and tests. Installing Ember's service takes over"
                  + " Rumblebridge's startup entry, so run one service or the other, not both.",
              "Ember 内置服务改编自开源项目 Rumblebridge（MIT）。安装 Ember 服务会接管其开机脚本，请勿同时运行两套服务。"));
      Views.button(
          Views.actions(standalone),
          I18n.t("Open Rumblebridge on GitHub", "在 GitHub 打开 Rumblebridge"),
          () -> Views.openLink(c, "https://github.com/Mokomis/rumblebridge"));
    }

    View view() {
      View v = Views.scroll(page);
      refresh();
      return v;
    }

    void run(
        String title, String message, String action, java.util.concurrent.Callable<String> work) {
      h.confirm(
          title,
          message,
          action,
          () ->
              h.task(
                  title.replace("?", "").replace("？", ""),
                  () -> {
                    work.call();
                    return read();
                  },
                  this::render));
    }

    void refresh() {
      h.task(I18n.t("Checking the controller service", "正在检查手柄服务"), this::read, this::render);
    }

    String read() throws Exception {
      String reply;
      try {
        reply = client.query();
      } catch (Exception e) {
        reply = "";
      }
      return repo.inspect() + "\n" + reply;
    }

    void render(String reply) {
      status.removeAllViews();
      Map<String, String> values = new HashMap<>();
      for (String word : reply.split("\\s+")) {
        String[] pair = word.split("=", 2);
        if (pair.length == 2) values.put(pair[0], pair[1]);
      }
      boolean installed = reply.contains("Managed daemon installed");
      boolean responding = values.containsKey("state");
      Views.statusRow(
          status, I18n.t("Installed", "已安装"), installed, installed ? I18n.t("Yes", "是") : I18n.t("No", "否"));
      Views.statusRow(
          status,
          I18n.t("Service", "服务状态"),
          responding,
          responding ? I18n.t("Responding", "响应正常") : I18n.t("Not responding", "未响应"));
      if (responding) {
        String state = values.get("state");
        Views.statusRow(
            status,
            "Kishi",
            state.equals("attached") ? Boolean.TRUE : null,
            state.equals("waiting")
                ? I18n.t("Not connected", "未连接")
                : state.equals("attached")
                    ? I18n.t("Connected · ready", "已连接 · 就绪")
                    : state.equals("held")
                        ? I18n.t("Asleep · gamepad kept", "休眠中 · 保持虚拟手柄")
                        : state.equals("razer") ? I18n.t("Handed to Razer", "已移交雷蛇应用") : state);
        Views.caption(
            status,
            I18n.t("Rumble requests: ", "震动请求：")
                + values.getOrDefault("requests", "0")
                + I18n.t(" · Frames acknowledged: ", " · 确认帧数：")
                + values.getOrDefault("replies", "0")
                + I18n.t(" of ", " / ")
                + values.getOrDefault("frames", "0"));
      }
      for (String line : reply.split("\n"))
        if (line.contains("Legacy") || line.contains("disabled")) Views.caption(status, line);
      showSettings(values);
    }

    void showSettings(Map<String, String> raw) {
      settings.removeAllViews();
      Map<String, Integer> values = new HashMap<>();
      for (Map.Entry<String, String> e : raw.entrySet())
        try {
          values.put(e.getKey(), Integer.parseInt(e.getValue()));
        } catch (NumberFormatException ignored) {
        }
      if (!values.containsKey("strength")) {
        Views.caption(settings, I18n.t("Start the service to adjust rumble.", "启动服务后即可调节震动参数。"));
        return;
      }
      boolean on = values.getOrDefault("enabled", 1) == 1;
      Views.statusRow(
          settings, I18n.t("Rumble", "震动开关"), on, on ? I18n.t("ON", "已开启") : I18n.t("Muted", "已静音"));
      String[] keys = {"strength", "curve100", "heavy", "light", "heavy_freq", "light_freq"};
      String[] labels = {
        I18n.t("Overall strength", "总震动强度"),
        I18n.t("Boost for faint effects", "微弱震动增强"),
        I18n.t("Heavy motor", "重马达强度"),
        I18n.t("Light motor", "轻马达强度"),
        I18n.t("Heavy motor frequency", "重马达频率"),
        I18n.t("Light motor frequency", "轻马达频率")
      };
      String[] units = {"%", "", "%", "%", "", ""};
      for (int i = 0; i < keys.length; i++) {
        String key = keys[i];
        if (!values.containsKey(key)) continue;
        int min = key.equals("curve100") ? 30 : 0;
        int max = key.equals("curve100") ? 200 : key.endsWith("freq") ? 127 : 100;
        String label = labels[i], unit = units[i];
        java.util.function.IntFunction<String> shown =
            v ->
                label
                    + ": "
                    + (key.equals("curve100") ? String.format(Locale.US, "%.2f×", v / 100.0) : v)
                    + unit;
        TextView name = Views.body(settings, shown.apply(values.get(key)));
        name.setPadding(0, Views.dp(c, 10), 0, 0);
        SeekBar bar = new SeekBar(c);
        bar.setMax(max - min);
        bar.setProgress(values.get(key) - min);
        bar.setContentDescription(label);
        bar.setMinimumHeight(Views.dp(c, 40));
        settings.addView(bar);
        bar.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
              public void onProgressChanged(SeekBar b, int p, boolean user) {
                name.setText(shown.apply(p + min));
              }

              public void onStartTrackingTouch(SeekBar b) {}

              public void onStopTrackingTouch(SeekBar b) {
                h.task(
                    I18n.t("Saving " + label.toLowerCase(Locale.ROOT), "正在保存：" + label),
                    () -> client.set(key, b.getProgress() + min),
                    r -> {});
              }
            });
      }
      Views.button(
          Views.actions(settings),
          on ? I18n.t("Mute rumble", "关闭震动") : I18n.t("Unmute rumble", "开启震动"),
          () ->
              h.task(
                  on ? I18n.t("Muting rumble", "正在关闭震动") : I18n.t("Unmuting rumble", "正在开启震动"),
                  () -> {
                    client.set("enabled", on ? 0 : 1);
                    return read();
                  },
                  this::render));
    }
  }
}

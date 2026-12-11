// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.wifi;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;
import java.util.concurrent.Callable;

public final class WifiFeature implements Feature {
  static final Fix ACCESS =
      new Fix(
          "wifi.access",
          "Wi-Fi 7 / 6 GHz access",
          "The tablet's Wi-Fi configuration hides 6 GHz networks, and Wi-Fi 7's widest channels"
              + " live there.",
          "The radio's configuration file sets BandCapability=3, which allows only 2.4 GHz and 5"
              + " GHz. Networks on the 6 GHz band never show up, so the tablet can't use Wi-Fi 7's"
              + " 320 MHz channels even though the hardware supports them.",
          "Changes that single value to 7 (2.4 + 5 + 6 GHz) in the radio's persistent"
              + " configuration. Every other line in the file is preserved, and the original file"
              + " is kept so you can restore it. The radio reads the setting at startup, so it"
              + " takes effect after a reboot.",
          "This only makes the band available. Your router decides which standard and channel"
              + " width you actually get. The country/regulatory setting is not changed.")
          .zh(
              "Wi-Fi 7 / 6 GHz 频段解锁",
              "国行无线配置默认隐藏 6 GHz 频段，而 Wi-Fi 7 最宽的 320 MHz 信道位于 6 GHz。",
              "无线射频配置文件中 BandCapability=3，仅开放 2.4 GHz 与 5 GHz，导致 6 GHz 热点不可见，无法使用硬件本身支持的 320 MHz 频宽。",
              "仅将该项改为 7（2.4 + 5 + 6 GHz），完整保留文件其余内容及原厂备份。射频芯片在开机时读取，需重启后生效。",
              "仅开放 6 GHz 频段开关，实际协商标准与频宽由路由器决定，不更改国家码或法规设置。");

  static final Fix DRIVER =
      new Fix(
          "wifi.driver",
          "Custom Wi-Fi driver (no multi-link)",
          "With light traffic the link drops from 320 MHz to 80 MHz, causing flicker and dropped"
              + " frames when streaming.",
          "On a Wi-Fi 7 network the tablet connects as a multi-link device. In that mode the"
              + " firmware re-picks the channel width every 100 ms based on how busy the tablet"
              + " is: light traffic gets 80 MHz, heavy traffic 320 MHz. A game stream showing a"
              + " loading screen or a frame-capped game sends little, the link narrows, and the"
              + " next burst arrives on a link too narrow to carry it. No Android or driver"
              + " setting turns this off.",
          "Ember reads this tablet's own stock Wi-Fi driver, works out where the two multi-link"
              + " guard instructions are for this exact firmware, and copies the driver with just"
              + " those two changed, so it connects as Wi-Fi 7 without multi-link and the width"
              + " switching never starts. It finds the spots by name in the driver rather than"
              + " relying on a fixed checksum, so it adapts to ColorOS 17 updates; if the driver's"
              + " shape has changed and the spots aren't clear, it refuses and leaves the driver"
              + " alone. The original file on the system partition is never modified, and a startup"
              + " helper loads the copy after every boot.",
          "Loading or removing the driver disconnects Wi-Fi for a few seconds, so keep USB"
              + " debugging available. This is not a width lock: 320 MHz still depends on your"
              + " router. Ember checks each changed instruction and the result before loading it,"
              + " but the patch is only verified on the one firmware it was built on; on a new"
              + " build it's best-effort, so keep USB available the first time.")
          .zh(
              "自定义 Wi-Fi 驱动（关闭 MLO 多链路）",
              "Wi-Fi 7 轻负载时链路会从 320 MHz 自动缩窄到 80 MHz，引发串流卡顿与掉帧。",
              "在 Wi-Fi 7 多链路（MLO）模式下，固件每 100 ms 按流量重新选择信道频宽：轻载降到 80 MHz、重载升回 320 MHz。游戏串流遇到静态画面时频宽收窄，下一波突发流量就会丢帧。",
              "Ember 读取本机原厂 Wi-Fi 驱动，按符号定位两条 MLO 保护指令并生成仅改动这两处指令的副本（绝不修改系统分区原文件），使设备以无 MLO 的 Wi-Fi 7 模式连接，避免频宽反复切换。若新版本驱动结构不明确会自动拒绝，不会强行加载。",
              "加载或卸载驱动会使 Wi-Fi 断开数秒，首次测试请保持 USB 调试连接。这不是强制锁定 320 MHz，仍取决于路由器。");

  static final Fix THERMAL =
      new Fix(
          "wifi.thermal",
          "Wi-Fi thermal workaround",
          "A faulty temperature sensor makes Wi-Fi pause for a moment about ten times a minute,"
              + " at any temperature, even when the tablet is idle.",
          "One of the Wi-Fi chip's seven temperature sensors (sensor 6) now and then returns a"
              + " single false sample of 60 to 112 °C while the other six read a steady 38 to 40"
              + " °C. A separate board sensor next to the chip stayed at 34 to 35 °C through every"
              + " false reading, so the heat isn't real. The firmware starts throttling at 90 °C,"
              + " so each false reading above that pauses all transmission for 15 to 100 ms. In a"
              + " stream that shows up as audio dropouts and bursts of lost video. The fault"
              + " doesn't need heat: it happens on a cool, idle tablet. Heat only matters because"
              + " the false readings add on top of the chip's real temperature, so a hotter chip"
              + " gives higher spikes.",
          "Sends one firmware command that raises the throttle thresholds from 90 / 105 °C to"
              + " 118 / 125 °C, above the false readings. The sensor still glitches; the firmware"
              + " just stops acting on it. The firmware forgets the setting whenever Wi-Fi"
              + " restarts, so Ember's Wi-Fi helper sends it again after each connection. Measured"
              + " with a one-minute ping test and the chip at 38 to 40 °C: stock thresholds gave"
              + " 3 to 6 of the longer stalls of about 100 ms (the longest 106 ms; the shorter"
              + " pauses don't show up in that test); with the workaround, three one-minute runs"
              + " had none.",
          "Only works while the tablet is fairly cool. After about 15 minutes of streaming with"
              + " the GPU at a high clock, the chip reached 57 to 62 °C, one false reading hit"
              + " 119 °C, and the pauses returned: 2 stalls of about 290 ms each in 30 seconds. Nobody"
              + " has measured at what temperature between 40 and 60 °C it starts to fail, and"
              + " that hot result is a single run.\n\n"
              + "This weakens the Wi-Fi chip's own heat protection: a chip that really overheats"
              + " is throttled 28 °C later than stock. Raising the thresholds further would"
              + " remove that protection entirely, since 125 °C is the stock upper limit. The"
              + " firmware can't report its thresholds back, so Ember can only confirm that the"
              + " command was sent.\n\n"
              + "Found and tested on one OPPO Pad Mini, one firmware build (OPD2515_16.0.10.500)"
              + " and one router. It may be a defect of that one unit and may not apply to every"
              + " OPPO Pad Mini, let alone other OPPO, OnePlus or realme devices. Even where it"
              + " happens, the pauses are short enough that you may never notice them unless you"
              + " watch bandwidth while game streaming. This workaround just makes sure they"
              + " aren't an issue.")
          .zh(
              "Wi-Fi 温控误报规避",
              "部分机器存在传感器误报高温，导致哪怕机身冰凉空载，Wi-Fi 仍每分钟短暂顿挫数次。",
              "在作者测试机上，Wi-Fi 芯片 6 号温度传感器偶发上报 60~112 °C 虚假读数，触发 90 °C 固件限流，导致每次发送暂停 15~100 ms，串流表现为音频断续和画面丢包。",
              "通过固件指令将限流阈值从 90 / 105 °C 提高至 118 / 125 °C，并由 Wi-Fi 助手在每次联网后自动重发。",
              "仅在机身较凉时有效；会削弱 Wi-Fi 芯片自身温控保护（延后 28 °C 触发限流），且可能只是个别机器的硬件瑕疵。如果你的串流没有周期性卡顿，无需开启此项。");

  public String id() {
    return "wifi";
  }

  public String title() {
    return "Wi-Fi";
  }

  public String description() {
    return I18n.t(
        "Three independent fixes for the Wi-Fi 7 radio. Use any combination.",
        "针对 Wi-Fi 7 射频的三项独立优化，可按需任意组合。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_wifi;
  }

  public List<Fix> fixes() {
    return Arrays.asList(ACCESS, DRIVER, THERMAL);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    return WifiDashboard.read(c, h);
  }

  public View createPage(Context c, FeatureHost h) {
    return new Page(c, h, this).view();
  }

  private static final class Page {
    final Context c;
    final FeatureHost h;
    final AndroidAssets assets;
    final CapabilityRepository capability;
    final DriverRepository driver;
    final LinearLayout page, controls;

    Page(Context c, FeatureHost h, Feature feature) {
      this.c = c;
      this.h = h;
      assets = new AndroidAssets(c);
      capability = new CapabilityRepository(h.root());
      driver = new DriverRepository(assets, h.root());
      page = Views.page(c);
      Views.header(page, feature.title(), feature.description(), this::refresh);
      controls = new LinearLayout(c);
      controls.setOrientation(LinearLayout.VERTICAL);
      page.addView(controls);
    }

    View view() {
      View result = Views.scroll(page);
      refresh();
      return result;
    }

    void refresh() {
      h.task(I18n.t("Checking Wi-Fi", "正在检查 Wi-Fi 状态"), () -> WifiStatus.read(h.root(), assets), this::render);
    }

    void change(String title, String explanation, String action, Callable<String> work) {
      h.confirm(
          title,
          explanation,
          action,
          () ->
              h.task(
                  title.replace("?", "").replace("？", ""),
                  () -> {
                    work.call();
                    return WifiStatus.read(h.root(), assets);
                  },
                  this::render));
    }

    void render(WifiStatus s) {
      controls.removeAllViews();
      Boolean connected =
          s.connection.equals("Connected")
              ? Boolean.TRUE
              : s.connection.equals("Disconnected") ? Boolean.FALSE : null;
      LinearLayout now = Views.card(controls);
      Views.statusRow(now, I18n.t("Wi-Fi connection", "Wi-Fi 连接状态"), connected, I18n.statusToken(s.connection));
      Views.caption(
          now,
          I18n.t(
              "Android's view of the connection. It doesn't show which band or width is in use.",
              "来自 Android 系统的连接状态，不包含当前频段或频宽信息。"));
      if (s.pending) {
        Views.callout(
                controls,
                Views.Tone.DANGER,
                I18n.t("An interrupted driver change needs attention", "检测到未完成的驱动变更"),
                I18n.t(
                    "A driver operation didn't finish, so the other driver controls are hidden."
                        + " This can happen if the startup helper is stopped mid-change, for"
                        + " example right after a soft reboot. Ember can finish it without a"
                        + " reboot.",
                    "上次驱动操作被中途打断，已暂时隐藏其余驱动控制项（通常发生在软重启刚好打断开机脚本时）。Ember 无需重启即可完成收尾恢复。"));
        Views.primaryButton(
            Views.actions(controls),
            I18n.t("Finish the interrupted change…", "完成中断的驱动变更…"),
            () ->
                change(
                    I18n.t("Finish the interrupted driver change?", "完成被中断的驱动变更？"),
                    I18n.t(
                        "If Ember's record shows the driver had finished loading in this boot and"
                            + " it's still running, only the leftover marker is cleared. Otherwise"
                            + " the stock driver is reloaded and checked. Wi-Fi is then turned on."
                            + " Keep USB connected.",
                        "若记录显示本次开机驱动已加载成功且运行正常，仅清理残留标记；否则将重新加载并校验原厂驱动，随后恢复 Wi-Fi。操作时请保持 USB 连接。"),
                    I18n.t("Finish", "完成"),
                    driver::finishInterrupted));
      }

      access(Views.fixCard(controls, ACCESS), s);
      driverCard(Views.fixCard(controls, DRIVER), s);
      thermal(Views.fixCard(controls, THERMAL), s);

      LinearLayout details = Views.card(controls);
      LinearLayout more =
          Views.disclosure(details, I18n.t("Technical details", "技术详情"), "wifi.details", false);
      Views.caption(
          more,
          I18n.t(
              "Raw configuration and driver state, for troubleshooting.",
              "原始无线配置与驱动状态，用于排查问题。"));
      TextView output = Views.output(more, I18n.t("Not read yet.", "尚未读取。"));
      Views.button(
          Views.actions(more),
          I18n.t("Read details", "读取详情"),
          () ->
              h.task(
                  I18n.t("Reading Wi-Fi details", "正在读取 Wi-Fi 详情"),
                  () -> capability.inspect() + "\n\n" + driver.inspect(),
                  output::setText));
    }

    void access(LinearLayout card, WifiStatus s) {
      boolean on = s.bands.equals("7"), off = s.bands.equals("3");
      Views.statusRow(
          card,
          I18n.t("Saved setting", "已保存配置"),
          on ? Boolean.TRUE : off ? Boolean.FALSE : null,
          on
              ? I18n.t("ON · 2.4 + 5 + 6 GHz", "已开启 · 2.4 + 5 + 6 GHz")
              : off ? I18n.t("OFF · 2.4 + 5 GHz", "已关闭 · 2.4 + 5 GHz") : I18n.t("Unknown", "未知"));
      Views.caption(card, I18n.t("Changes take effect after a reboot.", "修改后需重启生效。"));
      LinearLayout actions = Views.actions(card);
      if (on)
        Views.dangerButton(
            actions,
            I18n.t("Restore stock bands…", "恢复原厂频段…"),
            () ->
                change(
                    I18n.t("Restore stock Wi-Fi bands?", "恢复原厂 Wi-Fi 频段？"),
                    I18n.t(
                        "The tablet goes back to 2.4 and 5 GHz after the next reboot. 6 GHz"
                            + " networks will no longer be available.",
                        "下次重启后将恢复为 2.4 + 5 GHz，6 GHz 网络将不再可见。"),
                    I18n.t("Restore", "恢复"),
                    () -> capability.set(false)));
      else if (off)
        Views.primaryButton(
            actions,
            I18n.t("Turn on Wi-Fi 7 / 6 GHz…", "开启 Wi-Fi 7 / 6 GHz…"),
            () ->
                change(
                    I18n.t("Turn on Wi-Fi 7 / 6 GHz access?", "开启 Wi-Fi 7 / 6 GHz 频段？"),
                    I18n.t(
                        "Allows the 6 GHz band after the next reboot. The regulatory country"
                            + " setting is not changed.",
                        "下次重启后将解锁 6 GHz 频段，不更改国家码或法规设置。"),
                    I18n.t("Turn on", "开启"),
                    () -> capability.set(true)));
    }

    void driverCard(LinearLayout card, WifiStatus s) {
      Views.statusRow(
          card, I18n.t("Installed", "已安装"), s.installed, s.installed ? I18n.t("Yes", "是") : I18n.t("No", "否"));
      Views.statusRow(
          card,
          I18n.t("Running this boot", "本次开机运行驱动"),
          s.load.equals("patched") ? Boolean.TRUE : s.load.equals("stock") ? Boolean.FALSE : null,
          s.load.equals("patched")
              ? I18n.t("Custom driver", "自定义驱动")
              : s.load.equals("stock") ? I18n.t("Stock driver", "原厂驱动") : I18n.t("Not verified", "未验证"));
      Views.statusRow(
          card,
          I18n.t("Load at startup", "开机自动加载"),
          s.startup,
          s.startup ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"));
      if (s.installed)
        Views.statusRow(
            card,
            I18n.t("Startup helper", "开机脚本"),
            s.current ? Boolean.TRUE : null,
            s.current ? I18n.t("Up to date", "已是最新") : I18n.t("Update available", "可更新"));
      Views.caption(
          card,
          I18n.t(
              "\"Running\" comes from Ember's own load record for this boot. Another root tool"
                  + " could have changed the driver since.",
              "「本次开机运行驱动」来自 Ember 的加载记录，若期间有其他 Root 工具替换过驱动则可能不一致。"));
      if (s.installed && !s.pending && !s.load.equals("patched"))
        Views.caption(
            card,
            I18n.t(
                "Staged but not loaded yet. Installing doesn't restart Wi-Fi on its own — tap"
                    + " Apply now to load it, or it loads at the next soft reboot.",
                "驱动已生成但尚未加载。安装不会自动重启 Wi-Fi，点击「立即应用」或下次软重启后生效。"));
      if (s.pending) return;
      LinearLayout actions = Views.actions(card);
      if (!s.installed) {
        Views.primaryButton(actions, I18n.t("Install custom driver…", "安装自定义驱动…"), this::installThenOffer);
        return;
      }
      if (!s.load.equals("patched"))
        Views.primaryButton(
            actions,
            s.startup ? I18n.t("Apply now (staged)…", "立即应用（已就绪）…") : I18n.t("Apply now…", "立即应用…"),
            this::apply);
      if (!s.current)
        Views.button(actions, I18n.t("Update startup helper…", "更新开机脚本…"), this::update);
      Views.dangerButton(
          actions,
          I18n.t("Uninstall…", "卸载…"),
          () ->
              change(
                  I18n.t("Uninstall the custom driver?", "卸载自定义 Wi-Fi 驱动？"),
                  I18n.t(
                      "The stock driver is restored and Ember stops loading the custom one at"
                          + " startup. Wi-Fi disconnects for a few seconds.\n\nWi-Fi 7 / 6 GHz"
                          + " access is a separate setting and stays as it is.",
                      "将恢复原厂驱动并取消开机加载，Wi-Fi 会短暂断开数秒。\n\n6 GHz 频段解锁是独立开关，不受影响。"),
                  I18n.t("Uninstall", "卸载"),
                  driver::uninstall));
      LinearLayout more =
          Views.disclosure(card, I18n.t("More driver options", "更多驱动选项"), "wifi.driver.more", false);
      LinearLayout extra = Views.actions(more);
      Views.button(extra, I18n.t("Reload driver…", "重载驱动…"), this::apply);
      if (s.current)
        Views.button(extra, I18n.t("Reinstall startup helper…", "重装开机脚本…"), this::update);
      if (s.startup)
        Views.button(
            extra,
            I18n.t("Stop loading at startup…", "关闭开机加载…"),
            () ->
                change(
                    I18n.t("Stop loading the custom driver at startup?", "关闭自定义驱动开机加载？"),
                    I18n.t(
                        "The Wi-Fi helper stops. The driver running now stays until you restore"
                            + " stock or reboot.",
                        "将停用开机脚本，当前已加载的驱动会保持到手动恢复原厂或下次重启。"),
                    I18n.t("Stop", "关闭"),
                    driver::disable));
    }

    void thermal(LinearLayout card, WifiStatus s) {
      Views.statusRow(
          card,
          I18n.t("Saved choice", "已保存选项"),
          s.installed ? s.thermal : null,
          s.installed
              ? (s.thermal
                  ? I18n.t("ON · 118 / 125 °C", "已开启 · 118 / 125 °C")
                  : I18n.t("OFF · 90 / 105 °C", "已关闭 · 90 / 105 °C"))
              : I18n.t("Not available", "不可用"));
      if (!s.installed) {
        Views.caption(
            card,
            I18n.t(
                "Install the custom driver first. Its Wi-Fi helper is what re-sends this setting"
                    + " after every connection.",
                "请先安装自定义 Wi-Fi 驱动，需依赖其助手脚本在每次联网后自动重发阈值。"));
        return;
      }
      if (s.pending) return;
      LinearLayout actions = Views.actions(card);
      if (s.thermal)
        Views.dangerButton(
            actions,
            I18n.t("Restore stock thresholds…", "恢复原厂温控阈值…"),
            () ->
                change(
                    I18n.t("Restore stock thermal thresholds?", "恢复原厂温控阈值？"),
                    I18n.t(
                        "The firmware goes back to 90 / 105 °C and Ember stops re-sending the"
                            + " workaround. The short transmit pauses may return.",
                        "固件将恢复 90 / 105 °C 原厂限流阈值并停止自动重发。"),
                    I18n.t("Restore", "恢复"),
                    () -> driver.thermal(false)));
      else
        Views.primaryButton(
            actions,
            I18n.t("Turn on workaround…", "开启温控规避…"),
            () ->
                change(
                    I18n.t("Raise the Wi-Fi thermal thresholds?", "提高 Wi-Fi 温控限流阈值？"),
                    I18n.t(
                        "The firmware throttle points go from 90 / 105 °C to 118 / 125 °C and are"
                            + " re-sent after every connection.\n\nThis weakens the chip's own heat"
                            + " protection, and the firmware can't confirm the new values. It only"
                            + " helps while the tablet is fairly cool, and was tested on one"
                            + " tablet; yours may not have the faulty sensor.",
                        "固件限流点将从 90 / 105 °C 提高到 118 / 125 °C，并在每次连网后自动重发。\n\n注意：这会削弱芯片过热保护，仅建议存在周期性 Wi-Fi 顿挫的设备开启。"),
                    I18n.t("Turn on", "开启"),
                    () -> driver.thermal(true)));
    }

    /** Stages the driver, then (since staging alone changes nothing visible) offers to load it. */
    void installThenOffer() {
      h.confirm(
          I18n.t("Install the custom driver?", "安装自定义 Wi-Fi 驱动？"),
          I18n.t(
              "Ember reads this tablet's own driver, works out the no-multi-link patch for this"
                  + " firmware and builds a patched copy, then takes over starting it at boot. If"
                  + " it can't find the patch spots cleanly, it stops and changes nothing. A"
                  + " recognized older Wi-Fi helper is backed up first.\n\nThis only stages the"
                  + " driver; Wi-Fi isn't touched until you load it.",
              "Ember 会读取本机原厂驱动、自动分析补丁位置并生成去 MLO 驱动副本与开机脚本；若无法精确定位会安全中止不做改动。\n\n此步仅准备驱动文件，加载前不会断开 Wi-Fi。"),
          I18n.t("Install", "安装"),
          () ->
              h.task(
                  I18n.t("Installing custom driver", "正在安装自定义驱动"),
                  () -> {
                    driver.install();
                    return WifiStatus.read(h.root(), assets);
                  },
                  s -> {
                    render(s);
                    h.confirm(
                        I18n.t("Load the custom driver now?", "现在加载自定义驱动？"),
                        I18n.t(
                            "The patched driver is staged and its checksum verified, but the"
                                + " running driver is still stock. Loading it now reconnects Wi-Fi"
                                + " for a few seconds. Or skip, and it loads at your next soft"
                                + " reboot.",
                            "补丁驱动已生成并通过哈希校验，但当前运行的仍是原厂驱动。立即加载会使 Wi-Fi 断开数秒后重连；也可稍后在软重启时加载。"),
                        I18n.t("Load now", "立即加载"),
                        () ->
                            h.task(
                                I18n.t("Restarting Wi-Fi with the custom driver", "正在使用自定义驱动重启 Wi-Fi"),
                                () -> {
                                  driver.apply();
                                  return WifiStatus.read(h.root(), assets);
                                },
                                this::render));
                  }));
    }

    void apply() {
      change(
          I18n.t("Restart Wi-Fi with the custom driver?", "使用自定义驱动重启 Wi-Fi？"),
          I18n.t(
              "Wi-Fi disconnects for a few seconds while the driver reloads. Keep USB connected in"
                  + " case you need to recover. Your thermal choice is kept.",
              "驱动重载时 Wi-Fi 会短暂断开数秒，请保持 USB 连接以防需要恢复。温控设置将保留。"),
          I18n.t("Restart Wi-Fi", "重启 Wi-Fi"),
          driver::apply);
    }

    void update() {
      change(
          I18n.t("Update the Wi-Fi startup helper?", "更新 Wi-Fi 开机脚本？"),
          I18n.t(
              "Replaces Ember's saved helper with this app's version. Your choices and the running"
                  + " driver stay as they are; the new helper runs at the next reboot or driver"
                  + " reload.",
              "将开机脚本更新为当前应用内置版本，原有选项和运行中的驱动保持不变，下次重启或重载时生效。"),
          I18n.t("Update", "更新"),
          driver::updateBackend);
    }
  }
}

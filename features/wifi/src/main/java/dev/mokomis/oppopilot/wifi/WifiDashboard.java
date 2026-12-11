// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.wifi;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class WifiDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    AndroidAssets assets = new AndroidAssets(c);
    WifiStatus s = WifiStatus.read(h.root(), assets);
    CapabilityRepository capability = new CapabilityRepository(h.root());
    DriverRepository driver = new DriverRepository(assets, h.root());
    Boolean bands = s.bands.equals("7") ? true : s.bands.equals("3") ? false : null;
    Boolean applied =
        s.pending
            ? null
            : s.load.equals("patched")
                ? true
                : s.load.equals("stock") || !s.installed ? false : null;
    return Arrays.asList(
        new DashboardControl(
            I18n.t("Wi-Fi 7 / 6 GHz access", "Wi-Fi 7 / 6 GHz 频段"),
            I18n.t("Saved setting · applies after a reboot", "已保存配置 · 重启后生效"),
            "Wi-Fi: " + I18n.statusToken(s.connection),
            bands,
            "wifi",
            I18n.t(
                "Allows the 6 GHz band after the next reboot. Your router decides which standard"
                    + " and width you actually get.",
                "下次重启后将解锁 6 GHz 频段，实际协商标准与频宽由路由器决定。"),
            I18n.t(
                "The tablet goes back to 2.4 and 5 GHz after the next reboot. 6 GHz networks will"
                    + " no longer be available.",
                "下次重启后恢复为 2.4 + 5 GHz，6 GHz 网络将不再可见。"),
            capability::set)
            .fixes(WifiFeature.ACCESS),
        new DashboardControl(
            I18n.t("Custom Wi-Fi driver", "自定义 Wi-Fi 驱动"),
            I18n.t("Running this boot: ", "本次开机驱动：")
                + (s.load.equals("patched")
                    ? I18n.t("custom", "自定义")
                    : s.load.equals("stock") ? I18n.t("stock", "原厂") : I18n.t("not verified", "未验证"))
                + I18n.t(" · Load at startup: ", " · 开机加载：")
                + (s.startup ? I18n.t("on", "开") : I18n.t("off", "关")),
            s.installed ? I18n.t("Installed", "已安装") : I18n.t("Not installed", "未安装"),
            applied,
            "wifi",
            I18n.t(
                "Ember installs the patched copy of this tablet's driver if needed and restarts"
                    + " Wi-Fi with it. Wi-Fi disconnects for a few seconds; keep USB connected in"
                    + " case you need to recover.",
                "将按需生成去 MLO 驱动副本并重载 Wi-Fi（会短暂断网数秒），首次建议保持 USB 连接。"),
            I18n.t(
                "The stock driver is restored and no longer replaced at startup. Wi-Fi disconnects"
                    + " for a few seconds. Wi-Fi 7 / 6 GHz access stays as it is.",
                "将恢复原厂驱动并停用开机加载，Wi-Fi 会短暂断网数秒；6 GHz 频段设置不受影响。"),
            enabled -> {
              if (enabled) {
                if (!s.installed) driver.install();
                return driver.apply();
              }
              return driver.uninstall();
            })
            .fixes(WifiFeature.DRIVER),
        new DashboardControl(
            I18n.t("Wi-Fi thermal workaround", "Wi-Fi 温控误报规避"),
            I18n.t("Saved choice · the firmware can't confirm its thresholds", "已保存选项 · 固件不支持回读阈值"),
            s.installed ? "" : I18n.t("Needs the custom driver installed", "需先安装自定义 Wi-Fi 驱动"),
            s.installed ? s.thermal : null,
            "wifi",
            I18n.t(
                "The firmware throttle points go from 90 / 105 °C to 118 / 125 °C and are re-sent"
                    + " after every connection. This weakens the chip's own heat protection.",
                "限流阈值将从 90 / 105 °C 提高至 118 / 125 °C 并在每次联网后自动重发，会削弱芯片过热保护。"),
            I18n.t(
                "The firmware goes back to 90 / 105 °C and Ember stops re-sending the workaround."
                    + " The short transmit pauses may return.",
                "将恢复 90 / 105 °C 原厂限流阈值并停止重发。"),
            driver::thermal)
            .fixes(WifiFeature.THERMAL));
  }
}

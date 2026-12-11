// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.tools;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class DeveloperDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    DeveloperRepository repo = new DeveloperRepository(new AndroidAssets(c), h.root());
    String raw =
        h.root()
            .run(
                Shell.guard()
                    + "if [ -f /data/adb/service.d/oppopilot-debugging.sh ] || [ -f"
                    + " /data/adb/service.d/wireless-debugging.sh ]; then echo yes; else echo no;"
                    + " fi\n"
                    + "if [ -f /data/adb/oppopilot/wifi/keep-adb-wifi ]; then echo yes; else echo"
                    + " no; fi\n");
    String[] v = raw.trim().split("\\n");
    return Arrays.asList(
        new DashboardControl(
            I18n.t("Wireless debugging after reboot", "重启后保持无线调试"),
            I18n.t("Turned back on once Wi-Fi connects after a reboot", "开机连上 Wi-Fi 后自动恢复无线调试"),
            I18n.t("Only on approved networks, for paired computers", "仅对信任网络与已配对电脑生效"),
            v[0].equals("yes"),
            "developer",
            I18n.t(
                "Ember's helper turns wireless debugging on after Wi-Fi connects on future boots."
                    + " It doesn't pair a computer or change the current switch.",
                "后续开机连上 Wi-Fi 后自动打开无线调试，不会配对新电脑或改动当前开关。"),
            I18n.t(
                "The startup helper is removed. The current Wireless debugging switch stays as it"
                    + " is.",
                "将移除开机脚本，当前无线调试开关不变。"),
            repo::configure)
            .fixes(DeveloperFeature.WIRELESS_DEBUG),
        new DashboardControl(
            I18n.t("Wireless debugging after Wi-Fi reload", "Wi-Fi 重载后保持无线调试"),
            I18n.t("Turned back on after the custom driver reloads", "自定义驱动重载后自动恢复无线调试"),
            I18n.t("Needs the custom Wi-Fi driver", "需安装自定义 Wi-Fi 驱动"),
            v[1].equals("yes"),
            "developer",
            I18n.t(
                "The Wi-Fi helper turns wireless debugging back on after it reloads the driver."
                    + " Android's approved-network rules still apply.",
                "Wi-Fi 助手在重载驱动后自动打开无线调试，仍遵循信任网络规则。"),
            I18n.t(
                "The Wi-Fi helper stops turning wireless debugging back on.",
                "Wi-Fi 助手将不再自动打开无线调试。"),
            repo::keepAfterReset)
            .fixes(DeveloperFeature.WIRELESS_DEBUG));
  }
}

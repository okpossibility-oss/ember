// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.controller;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class ControllerDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    ControllerRepository repo = new ControllerRepository(new AndroidAssets(c), h.root());
    String raw =
        h.root()
            .run(
                Shell.guard()
                    + "if [ -f /data/adb/oppopilot/controller/ready ]; then echo installed; else"
                    + " echo absent; fi\n"
                    + "count=0; foreign=0\n"
                    + "for p in $(pidof rumblebridged || true); do\n"
                    + "if [ \"$(readlink /proc/$p/exe)\" ="
                    + " /data/adb/oppopilot/controller/rumblebridged ]; then count=$((count+1));"
                    + " else foreign=1; fi\n"
                    + "done\n"
                    + "echo $count; echo $foreign\n");
    String[] v = raw.trim().split("\\n");
    boolean installed = v[0].equals("installed");
    Boolean running = v[2].equals("1") || Integer.parseInt(v[1]) > 1 ? null : v[1].equals("1");
    return Collections.singletonList(
        new DashboardControl(
            I18n.t("Kishi rumble service", "Kishi 震动服务"),
            I18n.t(
                "Rumblebridge · running doesn't mean a Kishi is connected",
                "Rumblebridge · 服务运行中不代表手柄已插入"),
            installed ? I18n.t("Installed", "已安装") : I18n.t("Not installed", "未安装"),
            running,
            "controller",
            I18n.t(
                "Ember's Rumblebridge service is installed if needed and started. Your settings"
                    + " are kept. Reopen games if they lose the virtual controller.",
                "如未安装将自动部署并启动 Rumblebridge 服务，保留原有设置。若游戏丢失手柄请重新进入。"),
            I18n.t(
                "The Kishi is released, rumble stops and the service won't start at boot.",
                "将释放 Kishi 手柄、停止震动并取消开机自启。"),
            on -> {
              if (on) {
                if (!installed) repo.install();
                return repo.start();
              }
              return repo.stopService();
            })
            .fixes(ControllerFeature.RUMBLE));
  }
}

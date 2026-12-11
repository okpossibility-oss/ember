// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.gpu;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class GpuDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    GpuRepository repo = new GpuRepository(h.root(), new AndroidAssets(c));
    String raw =
        h.root()
            .run(
                Shell.guard()
                    + "cat /sys/class/kgsl/kgsl-3d0/gmu/dcvs_tunables/min_freq_mhz\n"
                    + "if [ -f /data/adb/service.d/oppopilot-gpu.sh ] && [ -f"
                    + " /data/adb/oppopilot/gpu/startup-mhz ]; then echo yes; else echo no; fi\n");
    String[] values = raw.trim().split("\\n");
    int floor = Integer.parseInt(values[0].trim());
    boolean startup = values.length > 1 && values[1].trim().equals("yes");
    return Arrays.asList(
        new DashboardControl(
            I18n.t("GPU clock floor", "GPU 频率下限"),
            I18n.t("Minimum clock: ", "最低频率：")
                + (floor == -1 ? I18n.t("automatic (stock)", "自动（原厂）") : floor + " MHz"),
            I18n.t("Uses more power and heat while on", "开启期间会增加功耗与发热"),
            floor != -1,
            "gpu",
            I18n.t(
                "Sets a 1025 MHz minimum clock for every app and turns off power collapse between"
                    + " frames. Uses more power and heat. Resets at reboot unless apply-at-startup"
                    + " is on. Other floors are on the GPU page.",
                "将所有应用的 GPU 最低频率设为 1025 MHz 并关闭帧间断电，会增加功耗和发热。重启后重置（除非开启自启），其他档位请在 GPU 页面选择。"),
            I18n.t(
                "The GPU goes back to automatic clocks with power collapse enabled."
                    + " Apply-at-startup is turned off too.",
                "GPU 将恢复原厂自动变频与帧间断电，同时关闭开机自启。"),
            on -> repo.set(on ? 1025 : -1))
            .fixes(GpuFeature.FLOOR),
        new DashboardControl(
            I18n.t("GPU floor at startup", "GPU 频率开机自启"),
            I18n.t("Reapply the current floor after every reboot", "每次开机后自动应用当前频率下限"),
            floor == -1
                ? I18n.t("Set a floor first", "请先设置一个频率下限")
                : I18n.t("Uses " + floor + " MHz", "将应用 " + floor + " MHz"),
            startup,
            "gpu",
            I18n.t(
                "The current floor is reapplied to every app after future boots. Turn off the old"
                    + " GPU app's startup option first. Nothing is rebooted now.",
                "后续开机将自动应用当前频率下限。请先关闭旧版 GPU 工具的自启，现在不会重启。"),
            I18n.t(
                "Only Ember's startup helper is removed. The current GPU settings stay as they"
                    + " are.",
                "仅移除开机脚本，当前 GPU 频率保持不变。"),
            floor == -1 && !startup ? null : repo::configureStartup));
  }
}

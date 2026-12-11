// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import android.content.Context;
import android.view.*;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;

final class RecoveryFeature implements Feature {
  public String id() {
    return "recovery";
  }

  public String title() {
    return I18n.t("Recovery", "恢复");
  }

  public String description() {
    return I18n.t(
        "Backups, interrupted operations and a log of what Ember changed.",
        "查看备份文件、被中断的操作标记以及 Ember 修改记录。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_recovery;
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    Views.header(l, title(), description(), null);
    Views.callout(
        l,
        Views.Tone.INFO,
        I18n.t("Undo changes from each feature's own page", "在各功能页中单独撤销修改"),
        I18n.t(
            "Every fix has its own restore or uninstall action that puts back exactly what it"
                + " replaced. There is deliberately no reset-everything button, so root helpers"
                + " that Ember didn't install are never removed.",
            "每个修复项都有独立的还原或卸载按钮，只恢复它自己修改过的内容。为避免误删并非由 Ember 安装的其他 Root 脚本，这里刻意不提供「一键全部重置」。"));

    LinearLayout setup = Views.card(l);
    Views.title(setup, I18n.t("Setup checklist", "环境检查清单"));
    Views.body(
        setup,
        I18n.t(
            "Checks again that root, KernelSU and each feature's prerequisites are in place, with"
                + " directions for anything missing. Read-only.",
            "重新检查 Root、KernelSU 及各功能的前置条件是否就绪，并给出缺失项的配置指引（只读检测）。"));
    Views.button(
        Views.actions(setup),
        I18n.t("Run setup checklist", "运行环境检查"),
        () -> {
          if (h instanceof MainActivity) ((MainActivity) h).showSetup();
        });

    LinearLayout inspect = Views.card(l);
    Views.title(inspect, I18n.t("Backups and interrupted operations", "备份与中断标记"));
    Views.body(
        inspect,
        I18n.t(
            "Lists Ember's saved originals and any marker left by an operation that didn't"
                + " finish, such as a driver change interrupted by a crash. Read-only.",
            "列出 Ember 保存的原厂备份，以及未完成操作留下的状态标记（例如驱动切换意外中断）。仅只读检查。"));
    TextView result = Views.output(inspect, I18n.t("Not checked yet.", "尚未检查。"));
    Views.button(
        Views.actions(inspect),
        I18n.t("Check now", "立即检查"),
        () ->
            h.task(
                I18n.t("Checking backups", "正在检查备份"),
                () ->
                    h.root()
                        .run(
                            Shell.guard()
                                + "echo 'Manager state:'\n"
                                + "if [ -d /data/adb/oppopilot ]; then ls -la /data/adb/oppopilot;"
                                + " fi\n"
                                + "echo '\n"
                                + "Known recovery markers:'\n"
                                + "for f in /data/adb/oppopilot/wifi/pending"
                                + " /data/adb/oppopilot/wifi/installing"
                                + " /data/adb/oppopilot/wifi/legacy-boot.sh"
                                + " /data/adb/oppopilot/controller/legacy-boot.sh"
                                + " /data/adb/oppopilot/controller/original-config"
                                + " /data/oplus/multimedia/opd2515-audio-manager/original.xml; do\n"
                                + " [ ! -f \"$f\" ] || ls -l \"$f\"\n"
                                + "done\n"
                                + "echo '\n"
                                + "Root boot helpers (names only; not removed automatically):'\n"
                                + "ls /data/adb/service.d\n"),
                result::setText));
    Views.caption(
        inspect,
        I18n.t(
            "Found a pending or installing marker? Don't retry or clear it until you've compared"
                + " the retained backup with what is running now.",
            "如果发现 pending 或 installing 标记，请先核对备份与当前运行状态，再决定是否清理或重试。"));

    LinearLayout history = Views.card(l);
    Views.title(history, I18n.t("Recent operations", "最近操作记录"));
    Views.body(
        history,
        I18n.t(
            "Stored only on this tablet. Outputs and identifiers are not recorded.",
            "仅保存在本机，不会记录命令输出或设备标识。"));
    String log =
        c.getSharedPreferences("operations", Context.MODE_PRIVATE).getString("history", "");
    if (log.trim().isEmpty()) Views.caption(history, I18n.t("Nothing recorded yet.", "暂无操作记录。"));
    int shown = 0;
    for (String line : log.split("\n")) {
      String[] part = line.split(" · ");
      if (part.length < 3 || shown++ >= 25) continue;
      boolean ok = part[2].trim().equals("completed");
      LinearLayout row = new LinearLayout(c);
      row.setOrientation(LinearLayout.VERTICAL);
      row.setPadding(0, Views.dp(c, 6), 0, Views.dp(c, 6));
      Views.statusRow(row, part[1], ok, ok ? I18n.t("Done", "完成") : I18n.t("Failed", "失败"));
      Views.caption(row, part[0]);
      history.addView(row);
    }

    LinearLayout migration = Views.card(l);
    Views.title(migration, I18n.t("Moving from the old helper apps", "从旧版独立工具迁移"));
    Views.body(
        migration,
        I18n.t(
            "Ember replaces Refresh Manager, Audio Manager, Wi-Fi 7 Toggle, GPU Clock Floor and"
                + " Rumblebridge. Keep the old apps installed until each replacement has been"
                + " checked after a reboot.\n\n"
                + "• Audio reuses the old manager's protected original, so restoring still works.\n"
                + "• Refresh rates reuse the old properties; known package-name collisions are"
                + " refused.\n"
                + "• Wi-Fi and controller services only switch over when you install them, and"
                + " their previous startup scripts are kept.",
            "Ember 整合了 Refresh Manager、Audio Manager、Wi-Fi 7 Toggle、GPU Clock Floor 与 Rumblebridge。"
                + "在重启验证替代项正常前，可先保留旧工具。\n\n"
                + "• 音频模块沿用旧工具保存的原厂备份，还原功能不受影响。\n"
                + "• 刷新率沿用原有系统属性，会自动拦截已知包名哈希冲突。\n"
                + "• Wi-Fi 与手柄服务仅在你手动安装时接管，并会保留旧开机脚本备份。"));

    LinearLayout reboot = Views.card(l);
    Views.title(reboot, I18n.t("Soft reboot", "软重启"));
    Views.body(
        reboot,
        I18n.t(
            "Ember never starts a full reboot: with a temporary root, a full reboot loses root"
                + " until you obtain it again. A KernelSU soft reboot restarts Android's apps and"
                + " services while the kernel and root stay, which loads Vector hooks (the display"
                + " and Google integrations). It's also in the side bar, so you can change several"
                + " settings first and soft reboot once.\n\n"
                + "Changes that depend on a kernel module or a native service starting (the Wi-Fi"
                + " driver and 6 GHz capability, MMAP audio) aren't confirmed to apply on a soft"
                + " reboot.",
            "Ember 不会主动发起完整重启（临时 Root 下完整重启会丢 Root）。KernelSU 软重启仅重启 Android 应用与系统服务，内核和 Root 保持在线，足以加载 Vector 钩子（刷新率与 Google 集成）。侧边栏随时可点软重启，方便先改完多项设置再一次性重启。\n\n"
                + "依赖内核模块或底层服务重启的变更（如 Wi-Fi 驱动、6 GHz 频段、MMAP 低延迟音频）不一定在软重启后生效。"));
    Views.callout(
        reboot,
        Views.Tone.WARNING,
        null,
        I18n.t(
            "Don't soft reboot right after a failed driver or Wi-Fi configuration change. Check"
                + " backups first.",
            "如果驱动或 Wi-Fi 配置变更失败，请勿立即软重启，先在上方检查备份与中断标记。"));
    SoftReboot.button(Views.actions(reboot), h, null);
    return Views.scroll(l);
  }
}

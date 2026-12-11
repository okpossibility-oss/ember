// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.audio;

import android.content.Context;
import android.text.InputType;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * The LHDC card on the Audio page. Choices are collected locally and written in one confirmed save,
 * so several headphones can be added before Bluetooth has to be restarted once.
 */
final class LhdcSection {
  private LhdcSection() {}

  static void add(LinearLayout page, Context c, FeatureHost h) {
    LhdcRepository repo = new LhdcRepository(new AndroidAssets(c), h.root());
    LinearLayout card = Views.fixCard(page, AudioFeature.LHDC);
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(LinearLayout.VERTICAL);
    card.addView(body);
    Runnable[] read = new Runnable[1];
    read[0] =
        () ->
            h.task(
                I18n.t("Reading LHDC allowlist", "正在读取 LHDC 白名单"),
                repo::read,
                s -> render(body, s, new TreeSet<>(s.prefixes), repo, h, read[0]));
    read[0].run();
  }

  private static void render(
      LinearLayout body,
      LhdcRepository.State s,
      Set<String> draft,
      LhdcRepository repo,
      FeatureHost h,
      Runnable reload) {
    Context c = body.getContext();
    body.removeAllViews();
    Runnable redraw = () -> render(body, s, draft, repo, h, reload);
    boolean changed = !draft.equals(new TreeSet<>(s.prefixes));

    boolean active = s.active();
    Views.statusRow(
        body,
        I18n.t("Allowlist in use", "白名单状态"),
        s.prefixes.isEmpty() ? Boolean.FALSE : active ? Boolean.TRUE : null,
        s.prefixes.isEmpty()
            ? I18n.t("OFF", "已关闭")
            : active
                ? I18n.t("ON · " + s.prefixes.size() + " prefix(es)", "已开启 · " + s.prefixes.size() + " 个前缀")
                : I18n.t("Saved, not active", "已保存，未激活"));
    if (!s.prefixes.isEmpty() && !active)
      Views.caption(
          body,
          I18n.t(
              "Last result: " + s.status + ". Save again to reapply.",
              "上次状态：" + s.status + "。请重新保存以再次应用。"));
    boolean lhdc = s.codec.toUpperCase(java.util.Locale.ROOT).startsWith("LHDC");
    Views.statusRow(
        body,
        I18n.t("Codec in use now", "当前音频编码"),
        s.codec.isEmpty() ? null : lhdc,
        s.codec.isEmpty() ? I18n.t("Nothing connected", "未连接设备") : s.codec);
    Views.caption(
        body,
        I18n.t(
            "Read from Android's Bluetooth service, not from Ember's settings.",
            "实时读取自 Android 蓝牙服务，而非仅展示 Ember 设置。"));

    if (s.moduleBlocks())
      Views.callout(
          body,
          Views.Tone.WARNING,
          I18n.t("The LHDC Allowlist module is enabled", "检测到旧版 LHDC 白名单模块已启用"),
          I18n.t(
              "Ember won't change the list while the separate KernelSU module manages it. Import"
                  + " its addresses below, then turn the module off in KernelSU → Modules and save"
                  + " here. Ember doesn't remove other modules.",
              "当独立的 KernelSU LHDC 模块仍在接管时，Ember 不会改动列表。请先在下方导入其地址，再在 KernelSU → 模块中关闭旧模块后保存。Ember 不会自动删除其他模块。"));
    else if (s.mount.equals("module"))
      Views.callout(
          body,
          Views.Tone.INFO,
          null,
          I18n.t(
              "The old LHDC module's list is still mounted from before. Saving here replaces it"
                  + " with Ember's; no reboot needed.",
              "旧 LHDC 模块的列表仍处于挂载状态。在此保存即可直接替换为 Ember 的配置，无需重启。"));
    else if (s.mount.equals("other"))
      Views.callout(
          body,
          Views.Tone.WARNING,
          I18n.t("Another tool's list is mounted", "检测到其他工具挂载了蓝牙互操作列表"),
          I18n.t(
              "Something other than Ember or the old LHDC module has replaced the Bluetooth interop"
                  + " list. Ember won't change it until that tool is turned off and a soft reboot"
                  + " clears its mount.",
              "蓝牙互操作列表正被其他工具覆盖。请先关闭该工具并软重启清除挂载后，再由 Ember 管理。"));

    if (!s.modulePrefixes.isEmpty() && !draft.containsAll(s.modulePrefixes))
      Views.button(
          Views.actions(body),
          I18n.t(
              "Import " + s.modulePrefixes.size() + " from the old LHDC module",
              "从旧 LHDC 模块导入 " + s.modulePrefixes.size() + " 个前缀"),
          () -> {
            draft.addAll(s.modulePrefixes);
            redraw.run();
          });

    Views.divider(body);
    Views.heading(body, I18n.t("Paired devices", "已配对设备"));
    if (s.paired.isEmpty())
      Views.caption(body, I18n.t("No paired Bluetooth devices found.", "未发现已配对的蓝牙设备。"));
    for (LhdcRepository.Device d : s.paired) {
      boolean on = draft.contains(d.prefix);
      Views.statusRow(body, d.name + " · " + d.prefix, on, on ? "LHDC" : "—");
      Views.button(
          Views.actions(body),
          (on ? I18n.t("Remove ", "移除 ") : I18n.t("Add ", "添加 ")) + d.name,
          () -> {
            if (on) draft.remove(d.prefix);
            else draft.add(d.prefix);
            redraw.run();
          });
    }

    Views.heading(body, I18n.t("Other prefixes", "自定义前缀"));
    Set<String> pairedPrefixes = new HashSet<>();
    for (LhdcRepository.Device d : s.paired) pairedPrefixes.add(d.prefix);
    for (String p : draft)
      if (!pairedPrefixes.contains(p)) {
        Views.statusRow(body, p, true, "LHDC");
        Views.button(
            Views.actions(body),
            I18n.t("Remove ", "移除 ") + p,
            () -> {
              draft.remove(p);
              redraw.run();
            });
      }
    EditText input = new EditText(c);
    input.setHint(I18n.t("First three bytes, e.g. 40:ed:98", "输入前 3 字节 MAC 前缀，例如 40:ed:98"));
    input.setSingleLine(true);
    input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    input.setTextColor(Views.color(c, dev.mokomis.oppopilot.core.R.color.op_text));
    input.setHintTextColor(Views.color(c, dev.mokomis.oppopilot.core.R.color.op_text_muted));
    body.addView(input);
    Views.button(
        Views.actions(body),
        I18n.t("Add prefix", "添加前缀"),
        () -> {
          try {
            draft.add(LhdcRepository.prefix(input.getText().toString()));
            redraw.run();
          } catch (IllegalArgumentException e) {
            h.message(e.getMessage());
          }
        });

    Views.divider(body);
    LinearLayout actions = Views.actions(body);
    if (changed)
      Views.primaryButton(
          actions,
          draft.isEmpty() ? I18n.t("Remove allowlist…", "移除白名单…") : I18n.t("Save and apply…", "保存并应用…"),
          () ->
              h.confirm(
                  draft.isEmpty()
                      ? I18n.t("Remove the LHDC allowlist?", "移除 LHDC 白名单？")
                      : I18n.t("Apply this LHDC allowlist?", "应用此 LHDC 白名单？"),
                  draft.isEmpty()
                      ? I18n.t(
                          "The stock interop list is used again and the startup helper is removed.",
                          "将恢复系统原厂互操作列表并移除开机脚本。")
                      : I18n.t("Prefixes: ", "前缀列表：")
                          + String.join(", ", draft)
                          + I18n.t(
                              "\n\nThe list is rebuilt from the stock file and mounted now, and a"
                                  + " startup helper reapplies it. Turn Bluetooth off and on"
                                  + " afterwards.",
                              "\n\n将基于原厂文件重建列表并立即挂载，同时安装开机脚本以持久生效。完成后请开关一次蓝牙。"),
                  draft.isEmpty() ? I18n.t("Remove", "移除") : I18n.t("Apply", "应用"),
                  () ->
                      h.task(
                          I18n.t("Saving LHDC allowlist", "正在保存 LHDC 白名单"),
                          () -> repo.save(draft),
                          msg ->
                              h.confirm(
                                  I18n.t("Restart Bluetooth now?", "现在重启蓝牙？"),
                                  I18n.t(
                                      "Bluetooth reads the list when it starts. Restarting it now"
                                          + " disconnects your headphones for a few seconds; they"
                                          + " reconnect on their own.",
                                      "蓝牙服务在启动时读取该列表。现在重启蓝牙会使耳机断开数秒后自动重连。"),
                                  I18n.t("Restart", "重启蓝牙"),
                                  () -> restart(repo, h, reload)))));
    if (changed)
      Views.button(
          actions,
          I18n.t("Discard changes", "放弃更改"),
          () -> {
            draft.clear();
            draft.addAll(s.prefixes);
            redraw.run();
          });
    if (!changed && !s.prefixes.isEmpty())
      Views.button(
          actions,
          I18n.t("Restart Bluetooth…", "重启蓝牙…"),
          () ->
              h.confirm(
                  I18n.t("Restart Bluetooth?", "重启蓝牙？"),
                  I18n.t(
                      "Turns Bluetooth off and on so it reads the list again, then shows the codec"
                          + " in use. Headphones disconnect for a few seconds.",
                      "关闭再重新开启蓝牙以重新加载白名单，并刷新当前编解码器。耳机将短暂断开数秒。"),
                  I18n.t("Restart", "重启蓝牙"),
                  () -> restart(repo, h, reload)));
    if (!changed && (!s.prefixes.isEmpty() || s.helper))
      Views.dangerButton(
          actions,
          I18n.t("Remove allowlist…", "移除白名单…"),
          () ->
              h.confirm(
                  I18n.t("Remove the LHDC allowlist?", "移除 LHDC 白名单？"),
                  I18n.t(
                      "The stock interop list is used again and the startup helper is removed. Turn"
                          + " Bluetooth off and on afterwards.",
                      "将恢复原厂互操作列表并移除开机脚本，完成后请开关一次蓝牙。"),
                  I18n.t("Remove", "移除"),
                  () ->
                      h.task(
                          I18n.t("Removing LHDC allowlist", "正在移除 LHDC 白名单"),
                          repo::remove,
                          msg -> {
                            h.message(msg);
                            reload.run();
                          })));
  }

  private static void restart(LhdcRepository repo, FeatureHost h, Runnable reload) {
    h.task(
        I18n.t("Restarting Bluetooth", "正在重启蓝牙"),
        repo::restartBluetooth,
        msg -> {
          h.message(msg);
          reload.run();
        });
  }
}

// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.audio;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class AudioFeature implements Feature {
  public static final Fix LOW_LATENCY =
      new Fix(
          "audio.lowlatency",
          "Low-latency audio",
          "ColorOS only lets apps on its allowlists use Android's fast audio paths; everything"
              + " else gets extra delay.",
          "Android has two fast ways to play sound: the raw path (a fast mixer with small"
              + " buffers) and MMAP (the app writes almost directly to the audio hardware). On this"
              + " tablet the ColorOS audio policy only grants them to apps on two vendor"
              + " allowlists. Every other app goes through the normal buffered path, which adds"
              + " delay that you notice in game streaming and music apps.",
          "For each app you switch on, Ember adds it to both allowlists in an override of the"
              + " vendor policy. Every other entry is kept, including existing Punktfunk entries,"
              + " and the original file from before any audio manager is preserved so it can be"
              + " restored exactly.",
          "This makes an app eligible; the app still has to ask for a fast path itself. Saving"
              + " interrupts sound for a moment while audio restarts. Raw changes apply right"
              + " away; MMAP changes need a reboot.")
          .zh(
              "低延迟音频",
              "ColorOS 仅允许白名单内的应用走 Android 低延迟音频通道，其余应用会产生额外延迟。",
              "Android 提供两条低延迟音频通道：Raw 快速混音通道与 MMAP 直写硬件通道。在此平板上，ColorOS 音频策略仅将这两条通道授予两条厂商白名单内的应用，其他应用只能走普通缓冲通道，在游戏串流和音乐应用中会带来明显声音延迟。",
              "对你开启的每个应用，Ember 会将其添加到覆写音频策略的两条白名单中，并完整保留其他原有条目（包括已有的 Punktfunk 条目）以及初始原厂备份，随时可以精确还原。",
              "这只是授予应用使用低延迟通道的资格，应用本身也需请求快速通道。保存时音频服务会重启导致声音短暂中断；Raw 立即生效，MMAP 需重启后生效。");

  public static final Fix LHDC =
      new Fix(
          "audio.lhdc",
          "LHDC for your Bluetooth headphones",
          "ColorOS only offers the LHDC codec to headphones on its own list, so others fall back to"
              + " a lower-quality codec.",
          "ColorOS's Bluetooth stack enables LHDC v3 only for devices whose address appears in the"
              + " [OplusA2dpEnableLhdcV3Codec] section of its interop list. Headphones that"
              + " support LHDC but aren't listed connect with AAC or SBC instead.",
          "Ember rebuilds the interop list from the stock file with the address prefixes you choose"
              + " (the first three bytes, which identify the maker), and mounts it over the stock"
              + " file. Nothing on the system partition is modified. It's applied when you save,"
              + " and again at startup by a small helper.",
          "A prefix covers every device from that maker that uses it. The headphones must support"
              + " LHDC themselves. Turn Bluetooth off and on after saving; check the codec in"
              + " Developer options while connected. Audio quality hasn't been measured.")
          .zh(
              "蓝牙耳机 LHDC 白名单",
              "ColorOS 仅对官方列表内的耳机开放 LHDC 编码，其余耳机只能退回低规格编码。",
              "ColorOS 蓝牙协议栈仅对出现在互操作配置 [OplusA2dpEnableLhdcV3Codec] 列表中的设备启用 LHDC v3。支持 LHDC 但不在列表中的耳机只能以 AAC 或 SBC 连接。",
              "Ember 基于原厂互操作列表加入你选择的 MAC 地址前缀（前 3 字节厂商标识），并通过挂载覆盖原文件，不会修改系统分区。保存时立即生效，并由开机脚本自动重新挂载。",
              "单个前缀会匹配该厂商同前缀的所有设备，且耳机本身必须支持 LHDC。保存后请开关一次蓝牙，并在开发者选项中确认当前编解码器。");

  public String id() {
    return "audio";
  }

  public String title() {
    return I18n.t("Audio", "音频");
  }

  public String description() {
    return I18n.t(
        "Low-latency audio paths for the apps you choose, and LHDC for your headphones.",
        "为指定应用开启低延迟音频通道，并为蓝牙耳机解锁 LHDC。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_audio;
  }

  public List<Fix> fixes() {
    return Arrays.asList(LOW_LATENCY, LHDC);
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) {
    return Arrays.asList(
        DashboardControl.link(
                I18n.t("Low-latency audio", "低延迟音频"),
                I18n.t("Switched on per app; there's no global override.", "按应用单独开启，无全局强制开关。"),
                "apps")
            .fixes(LOW_LATENCY),
        new DashboardControl(
                I18n.t("LHDC allowlist", "LHDC 白名单"),
                I18n.t("Chosen Bluetooth headphones, set on the Audio page", "在「音频」页选择要解锁 LHDC 的蓝牙耳机"),
                I18n.t("Per-device list", "按设备列表"),
                null,
                "audio",
                "",
                "",
                null)
            .fixes(LHDC));
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    AudioRepository repo = new AudioRepository(h.root());
    LinearLayout state = new LinearLayout(c);
    state.setOrientation(LinearLayout.VERTICAL);
    Runnable read =
        () ->
            h.task(
                I18n.t("Reading audio policy", "正在读取音频策略"),
                () -> {
                  repo.load();
                  return repo.description();
                },
                d -> {
                  state.removeAllViews();
                  boolean stock = d.startsWith("Stock");
                  Views.statusRow(
                      state,
                      I18n.t("Policy in use", "当前策略"),
                      null,
                      stock ? I18n.t("Stock", "系统原厂") : I18n.t("Ember override", "Ember 覆写"));
                  Views.caption(state, I18n.translateDynamic(d) + I18n.t(".", "。"));
                });
    Views.header(l, title(), description(), read);
    LinearLayout card = Views.fixCard(l, LOW_LATENCY);
    card.addView(state);
    Views.primaryButton(
        Views.actions(card), I18n.t("Choose apps", "选择应用"), () -> h.openFeature("apps"));

    LhdcSection.add(l, c, h);

    LinearLayout undo = Views.card(l);
    Views.title(undo, I18n.t("Undo low-latency audio changes", "撤销低延迟音频修改"));
    Views.heading(undo, I18n.t("Restore the original file", "恢复原始备份文件"));
    Views.body(
        undo,
        I18n.t(
            "Puts back the override exactly as it was before any audio manager changed it,"
                + " removing every per-app change. Refused if something else has edited the file"
                + " since.",
            "将覆写文件精确恢复到任何音频管理工具修改前的初始状态，清除所有分应用设置。若文件被其他工具改动过则会拒绝覆盖。"));
    Views.dangerButton(
        Views.actions(undo),
        I18n.t("Restore original…", "恢复原始备份…"),
        () ->
            h.confirm(
                I18n.t("Restore the original audio file?", "恢复原始音频配置文件？"),
                I18n.t(
                    "All per-app low-latency choices are undone. Sound stops for a moment while"
                        + " audio restarts; MMAP changes take effect after a reboot.",
                    "所有应用的低延迟音频设置都会被撤销。音频重启时声音会短暂中断；MMAP 变更需重启后生效。"),
                I18n.t("Restore", "恢复"),
                () ->
                    h.task(
                        I18n.t("Restoring original audio file", "正在恢复原始音频文件"),
                        () -> {
                          repo.load();
                          repo.restoreOriginal();
                          return "";
                        },
                        r -> {
                          h.message(
                              I18n.t(
                                  "Original restored. MMAP changes take effect after reboot.",
                                  "已恢复原始备份，MMAP 变更将在重启后生效。"));
                          read.run();
                        })));
    Views.divider(undo);
    Views.heading(undo, I18n.t("Return to stock audio", "恢复系统原厂音频"));
    Views.body(
        undo,
        I18n.t(
            "Removes the override completely, but only if none existed before the first audio"
                + " manager. Your earlier Punktfunk override is protected and is never deleted.",
            "彻底移除覆写文件（仅当首次修改前原本无覆写文件时允许）。原有 Punktfunk 覆写配置受到保护，不会被删除。"));
    Views.dangerButton(
        Views.actions(undo),
        I18n.t("Return to stock…", "恢复原厂音频…"),
        () ->
            h.confirm(
                I18n.t("Return to stock audio?", "恢复为系统原厂音频策略？"),
                I18n.t(
                    "The vendor policy is used again. Sound stops for a moment while audio"
                        + " restarts.",
                    "将重新使用厂商默认音频策略。音频重启时声音会短暂中断。"),
                I18n.t("Return to stock", "恢复原厂"),
                () ->
                    h.task(
                        I18n.t("Returning to stock audio", "正在恢复原厂音频"),
                        () -> {
                          repo.load();
                          repo.restoreStock();
                          return "";
                        },
                        r -> {
                          h.message(
                              I18n.t(
                                  "Stock restored. MMAP changes take effect after reboot.",
                                  "已恢复原厂策略，MMAP 变更将在重启后生效。"));
                          read.run();
                        })));
    read.run();
    return Views.scroll(l);
  }
}

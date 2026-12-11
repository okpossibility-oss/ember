// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.updates;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * Blocks ColorOS system (firmware) updates by disabling OPPO's update app. Ember's fixes, and a
 * temporary root, are tied to one firmware build; an OTA would replace it.
 */
public final class UpdatesFeature implements Feature {
  static final String OTA = "com.oplus.ota";
  static final String RECORD = "/data/adb/oppopilot/updates/disabled";

  static final Fix BLOCK =
      new Fix(
          "updates.block",
          "Block system updates",
          "A ColorOS update replaces the firmware build that Ember's fixes and the temporary root"
              + " depend on.",
          "Ember's Wi-Fi driver patch only fits one firmware build's driver, its hooks look for"
              + " that build's internal code, and the temporary root method may not survive an"
              + " update. ColorOS downloads and offers updates on its own.",
          "Disables OPPO's system update app (" + OTA + ") for your user with Android's package"
              + " manager, and checks it stayed disabled. Nothing is uninstalled. Turning this off"
              + " re-enables it.",
          "Security patches stop arriving while this is on. Apps from the store still update."
              + " Other OPPO updaters for apps, carrier settings and feature configs are left"
              + " alone.")
          .zh(
              "拦截系统更新",
              "ColorOS 系统更新会覆盖 Ember 与 Root 所依赖的固件版本。",
              "Ember 的 Wi-Fi 驱动补丁、内部类钩子以及临时 Root 漏洞都依赖特定固件版本，ColorOS 会在后台自动检测并推送 OTA 更新。",
              "通过 Android 包管理器为当前用户禁用 OPPO 系统更新应用（"
                  + OTA
                  + "），并核验保持禁用状态。不会卸载任何文件，随时可重新启用。",
              "启用期间不会再收到系统安全补丁；应用商店更新不受影响，其他 OPPO 应用/运营商配置组件保持不动。");

  static final Fix APP =
      new Fix(
          "updates.app",
          "Update Ember from GitHub",
          "Ember isn't on an app store, so updates mean fetching and installing the APK by hand.",
          "New Ember releases are published on GitHub. Without this you'd download each APK and"
              + " install it yourself.",
          "Ember checks its GitHub releases and installs a newer one in place using root. It installs"
              + " only an APK that matches the release's published SHA-256 and is signed by the same"
              + " key as the copy you're running, so a tampered or foreign APK is refused.",
          "Downloads from github.com only. Never downgrades, and asks before installing. Ember"
              + " briefly closes while it updates.")
          .zh(
              "从 GitHub 更新 Ember",
              "Ember 未上架应用商店，默认需要手动下载 APK 覆盖安装。",
              "新版 Ember 发布在 GitHub 上，没有应用内更新就需要每次自行去网页下载安装。",
              "Ember 会检查 GitHub Releases 并通过 Root 原地更新，且严格校验 SHA-256 与同源签名证书，拒绝任何篡改或不同签名的包。",
              "仅从 github.com 下载，永不降级，安装前会弹窗确认，更新时应用会短暂关闭。");

  public String id() {
    return "updates";
  }

  public String title() {
    return I18n.t("Updates", "更新");
  }

  public String description() {
    return I18n.t(
        "Keep ColorOS on this firmware build, and update Ember itself.",
        "防止 ColorOS 自动升级固件，以及检查 Ember 自身更新。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_updates;
  }

  public List<Fix> fixes() {
    return Arrays.asList(BLOCK, APP);
  }

  static PackageSwitch ota(RootExecutor root) {
    return new PackageSwitch(root, RECORD, OTA);
  }

  /** Blocks (disables the update app) or allows (re-enables it, however it was disabled). */
  static String set(RootExecutor root, boolean block) throws Exception {
    PackageSwitch s = ota(root);
    root.run(
        Shell.guard()
            + Shell.lock("updates")
            + (block ? s.disableScript() : s.enableScript(true))
            + "echo ok\n");
    return block
        ? I18n.t(
            "System updates blocked: the ColorOS update app is disabled.",
            "已拦截系统更新：ColorOS 软件更新应用已禁用。")
        : I18n.t(
            "System updates allowed again: the ColorOS update app is enabled.",
            "已允许系统更新：ColorOS 软件更新应用已重新启用。");
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    PackageSwitch.State s = ota(h.root()).read();
    String state = s.states.get(OTA);
    return Collections.singletonList(
        new DashboardControl(
                I18n.t("Block system updates", "拦截系统更新"),
                I18n.t("Keeps ColorOS on this firmware build", "保持 ColorOS 停留在当前固件版本"),
                state.equals("absent")
                    ? I18n.t("Update app not found", "未找到系统更新应用")
                    : I18n.t("ColorOS update app " + state, "系统更新应用：" + I18n.statusToken(state)),
                state.equals("absent") ? null : s.allDisabled(),
                "updates",
                I18n.t(
                    "The ColorOS update app is disabled, so no system updates are offered or"
                        + " installed.",
                    "将禁用 ColorOS 系统更新应用，不再检测或安装 OTA 更新。"),
                I18n.t(
                    "The ColorOS update app is enabled again and can offer updates. Installing one"
                        + " would replace the firmware build Ember was made for.",
                    "将重新启用 ColorOS 系统更新应用。注意：安装系统 OTA 会替换固件并可能导致 Root 丢失。"),
                on -> set(h.root(), on))
            .fixes(BLOCK));
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout page = Views.page(c);
    LinearLayout state = new LinearLayout(c);
    state.setOrientation(LinearLayout.VERTICAL);
    Runnable[] read = new Runnable[1];
    read[0] =
        () ->
            h.task(
                I18n.t("Checking system updates", "正在检查系统更新状态"),
                () -> ota(h.root()).read(),
                s -> render(state, s, h, read[0]));
    Views.header(page, title(), description(), read[0]);
    LinearLayout card = Views.fixCard(page, BLOCK);
    card.addView(state);
    read[0].run();

    appUpdateCard(page, c, h);
    return Views.scroll(page);
  }

  /** "Ember app" section: current version, check GitHub, and install a newer release. */
  private void appUpdateCard(LinearLayout page, Context c, FeatureHost h) {
    LinearLayout card = Views.fixCard(page, APP);
    Views.statusRow(card, I18n.t("Installed version", "当前版本"), null, AppUpdater.installedVersion(c));
    LinearLayout box = new LinearLayout(c);
    box.setOrientation(LinearLayout.VERTICAL);
    card.addView(box);
    Views.primaryButton(
        Views.actions(card),
        I18n.t("Check for updates", "检查更新"),
        () ->
            h.task(
                I18n.t("Checking GitHub for updates", "正在检查 GitHub 更新"),
                () -> AppUpdater.refresh(c),
                r -> renderApp(c, h, box, r)));
  }

  private void renderApp(Context c, FeatureHost h, LinearLayout box, AppUpdate.Release r) {
    box.removeAllViews();
    if (r == null) {
      Views.caption(
          box,
          I18n.t(
              "Couldn't read a release from GitHub. Try again later.",
              "无法从 GitHub 读取发布信息，请稍后再试。"));
      return;
    }
    if (!AppUpdate.isNewer(AppUpdater.installedVersion(c), r.versionName)) {
      Views.statusRow(
          box,
          I18n.t("Latest release", "最新版本"),
          Boolean.TRUE,
          r.versionName + I18n.t(" · up to date", " · 已是最新"));
      return;
    }
    Views.statusRow(
        box,
        I18n.t("Latest release", "最新版本"),
        Boolean.FALSE,
        r.versionName + I18n.t(" · update available", " · 有新版本"));
    if (!r.notes.isEmpty()) {
      LinearLayout more =
          Views.disclosure(
              box,
              I18n.t("What's new in ", "更新日志：") + r.versionName,
              "updates.app.notes",
              true);
      Views.output(more, r.notes);
    }
    Views.primaryButton(
        Views.actions(box),
        I18n.t("Download & install " + r.versionName + "…", "下载并安装 " + r.versionName + "…"),
        () ->
            h.confirm(
                I18n.t("Install Ember " + r.versionName + "?", "安装 Ember " + r.versionName + "？"),
                I18n.t(
                    "Ember downloads this release from GitHub, checks its checksum and that it's"
                        + " signed with the same key as your copy, then installs it over the"
                        + " current version. Ember briefly closes. Your settings and root helpers"
                        + " are kept.",
                    "Ember 将从 GitHub 下载此版本，校验哈希和签名一致后覆盖安装。期间应用会短暂关闭，原有设置和 Root 辅助脚本会保留。"),
                I18n.t("Install", "安装"),
                () ->
                    h.task(
                        I18n.t("Downloading and installing ", "正在下载并安装 ") + r.versionName,
                        () -> AppUpdater.downloadAndInstall(c, h.root(), r),
                        h::message)));
  }

  private static void render(LinearLayout box, PackageSwitch.State s, FeatureHost h, Runnable refresh) {
    box.removeAllViews();
    String state = s.states.get(OTA);
    if (state.equals("absent")) {
      Views.statusRow(
          box, I18n.t("ColorOS update app", "ColorOS 系统更新应用"), null, I18n.t("Not installed", "未安装"));
      return;
    }
    boolean blocked = state.equals("disabled");
    Views.statusRow(
        box,
        I18n.t("System updates", "系统更新状态"),
        blocked ? Boolean.FALSE : Boolean.TRUE,
        blocked ? I18n.t("Blocked", "已拦截") : I18n.t("Allowed", "允许更新"));
    if (blocked && !s.ours.contains(OTA))
      Views.caption(
          box,
          I18n.t(
              "The update app was disabled outside Ember. Allowing updates re-enables it.",
              "系统更新应用是在 Ember 外部被禁用的，点击「允许更新」会将其重新启用。"));
    Runnable change =
        () ->
            h.confirm(
                blocked
                    ? I18n.t("Allow system updates?", "允许系统更新？")
                    : I18n.t("Block system updates?", "拦截系统更新？"),
                blocked
                    ? I18n.t(
                        "Re-enables the ColorOS update app. It may offer an update; installing one"
                            + " replaces the firmware build Ember's fixes and the Wi-Fi driver"
                            + " patch were made for.",
                        "将重新启用 ColorOS 系统更新应用。注意：直接安装 OTA 会覆盖固件并可能导致 Root 丢失。")
                    : I18n.t(
                        "Disables the ColorOS update app for your user. Security patches stop"
                            + " arriving until you allow updates again. Nothing is uninstalled.",
                        "将为当前用户禁用 ColorOS 系统更新应用，在重新允许前不会收到系统更新，不会卸载任何文件。"),
                blocked ? I18n.t("Allow", "允许") : I18n.t("Block", "拦截"),
                () ->
                    h.task(
                        blocked
                            ? I18n.t("Allowing updates", "正在恢复系统更新")
                            : I18n.t("Blocking updates", "正在拦截系统更新"),
                        () -> set(h.root(), !blocked),
                        r -> {
                          h.message(r);
                          refresh.run();
                        }));
    if (blocked) Views.button(Views.actions(box), I18n.t("Allow updates…", "允许更新…"), change);
    else Views.primaryButton(Views.actions(box), I18n.t("Block updates…", "拦截更新…"), change);
  }
}

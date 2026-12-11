// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.core.R.color;
import java.util.*;

/** Feature-owned controls are composed here; device commands stay in feature modules. */
final class OverviewFeature implements Feature {
  public String id() {
    return "overview";
  }

  public String title() {
    return I18n.t("Dashboard", "总览");
  }

  public String description() {
    return I18n.t("Every fix and whether it is active right now.", "查看所有修复项及其当前启用状态。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_overview;
  }

  public View createPage(Context c, FeatureHost h) {
    return new Page(c, h).view();
  }

  /** One feature's controls, or a marker that its state could not be read. */
  private static final class Section {
    final Feature feature;
    final List<DashboardControl> controls;
    final boolean failed;

    Section(Feature feature, List<DashboardControl> controls, boolean failed) {
      this.feature = feature;
      this.controls = controls;
      this.failed = failed;
    }
  }

  private static final class Page {
    final Context c;
    final FeatureHost h;
    final LinearLayout root, banner, summary, sections;

    Page(Context c, FeatureHost h) {
      this.c = c;
      this.h = h;
      root = Views.page(c);
      Views.header(
          root,
          I18n.t("Dashboard", "总览"),
          I18n.t(
              "What each fix is doing on this tablet right now. Nothing changes until you confirm.",
              "这里展示各修复项在平板上的实时状态。未经你确认，不会修改任何设置。"),
          this::refresh);
      banner = new LinearLayout(c);
      banner.setOrientation(LinearLayout.VERTICAL);
      root.addView(banner, new LinearLayout.LayoutParams(-1, -2));
      summary = new LinearLayout(c);
      root.addView(summary, new LinearLayout.LayoutParams(-1, -2));
      sections = new LinearLayout(c);
      sections.setOrientation(LinearLayout.VERTICAL);
      root.addView(sections);
    }

    View view() {
      View view = Views.scroll(root);
      refresh();
      checkForUpdateInBackground();
      return view;
    }

    void refresh() {
      h.task(I18n.t("Reading device status", "正在读取设备状态"), this::read, this::render);
    }

    /**
     * Refreshes the update cache off the blocking dashboard task, then redraws just the banner. The
     * network call (throttled to once a day) must never sit inside "Reading device status".
     */
    void checkForUpdateInBackground() {
      Thread t =
          new Thread(
              () -> {
                dev.mokomis.oppopilot.updates.AppUpdater.maybeRefresh(c);
                banner.post(this::renderUpdateBanner);
              });
      t.setDaemon(true);
      t.start();
    }

    List<Section> read() {
      List<Section> found = new ArrayList<>();
      for (Feature feature : FeatureRegistry.all()) {
        try {
          List<DashboardControl> controls = feature.dashboard(c, h);
          if (!controls.isEmpty()) found.add(new Section(feature, controls, false));
        } catch (Exception e) {
          found.add(
              new Section(
                  feature,
                  Collections.singletonList(
                      new DashboardControl(
                          feature.title(),
                          I18n.t(
                              "Its status couldn't be read. Open the page to check root access and"
                                  + " compatibility.",
                              "无法读取当前状态。请进入该页面检查 Root 权限和系统兼容性。"),
                          I18n.t("Status unavailable", "状态不可用"),
                          null,
                          feature.id(),
                          "",
                          "",
                          null)),
                  true));
        }
      }
      return found;
    }

    void render(List<Section> found) {
      int active = 0, off = 0, unknown = 0;
      for (Section s : found)
        for (DashboardControl d : s.controls) {
          if (d.enabled == null) {
            if (d.change != null || s.failed) unknown++;
          } else if (d.enabled) active++;
          else off++;
        }
      summary.removeAllViews();
      summary.setOrientation(LinearLayout.HORIZONTAL);
      stat(String.valueOf(active), I18n.t("Active", "已启用"), color.op_success);
      stat(String.valueOf(off), I18n.t("Off", "已关闭"), color.op_danger);
      stat(String.valueOf(unknown), I18n.t("Unknown", "未知"), color.op_text_secondary);
      sections.removeAllViews();
      for (Section s : found) section(s);
      renderUpdateBanner();
    }

    /** Dismissible "update available" notice at the top of the dashboard. */
    void renderUpdateBanner() {
      banner.removeAllViews();
      dev.mokomis.oppopilot.core.AppUpdate.Release r =
          dev.mokomis.oppopilot.updates.AppUpdater.availableUpdate(c);
      if (r == null) return;
      Views.callout(
          banner,
          Views.Tone.INFO,
          I18n.t("Update available: Ember ", "发现新版本：Ember ") + r.versionName,
          I18n.t(
              "A newer Ember release is on GitHub. Updating installs it in place, verified against"
                  + " its checksum and signing key.",
              "GitHub 上已发布新版 Ember。更新时会校验 SHA-256 与签名后覆盖安装。"));
      LinearLayout actions = Views.actions(banner);
      Views.primaryButton(
          actions,
          I18n.t("Update…", "更新…"),
          () ->
              h.confirm(
                  I18n.t("Install Ember " + r.versionName + "?", "安装 Ember " + r.versionName + "？"),
                  I18n.t(
                      "Ember downloads this release from GitHub, checks its checksum and that it's"
                          + " signed with the same key as your copy, then installs it over the"
                          + " current version. Ember briefly closes. Your settings and root helpers"
                          + " are kept.",
                      "Ember 将从 GitHub 下载此版本，校验哈希和签名一致后直接覆盖安装。安装期间应用会短暂关闭，原有设置和 Root 辅助脚本都会保留。"),
                  I18n.t("Install", "安装"),
                  () ->
                      h.task(
                          I18n.t("Downloading and installing ", "正在下载并安装 ") + r.versionName,
                          () -> dev.mokomis.oppopilot.updates.AppUpdater.downloadAndInstall(c, h.root(), r),
                          h::message)));
      Views.button(
          actions,
          I18n.t("Dismiss", "忽略"),
          () -> {
            dev.mokomis.oppopilot.updates.AppUpdater.dismiss(c, r.versionName);
            banner.removeAllViews();
          });
    }

    void stat(String value, String label, int tone) {
      LinearLayout box = new LinearLayout(c);
      box.setOrientation(LinearLayout.VERTICAL);
      GradientDrawable bg = Views.rounded(c, c.getColor(color.op_surface), 16);
      bg.setStroke(Views.dp(c, 1), c.getColor(color.op_outline));
      box.setBackground(bg);
      box.setPadding(Views.dp(c, 16), Views.dp(c, 12), Views.dp(c, 16), Views.dp(c, 12));
      TextView number = new TextView(c);
      number.setText(value);
      number.setTextSize(Views.DISPLAY);
      number.setTypeface(Views.medium());
      number.setTextColor(c.getColor(tone));
      box.addView(number);
      TextView name = new TextView(c);
      name.setText(label);
      name.setTextSize(Views.CAPTION);
      name.setTextColor(c.getColor(color.op_text_secondary));
      box.addView(name);
      box.setContentDescription(value + " " + label);
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
      p.setMargins(0, 0, summary.getChildCount() < 2 ? Views.dp(c, 12) : 0, Views.dp(c, 24));
      summary.addView(box, p);
    }

    void section(Section s) {
      LinearLayout head = new LinearLayout(c);
      head.setGravity(Gravity.CENTER_VERTICAL);
      if (s.feature.icon() != 0) {
        ImageView i = Views.icon(c, s.feature.icon(), c.getColor(color.op_primary), 20);
        ((LinearLayout.LayoutParams) i.getLayoutParams()).setMargins(0, 0, Views.dp(c, 10), 0);
        head.addView(i);
      }
      TextView name = new TextView(c);
      name.setText(s.feature.title());
      name.setTextSize(Views.TITLE);
      name.setTypeface(Views.medium());
      name.setTextColor(c.getColor(color.op_text));
      head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
      TextView open = new TextView(c);
      open.setText(I18n.t("Open page", "进入页面"));
      open.setTextSize(Views.CAPTION + 1);
      open.setTypeface(Views.medium());
      open.setTextColor(c.getColor(color.op_primary));
      open.setGravity(Gravity.CENTER);
      open.setMinHeight(Views.dp(c, 48));
      open.setPadding(Views.dp(c, 12), 0, Views.dp(c, 4), 0);
      open.setCompoundDrawablesRelativeWithIntrinsicBounds(
          0, 0, dev.mokomis.oppopilot.core.R.drawable.op_ic_chevron_right, 0);
      open.setCompoundDrawableTintList(ColorStateList.valueOf(c.getColor(color.op_primary)));
      open.setContentDescription(I18n.t("Open ", "打开 ") + s.feature.title());
      open.setOnClickListener(v -> h.openFeature(s.feature.id()));
      head.addView(open);
      LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
      hp.setMargins(0, 0, 0, Views.dp(c, 8));
      sections.addView(head, hp);

      int width = c.getResources().getConfiguration().screenWidthDp - (Views.wide(c) ? 100 : 0);
      int columns = width >= 1000 ? 3 : width >= 560 ? 2 : 1;
      LinearLayout row = null;
      for (int i = 0; i < s.controls.size(); i++) {
        if (i % columns == 0) {
          row = new LinearLayout(c);
          LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
          rp.setMargins(0, 0, 0, Views.dp(c, 12));
          sections.addView(row, rp);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        if (i % columns != columns - 1) p.setMargins(0, 0, Views.dp(c, 12), 0);
        row.addView(card(s.controls.get(i), s.failed), p);
      }
      for (int i = s.controls.size() % columns; i > 0 && i < columns; i++) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1);
        if (i != columns - 1) p.setMargins(0, 0, Views.dp(c, 12), 0);
        row.addView(new View(c), p);
      }
      View gap = new View(c);
      sections.addView(gap, new LinearLayout.LayoutParams(-1, Views.dp(c, 16)));
    }

    View card(DashboardControl item, boolean failed) {
      LinearLayout card = new LinearLayout(c);
      card.setOrientation(LinearLayout.VERTICAL);
      GradientDrawable bg = Views.rounded(c, c.getColor(color.op_surface), 20);
      bg.setStroke(Views.dp(c, 1), c.getColor(color.op_outline));
      card.setBackground(bg);
      card.setPadding(Views.dp(c, 18), Views.dp(c, 16), Views.dp(c, 14), Views.dp(c, 10));

      LinearLayout top = new LinearLayout(c);
      top.setGravity(Gravity.TOP);
      TextView title = new TextView(c);
      title.setText(item.title);
      title.setTextSize(Views.HEADING);
      title.setTypeface(Views.medium());
      title.setTextColor(c.getColor(color.op_text));
      LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
      tp.setMargins(0, 0, Views.dp(c, 10), 0);
      top.addView(title, tp);
      boolean perApp = item.enabled == null && item.change == null && !failed;
      top.addView(
          Views.pill(
              c,
              item.enabled,
              item.enabled != null
                  ? (item.enabled ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"))
                  : perApp ? I18n.t("PER APP", "按应用") : I18n.t("UNKNOWN", "未知")));
      card.addView(top);

      if (item.fix != null) {
        TextView fixes = new TextView(c);
        fixes.setText(I18n.t("Fixes: ", "修复：") + item.fix.displaySummary());
        fixes.setTextSize(Views.CAPTION + 1);
        fixes.setTextColor(c.getColor(color.op_text_secondary));
        fixes.setLineSpacing(0, 1.18f);
        fixes.setPadding(0, Views.dp(c, 8), 0, 0);
        card.addView(fixes);
      }
      TextView detail = new TextView(c);
      detail.setText(item.detail + (item.status.isEmpty() ? "" : "\n" + item.status));
      detail.setTextSize(Views.CAPTION);
      detail.setTextColor(c.getColor(color.op_text_muted));
      detail.setLineSpacing(0, 1.18f);
      detail.setPadding(0, Views.dp(c, 8), 0, 0);
      card.addView(detail, new LinearLayout.LayoutParams(-1, 0, 1));

      LinearLayout footer = new LinearLayout(c);
      footer.setGravity(Gravity.CENTER_VERTICAL);
      footer.setPadding(0, Views.dp(c, 6), 0, 0);
      TextView details = new TextView(c);
      details.setText(
          item.destination.equals("apps") ? I18n.t("Choose apps", "选择应用") : I18n.t("Details", "详情"));
      details.setTextSize(Views.CAPTION + 1);
      details.setTypeface(Views.medium());
      details.setTextColor(c.getColor(color.op_primary));
      details.setMinHeight(Views.dp(c, 48));
      details.setGravity(Gravity.CENTER_VERTICAL);
      details.setPadding(0, 0, Views.dp(c, 16), 0);
      details.setContentDescription(
          (item.destination.equals("apps") ? I18n.t("Choose apps for ", "选择应用：") : I18n.t("Details for ", "查看详情："))
              + item.title);
      details.setOnClickListener(v -> h.openFeature(item.destination));
      footer.addView(details);
      footer.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
      if (item.enabled != null) {
        Switch toggle = new Switch(c);
        toggle.setChecked(item.enabled);
        toggle.setEnabled(item.change != null);
        toggle.setMinHeight(Views.dp(c, 48));
        Views.tint(toggle);
        toggle.setContentDescription(
            item.title + ": " + (item.enabled ? I18n.t("on", "已开启") : I18n.t("off", "已关闭")));
        toggle.setOnClickListener(
            v -> {
              toggle.setChecked(item.enabled);
              boolean target = !item.enabled;
              h.confirm(
                  (target ? I18n.t("Turn on ", "开启 ") : I18n.t("Turn off ", "关闭 "))
                      + item.title
                      + I18n.t("?", "？"),
                  target ? item.onMessage : item.offMessage,
                  target ? I18n.t("Turn on", "开启") : I18n.t("Turn off", "关闭"),
                  () ->
                      h.task(
                          (target ? I18n.t("Turning on ", "正在开启 ") : I18n.t("Turning off ", "正在关闭 "))
                              + item.title,
                          () -> {
                            item.change.set(target);
                            return read();
                          },
                          this::render));
            });
        footer.addView(toggle);
      }
      card.addView(footer);
      return card;
    }
  }
}

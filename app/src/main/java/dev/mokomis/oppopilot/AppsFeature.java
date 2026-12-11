// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import dev.mokomis.oppopilot.audio.AudioFeature;
import dev.mokomis.oppopilot.audio.AudioRepository;
import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.core.R.color;
import dev.mokomis.oppopilot.display.*;
import java.util.*;

/** One catalogue serves all per-package controls; no second app scanner per feature. */
final class AppsFeature implements Feature {
  public String id() {
    return "apps";
  }

  public String title() {
    return I18n.t("Apps", "应用");
  }

  public String description() {
    return I18n.t("Refresh rate and low-latency audio for each app.", "为每个应用单独设置刷新率和低延迟音频。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_apps;
  }

  public View createPage(Context c, FeatureHost host) {
    FrameLayout frame = new FrameLayout(c);
    frame.addView(
        new Page(c, host).view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
    return frame;
  }

  private static final class AppEntry {
    final String label, pkg;
    final Drawable icon;
    int audio = -1, mode;

    AppEntry(String label, String pkg, Drawable icon) {
      this.label = label;
      this.pkg = pkg;
      this.icon = icon;
    }

    boolean customized() {
      return mode != 0 || audio > 0;
    }
  }

  private static String[] rateLabels() {
    return new String[] {I18n.t("Adaptive", "自适应"), "60 Hz", "120 Hz", "144 Hz"};
  }

  private static String[] rateChoices() {
    return new String[] {
      I18n.t("Adaptive — ColorOS decides (default)", "自适应 — 由 ColorOS 自动决定（默认）"),
      I18n.t("60 Hz — lowest power", "60 Hz — 最省电"),
      "120 Hz",
      I18n.t("144 Hz — smoothest, most power", "144 Hz — 最流畅，耗电较高")
    };
  }
  private static final int[] RATE_MODES = {0, 2, 3, 4};

  private static final class Page {
    final Context context;
    final FeatureHost host;
    final AudioRepository audio;
    final DisplayRepository display;
    final LinearLayout view;
    final TextView status;
    final EditText search;
    final Switch customizedOnly;
    final AppAdapter adapter = new AppAdapter();
    final List<AppEntry> apps = new ArrayList<>(), shown = new ArrayList<>();

    Page(Context c, FeatureHost h) {
      context = c;
      host = h;
      audio = new AudioRepository(h.root());
      display = new DisplayRepository(h.root());
      view = Views.page(c);
      view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), 0);
      Views.header(
          view,
          I18n.t("Apps", "应用"),
          I18n.t(
              "Choose a refresh rate and low-latency audio for each app. Only the apps you change"
                  + " are affected.",
              "为单个应用选择屏幕刷新率和低延迟音频，仅对你修改过的应用生效。"),
          this::load);

      LinearLayout tools = new LinearLayout(c);
      tools.setGravity(Gravity.CENTER_VERTICAL);
      search = new EditText(c);
      search.setHint(I18n.t("Search apps", "搜索应用"));
      search.setSingleLine(true);
      search.setTextSize(Views.BODY);
      search.setTextColor(c.getColor(color.op_text));
      search.setHintTextColor(c.getColor(color.op_text_muted));
      search.setBackground(Views.rounded(c, c.getColor(color.op_surface_high), 24));
      search.setPadding(Views.dp(c, 18), 0, Views.dp(c, 18), 0);
      search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
      tools.addView(search, new LinearLayout.LayoutParams(0, Views.dp(c, 48), 1));
      customizedOnly = new Switch(c);
      customizedOnly.setText(I18n.t("Customized only", "仅看已自定义"));
      customizedOnly.setTextSize(Views.CAPTION + 1);
      customizedOnly.setTextColor(c.getColor(color.op_text_secondary));
      customizedOnly.setSwitchPadding(Views.dp(c, 8));
      customizedOnly.setMinHeight(Views.dp(c, 48));
      customizedOnly.setThumbTintList(
          new ColorStateList(
              new int[][] {{android.R.attr.state_checked}, {}},
              new int[] {c.getColor(color.op_primary), c.getColor(color.op_text_muted)}));
      customizedOnly.setOnCheckedChangeListener((b, on) -> filter());
      LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, -2);
      fp.setMargins(Views.dp(c, 16), 0, 0, 0);
      tools.addView(customizedOnly, fp);
      view.addView(tools, new LinearLayout.LayoutParams(-1, -2));

      status = Views.caption(view, I18n.t("Loading installed apps…", "正在加载已安装应用…"));
      status.setPadding(Views.dp(c, 4), Views.dp(c, 10), 0, Views.dp(c, 6));

      ListView list = new ListView(c);
      list.addHeaderView(help(), null, false);
      if (Views.wide(c)) list.addHeaderView(columns(), null, false);
      list.setAdapter(adapter);
      list.setDivider(new android.graphics.drawable.ColorDrawable(c.getColor(color.op_outline)));
      list.setDividerHeight(Math.max(1, Views.dp(c, 1)));
      list.setSelector(new android.graphics.drawable.ColorDrawable(0));
      list.setClipToPadding(false);
      list.setPadding(0, 0, 0, Views.dp(c, 24));
      view.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
      search.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int n, int a) {}

            public void onTextChanged(CharSequence s, int st, int b, int count) {
              filter();
            }

            public void afterTextChanged(Editable e) {}
          });
      load();
    }

    /** Collapsed explanation of both per-app fixes, shown above the list. */
    View help() {
      LinearLayout holder = new LinearLayout(context);
      holder.setOrientation(LinearLayout.VERTICAL);
      holder.setPadding(0, Views.dp(context, 6), 0, 0);
      LinearLayout card = Views.card(holder);
      card.setPadding(Views.dp(context, 18), Views.dp(context, 6), Views.dp(context, 18), 6);
      LinearLayout more =
          Views.disclosure(card, I18n.t("What these settings fix", "这些设置解决什么问题"), "apps.help", false);
      for (Fix fix : new Fix[] {DisplayFeature.REFRESH, AudioFeature.LOW_LATENCY}) {
        Views.heading(more, fix.displayName());
        Views.body(more, fix.displaySummary() + " " + fix.displaySolution());
        Views.caption(more, fix.displayCaveats());
        View gap = new View(context);
        more.addView(gap, new LinearLayout.LayoutParams(-1, Views.dp(context, 10)));
      }
      return holder;
    }

    View columns() {
      LinearLayout row = new LinearLayout(context);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(Views.dp(context, 12), Views.dp(context, 4), Views.dp(context, 12), 8);
      row.addView(columnLabel(I18n.t("App", "应用")), new LinearLayout.LayoutParams(0, -2, 1));
      row.addView(
          columnLabel(I18n.t("Refresh rate", "刷新率")), new LinearLayout.LayoutParams(Views.dp(context, 132), -2));
      TextView a = columnLabel(I18n.t("Low-latency audio", "低延迟音频"));
      a.setGravity(Gravity.END);
      LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(Views.dp(context, 140), -2);
      ap.setMargins(Views.dp(context, 12), 0, 0, 0);
      row.addView(a, ap);
      return row;
    }

    TextView columnLabel(String text) {
      TextView t = new TextView(context);
      t.setText(text.toUpperCase(Locale.ROOT));
      t.setTextSize(12);
      t.setLetterSpacing(0.06f);
      t.setTypeface(Views.medium());
      t.setTextColor(context.getColor(color.op_text_muted));
      return t;
    }

    void load() {
      host.task(
          I18n.t("Loading apps and their rules", "正在加载应用与规则"),
          () -> {
            PackageManager pm = context.getPackageManager();
            List<ResolveInfo> launch =
                pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
            Set<String> seen = new HashSet<>();
            List<AppEntry> found = new ArrayList<>();
            for (ResolveInfo info : launch)
              if (seen.add(info.activityInfo.packageName))
                found.add(
                    new AppEntry(
                        info.loadLabel(pm).toString(),
                        info.activityInfo.packageName,
                        info.loadIcon(pm)));
            found.sort(Comparator.comparing(a -> a.label.toLowerCase(Locale.ROOT)));
            audio.load();
            Map<String, Integer> modes = display.read();
            for (AppEntry entry : found) {
              entry.audio = audio.eligibility(entry.pkg);
              entry.mode = modes.getOrDefault(RefreshRuleKey.propertyFor(entry.pkg), 0);
            }
            return found;
          },
          found -> {
            apps.clear();
            apps.addAll(found);
            filter();
          });
    }

    void filter() {
      String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
      boolean onlyCustomized = customizedOnly.isChecked();
      shown.clear();
      int customized = 0;
      for (AppEntry a : apps) {
        if (a.customized()) customized++;
        if ((a.label + " " + a.pkg).toLowerCase(Locale.ROOT).contains(q)
            && (!onlyCustomized || a.customized())) shown.add(a);
      }
      status.setText(
          I18n.t(
              apps.size()
                  + " apps · "
                  + customized
                  + " customized"
                  + (shown.size() != apps.size() ? " · " + shown.size() + " shown" : ""),
              "共 "
                  + apps.size()
                  + " 个应用 · 已自定义 "
                  + customized
                  + " 个"
                  + (shown.size() != apps.size() ? " · 当前显示 " + shown.size() + " 个" : "")));
      adapter.notifyDataSetChanged();
    }

    void refreshDialog(AppEntry app) {
      int checked = 0;
      for (int i = 0; i < RATE_MODES.length; i++) if (RATE_MODES[i] == app.mode) checked = i;
      int[] choice = {checked};
      new AlertDialog.Builder(context)
          .setTitle(I18n.t("Refresh rate for ", "设置刷新率：") + app.label)
          .setSingleChoiceItems(rateChoices(), checked, (dialog, which) -> choice[0] = which)
          .setNegativeButton(I18n.t("Cancel", "取消"), null)
          .setPositiveButton(
              I18n.t("Save", "保存"),
              (dialog, which) -> {
                int mode = RATE_MODES[choice[0]];
                if (mode == app.mode) return;
                host.task(
                    I18n.t("Saving refresh rate for ", "正在保存刷新率：") + app.label,
                    () -> {
                      List<String> packages = new ArrayList<>();
                      for (AppEntry entry : apps) packages.add(entry.pkg);
                      display.set(app.pkg, mode, packages);
                      return mode;
                    },
                    saved -> {
                      app.mode = saved;
                      filter();
                      host.message(
                          I18n.t(
                              app.label
                                  + ": "
                                  + rate(saved)
                                  + ". Takes effect while Ember's display hook is active.",
                              app.label + "：" + rate(saved) + "。当 Ember 显示钩子激活时生效。"));
                    });
              })
          .show();
    }

    void setAudio(AppEntry app, boolean enabled) {
      host.confirm(
          I18n.t(
              (enabled ? "Allow" : "Stop allowing") + " low-latency audio for " + app.label + "?",
              (enabled ? "允许 " : "取消 ") + app.label + " 使用低延迟音频？"),
          (enabled
                  ? I18n.t(
                      "Adds this app to both ColorOS low-latency audio allowlists. ",
                      "将该应用加入 ColorOS 两条低延迟音频白名单。")
                  : I18n.t(
                      "Removes this app from both ColorOS low-latency audio allowlists. ",
                      "将该应用从 ColorOS 两条低延迟音频白名单中移除。"))
              + I18n.t(
                  "Other apps stay as they are.\n\nSound stops for a moment while audio restarts."
                      + " The MMAP part takes effect after the next reboot.",
                  "其他应用不受影响。\n\n音频服务重启时声音会短暂中断；MMAP 通道变更需重启后生效。"),
          enabled ? I18n.t("Allow", "允许") : I18n.t("Stop allowing", "移除"),
          () ->
              host.task(
                  I18n.t("Saving audio setting for ", "正在保存音频设置：") + app.label,
                  () -> {
                    audio.set(app.pkg, enabled);
                    return audio.eligibility(app.pkg);
                  },
                  saved -> {
                    app.audio = saved;
                    filter();
                    host.message(
                        I18n.t(
                            "Saved. The MMAP part takes effect after the next reboot.",
                            "已保存。MMAP 低延迟部分将在下次重启后生效。"));
                  }));
    }

    final class AppAdapter extends BaseAdapter {
      public int getCount() {
        return shown.size();
      }

      public Object getItem(int n) {
        return shown.get(n);
      }

      public long getItemId(int n) {
        return n;
      }

      public View getView(int n, View old, ViewGroup parent) {
        Context c = context;
        AppEntry app = shown.get(n);
        boolean wide = Views.wide(c);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Views.dp(c, 12), Views.dp(c, 10), Views.dp(c, 12), Views.dp(c, 10));
        ImageView icon = new ImageView(c);
        icon.setImageDrawable(app.icon);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(Views.dp(c, 40), Views.dp(c, 40)));
        LinearLayout label = new LinearLayout(c);
        label.setOrientation(LinearLayout.VERTICAL);
        label.setPadding(Views.dp(c, 14), 0, Views.dp(c, 8), 0);
        TextView name = new TextView(c);
        name.setText(app.label);
        name.setTextSize(Views.BODY + 1);
        name.setTypeface(Views.medium());
        name.setTextColor(c.getColor(color.op_text));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        label.addView(name);
        TextView pkg = new TextView(c);
        pkg.setText(app.pkg);
        pkg.setTextSize(12);
        pkg.setTextColor(c.getColor(color.op_text_muted));
        pkg.setSingleLine(true);
        pkg.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        label.addView(pkg);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));

        TextView rate = new TextView(c);
        rate.setText(rate(app.mode));
        rate.setTextSize(Views.CAPTION + 1);
        rate.setTypeface(Views.medium());
        rate.setGravity(Gravity.CENTER_VERTICAL);
        boolean custom = app.mode != 0;
        rate.setTextColor(
            c.getColor(custom ? color.op_on_primary_container : color.op_text_secondary));
        rate.setBackground(
            Views.rounded(
                c, c.getColor(custom ? color.op_primary_container : color.op_surface_high), 12));
        rate.setPadding(Views.dp(c, 14), 0, Views.dp(c, 8), 0);
        rate.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0, 0, dev.mokomis.oppopilot.core.R.drawable.op_ic_expand_more, 0);
        rate.setCompoundDrawableTintList(ColorStateList.valueOf(rate.getCurrentTextColor()));
        rate.setContentDescription(
            app.label + I18n.t(" refresh rate: ", " 刷新率：") + rate(app.mode) + I18n.t(". Change", "，点击修改"));
        rate.setOnClickListener(v -> refreshDialog(app));
        row.addView(rate, new LinearLayout.LayoutParams(Views.dp(c, wide ? 132 : 112), Views.dp(c, 40)));

        LinearLayout audioBox = new LinearLayout(c);
        audioBox.setOrientation(LinearLayout.VERTICAL);
        audioBox.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        Switch toggle = new Switch(c);
        boolean enabled = app.audio == 2;
        toggle.setChecked(enabled);
        toggle.setEnabled(app.audio >= 0);
        Views.tint(toggle);
        toggle.setContentDescription(
            app.label + I18n.t(" low-latency audio: ", " 低延迟音频：") + eligibility(app.audio));
        toggle.setOnClickListener(
            v -> {
              toggle.setChecked(enabled);
              setAudio(app, !enabled);
            });
        audioBox.addView(toggle);
        TextView state = new TextView(c);
        state.setText((wide ? "" : I18n.t("Audio: ", "音频：")) + eligibility(app.audio));
        state.setTextSize(12);
        state.setTextColor(
            c.getColor(
                app.audio < 0
                    ? color.op_text_muted
                    : app.audio == 1
                        ? color.op_warning
                        : enabled ? color.op_success : color.op_text_muted));
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        audioBox.addView(state);
        LinearLayout.LayoutParams ap =
            new LinearLayout.LayoutParams(wide ? Views.dp(c, 140) : -2, -2);
        ap.setMargins(Views.dp(c, 12), 0, 0, 0);
        row.addView(audioBox, ap);
        return row;
      }
    }
  }

  private static String rate(int mode) {
    String[] labels = rateLabels();
    for (int i = 0; i < RATE_MODES.length; i++) if (RATE_MODES[i] == mode) return labels[i];
    return labels[0];
  }

  private static String eligibility(int n) {
    return n == 2
        ? I18n.t("Allowed", "已允许")
        : n == 1
            ? I18n.t("Partly allowed", "部分允许")
            : n == 0 ? I18n.t("Off", "关闭") : I18n.t("Unavailable", "不可用");
  }
}

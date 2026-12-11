// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.view.*;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.core.R.color;
import dev.mokomis.oppopilot.core.CheckResult.State;
import java.util.*;
import java.util.concurrent.Executor;

/**
 * First-start checklist: confirms root, KernelSU and each feature's prerequisites with read-only
 * checks, ticks what is ready, marks what isn't with directions, and waits for Proceed.
 */
final class SetupChecklist {
  private static final String PREFS = "ui", DONE = "setup.v1";
  private static final String KERNELSU = "me.weishu.kernelsu";
  /** Root-manager app packages Ember can see by name (others of the family are found via ksud). */
  private static final String[] MANAGERS = {"me.weishu.kernelsu", "com.rifsxd.ksunext"};

  static boolean needed(Context c) {
    return !c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DONE, false);
  }

  private static void markDone(Context c) {
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DONE, true).apply();
  }

  /** ColorOS version such as "V16.1.0", or "" when it can't be read. Needs no root. */
  private static String colorOs() {
    try {
      Process p = new ProcessBuilder("getprop", "ro.build.version.oplusrom").start();
      try (java.io.BufferedReader in =
          new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
        String line = in.readLine();
        return line == null ? "" : line.trim();
      } finally {
        p.destroy();
      }
    } catch (Exception e) {
      return "";
    }
  }

  /** Base requirements every feature depends on, in the order they must be satisfied. */
  static List<Requirement> base() {
    return Arrays.asList(
        new Requirement(
            "setup.device",
            true,
            I18n.t("Supported tablet", "机型与系统兼容"),
            I18n.t(
                "Ember's fixes target one exact tablet and firmware; on anything else they could do"
                    + " harm, so they refuse to run.",
                "Ember 仅针对特定机型与固件调校，在不兼容设备上运行可能导致异常，因此会主动拦截。"),
            I18n.t(
                "For now Ember only supports the OPPO Pad Mini (OPD2515) on "
                    + Firmware.SUPPORTED_TEXT
                    + ". Other ColorOS versions haven't been tested.",
                "当前 Ember 仅支持运行 " + Firmware.SUPPORTED_TEXT + " 的 OPPO Pad Mini（OPD2515），其他 ColorOS 版本尚未测试。"),
            null,
            null,
            null,
            (c, root) -> {
              String rom = colorOs();
              String os =
                  (rom.isEmpty() ? "" : "ColorOS " + rom.replaceFirst("^V", "") + " / ")
                      + "Android "
                      + Build.VERSION.RELEASE;
              if (!Firmware.MODEL.equals(Build.MODEL)
                  || !Firmware.supportedSdk(Build.VERSION.SDK_INT))
                return CheckResult.missing(
                    I18n.t(
                        "This is " + Build.MANUFACTURER + " " + Build.MODEL + " on " + os + ".",
                        "当前设备为 " + Build.MANUFACTURER + " " + Build.MODEL + "（" + os + "）。"));
              // Same rule as Shell.guard(), which makes every root operation refuse to run.
              if (rom.isEmpty())
                return CheckResult.missing(
                    I18n.t(
                        "OPPO Pad Mini (OPD2515) on "
                            + os
                            + ", but it doesn't report a ColorOS version. Ember only supports "
                            + Firmware.SUPPORTED_TEXT
                            + " for now.",
                        "OPPO Pad Mini（OPD2515，"
                            + os
                            + "），但未读取到 ColorOS 版本号。当前仅支持 "
                            + Firmware.SUPPORTED_TEXT
                            + "。"));
              if (!Firmware.supported(Build.VERSION.SDK_INT, rom))
                return CheckResult.missing(
                    I18n.t(
                        "This tablet runs "
                            + os
                            + ". Ember only supports "
                            + Firmware.SUPPORTED_TEXT
                            + " for now.",
                        "当前系统为 " + os + "，Ember 目前仅支持 " + Firmware.SUPPORTED_TEXT + "。"));
              return CheckResult.met(
                  I18n.t(
                      "OPPO Pad Mini (OPD2515) on " + os + ".",
                      "OPPO Pad Mini（OPD2515），" + os + "。"));
            }),
        new Requirement(
            "setup.build",
            false,
            I18n.t("Tested firmware build and kernel", "已验证的固件与内核版本"),
            I18n.t(
                "Every fix runs on ColorOS 17. Only the custom Wi-Fi driver is tied to one build:"
                    + " its patch is matched to that build's driver. On another build Ember works"
                    + " out the patch from your own driver, and skips it if the driver's shape has"
                    + " changed.",
                "所有常规修复项均适用于 ColorOS 17，只有自定义 Wi-Fi 驱动补丁与具体版本强相关。在其他 ColorOS 17 版本上，Ember 会自动基于本机驱动分析补丁位置，若结构变化则安全跳过。"),
            I18n.t(
                "This release was made on "
                    + Firmware.TESTED_BUILD
                    + " with kernel "
                    + Firmware.TESTED_KERNEL
                    + ".\n"
                    + "On another ColorOS 17 build everything else still runs; only the Wi-Fi"
                    + " driver is unverified. This item is informational, so you can proceed.",
                "本版本在 "
                    + Firmware.TESTED_BUILD
                    + "（内核 "
                    + Firmware.TESTED_KERNEL
                    + "）上测试。\n"
                    + "其他 ColorOS 17 版本仍可正常使用除 Wi-Fi 驱动外的全部功能。此项仅为提示，可直接继续。"),
            null,
            null,
            null,
            (c, root) -> {
              String build = Build.DISPLAY, kernel = System.getProperty("os.version", "");
              return Firmware.testedBuild(build, kernel)
                  ? CheckResult.met(
                      I18n.t(build + ", kernel " + kernel + ".", build + "，内核 " + kernel + "。"))
                  : CheckResult.unknown(
                      I18n.t(
                          "This tablet runs "
                              + build
                              + ", kernel "
                              + kernel
                              + ". Not the tested build; only the custom Wi-Fi driver is affected.",
                          "当前为 "
                              + build
                              + "，内核 "
                              + kernel
                              + "（非原测试小版本，仅自定义 Wi-Fi 驱动补丁未验证）。"));
            }),
        new Requirement(
            "setup.manager",
            false,
            I18n.t("Kernel-level root manager", "内核级 Root 管理器"),
            I18n.t(
                "Ember needs root from a KernelSU-based manager: KernelSU, KernelSU Next, SukiSU"
                    + " Ultra, SukiSU Nova, BakaSU, YukiSU or FinaSU. No bootloader unlock is"
                    + " required — this tablet uses temporary (jailbreak) root.",
                "Ember 需要来自 KernelSU 系管理器（KernelSU、KernelSU Next、SukiSU 等）的 Root 权限，支持持久 Root 或临时 Root。"),
            I18n.t(
                "If you don't have one, install a KernelSU-based manager and get temporary root"
                    + " with Shark-en (tap Download Shark-en).\n"
                    + "Then grant Ember root in the next step. The list checks again by itself.",
                "若尚未安装，请安装 KernelSU 系管理器并获取 Root。\n然后在下一步中授予 Ember Root 权限，返回后列表会自动重新检测。"),
            I18n.t("Download Shark-en", "下载 Shark-en"),
            "https://github.com/kpgc10kai/Shark-en",
            KERNELSU,
            (c, root) -> {
              // Managers we can see by name (KernelSU, KernelSU Next). Others of the family
              // aren't visible by package; all of them install ksud, checked with root below.
              for (String pkg : MANAGERS) {
                try {
                  android.content.pm.PackageInfo info = c.getPackageManager().getPackageInfo(pkg, 0);
                  return CheckResult.met(
                      I18n.t(
                          "Root manager installed: " + pkg + " " + info.versionName + ".",
                          "已安装 Root 管理器：" + pkg + " " + info.versionName + "。"));
                } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
                }
              }
              try {
                String out = root.run("[ -e /data/adb/ksud ] && echo yes || echo no\n").trim();
                return out.endsWith("yes")
                    ? CheckResult.met(
                        I18n.t(
                            "A KernelSU-based root manager is active.",
                            "已检测到运行中的 KernelSU 系 Root 管理器。"))
                    : CheckResult.missing(
                        I18n.t(
                            "No KernelSU-based root manager found. Install one and temp-root with"
                                + " Shark-en.",
                            "未检测到 KernelSU 系 Root 管理器。"));
              } catch (Exception e) {
                // Other forks aren't visible before root; the Root access check below is the gate.
                return CheckResult.unknown(
                    I18n.t(
                        "Confirmed once you grant Ember root below. If you don't have a manager"
                            + " yet, install one and temp-root with Shark-en.",
                        "在下方授予 Ember Root 权限后即可确认。"));
              }
            }),
        new Requirement(
            "setup.root",
            true,
            I18n.t("Root access for Ember", "Ember 的 Root 授权"),
            I18n.t(
                "Every fix changes system files or settings that only root can touch. KernelSU"
                    + " hides root from apps until you allow them.",
                "各项修复需要修改系统配置或挂载文件，KernelSU 默认对应用隐藏 Root，需手动放行。"),
            I18n.t(
                "Tap Open KernelSU and go to Superuser.\n"
                    + "Find Ember in the list and turn it on.\n"
                    + "Come back to Ember. The list checks again by itself.",
                "点击「打开 KernelSU」并进入「超级用户」。\n在列表中找到 Ember 并打开授权开关。\n返回 Ember，列表会自动重新检测。"),
            null,
            null,
            KERNELSU,
            (c, root) -> {
              try {
                String id = root.run(Shell.guard() + "id -u\n").trim();
                return id.equals("0")
                    ? CheckResult.met(
                        I18n.t("Ember can run commands as root.", "Ember 已获得 Root 权限。"))
                    : CheckResult.missing(
                        I18n.t(
                            "Root commands run as user " + id + ", not root.",
                            "命令运行身份为 UID " + id + "，而非 Root。"));
              } catch (Exception e) {
                return CheckResult.missing(
                    I18n.t("Ember hasn't been given root access.", "尚未授予 Ember Root 权限。"));
              }
            }),
        new Requirement(
            "setup.kernelsu.active",
            true,
            I18n.t("KernelSU-based root provider", "KernelSU 后端工具 (ksud)"),
            I18n.t(
                "Ember's soft reboot, startup helpers and Wi-Fi configuration use KernelSU's own"
                    + " tool (ksud), so the root must come from KernelSU or a compatible fork —"
                    + " not Magisk, APatch or another solution.",
                "Ember 的软重启、开机脚本和 Wi-Fi 配置依赖 KernelSU 的 ksud 工具，因此需要 KernelSU 或其兼容分支（不支持 Magisk / APatch）。"),
            I18n.t(
                "Root this tablet with KernelSU or a compatible fork (KernelSU Next, SukiSU, and"
                    + " the like). Check the manager's home screen: it should say it's working.",
                "请使用 KernelSU 或兼容分支获取 Root，并确认管理器首页显示「工作中」。"),
            null,
            null,
            KERNELSU,
            (c, root) -> {
              String out;
              try {
                // ksud lives at /data/adb/ksud on current KernelSU and its forks; older/alternate
                // layouts keep it under /data/adb/ksu/bin. Accept either so forks don't fail here.
                out =
                    root.run(
                        Shell.guard()
                            + "if [ -e /data/adb/ksud ] || [ -x /data/adb/ksu/bin/ksud ]; then echo"
                            + " yes; else echo no; fi\n");
              } catch (Exception e) {
                return CheckResult.unknown(
                    I18n.t("Can't check until Ember has root access.", "需先授予 Ember Root 权限后才能检查。"));
              }
              return out.trim().equals("yes")
                  ? CheckResult.met(
                      I18n.t(
                          "A KernelSU-based root provider is active.",
                          "KernelSU 后端工具 (ksud) 正常运行。"))
                  : CheckResult.missing(
                      I18n.t(
                          "Root works, but KernelSU's tool (ksud) wasn't found — Ember needs"
                              + " KernelSU or a compatible fork.",
                          "Root 可用，但未找到 ksud——Ember 需要 KernelSU 或其兼容分支。"));
            }));
  }

  private final Activity a;
  private final RootExecutor root;
  private final Executor worker;
  private final Runnable proceed;
  private final List<Item> items = new ArrayList<>();
  private final LinearLayout list;
  private TextView summary;
  private Button again, go;
  private boolean running, away;

  private static final class Item {
    final Requirement requirement;
    final String group;
    LinearLayout row;
    CheckResult result;

    Item(Requirement requirement, String group) {
      this.requirement = requirement;
      this.group = group;
    }
  }

  SetupChecklist(
      Activity a, RootExecutor root, Executor worker, List<Feature> features, Runnable proceed) {
    this.a = a;
    this.root = root;
    this.worker = worker;
    this.proceed = proceed;
    for (Requirement r : base()) items.add(new Item(r, null));
    for (Feature f : features)
      for (Requirement r : f.requirements()) items.add(new Item(r, f.title()));
    list = Views.page(a);
  }

  View view() {
    LinearLayout screen = new LinearLayout(a);
    screen.setOrientation(LinearLayout.VERTICAL);

    LinearLayout brand = new LinearLayout(a);
    brand.setGravity(Gravity.CENTER_VERTICAL);
    ImageView logo = new ImageView(a);
    logo.setImageResource(R.drawable.ic_ember);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Views.dp(a, 44), Views.dp(a, 44));
    lp.setMargins(0, 0, Views.dp(a, 14), 0);
    brand.addView(logo, lp);
    TextView name = new TextView(a);
    name.setText("Ember");
    name.setTextSize(Views.TITLE);
    name.setTypeface(Views.medium());
    name.setTextColor(a.getColor(color.op_text));
    brand.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
    TextView lang = new TextView(a);
    lang.setText(I18n.zh() ? "EN" : "中");
    lang.setTextSize(13);
    lang.setTypeface(Views.medium());
    lang.setTextColor(a.getColor(color.op_text_secondary));
    lang.setGravity(Gravity.CENTER);
    lang.setOnClickListener(
        v -> {
          LanguagePreference.toggle(a);
          a.recreate();
        });
    brand.addView(lang, new LinearLayout.LayoutParams(Views.dp(a, 48), Views.dp(a, 48)));
    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
    bp.setMargins(0, 0, 0, Views.dp(a, 20));
    list.addView(brand, bp);
    Views.header(
        list,
        I18n.t("Before you start", "开始前检查"),
        I18n.t(
            "Ember needs a few things in place before its fixes can work. This only looks; nothing"
                + " on your tablet is changed.",
            "开始前先检查各项必要条件是否就绪。此页面仅为只读检测，不会修改平板上的任何内容。"),
        null);

    String group = "";
    LinearLayout card = null;
    for (Item item : items) {
      String g =
          item.group == null
              ? I18n.t("Required", "必需项")
              : I18n.t("Optional · for ", "可选项 · 用于 ") + item.group;
      if (!g.equals(group)) {
        group = g;
        Views.overline(list, g).setPadding(Views.dp(a, 4), Views.dp(a, 8), 0, Views.dp(a, 8));
        if (item.group != null)
          Views.caption(
                  list,
                  I18n.t(
                      "Only needed if you want to use " + item.group + ". You can skip it.",
                      "仅在使用「" + item.group + "」功能时需要，不需要可直接跳过。"))
              .setPadding(Views.dp(a, 4), 0, 0, Views.dp(a, 8));
        card = Views.card(list);
        card.setPadding(Views.dp(a, 18), Views.dp(a, 6), Views.dp(a, 18), Views.dp(a, 6));
      } else {
        Views.divider(card);
      }
      item.row = new LinearLayout(a);
      item.row.setOrientation(LinearLayout.VERTICAL);
      card.addView(item.row);
      render(item);
    }
    ScrollView scroll = (ScrollView) Views.scroll(list);
    screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

    View edge = new View(a);
    edge.setBackgroundColor(a.getColor(color.op_outline));
    screen.addView(edge, new LinearLayout.LayoutParams(-1, Math.max(1, Views.dp(a, 1))));
    LinearLayout bar = new LinearLayout(a);
    bar.setOrientation(LinearLayout.VERTICAL);
    bar.setBackgroundColor(a.getColor(color.op_surface));
    bar.setPadding(Views.dp(a, 16), Views.dp(a, 10), Views.dp(a, 16), Views.dp(a, 12));
    summary = Views.caption(bar, "");
    summary.setGravity(Gravity.CENTER_HORIZONTAL);
    summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    LinearLayout buttons = new LinearLayout(a);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    bar.addView(buttons);
    again = Views.button(buttons, I18n.t("Check again", "重新检查"), this::check);
    go = Views.primaryButton(buttons, I18n.t("Proceed", "进入主页"), this::proceed);
    screen.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    check();
    return screen;
  }

  private void check() {
    if (running) return;
    running = true;
    again.setEnabled(false);
    go.setEnabled(false);
    again.setAlpha(0.5f);
    go.setAlpha(0.5f);
    for (Item item : items) {
      item.result = null;
      render(item);
    }
    summary.setText(I18n.t("Checking…", "正在检查…"));
    Context app = a;
    worker.execute(
        () -> {
          for (Item item : items) {
            CheckResult r = item.requirement.evaluate(app, root);
            a.runOnUiThread(
                () -> {
                  if (a.isDestroyed()) return;
                  item.result = r;
                  render(item);
                });
          }
          a.runOnUiThread(
              () -> {
                if (a.isDestroyed()) return;
                running = false;
                again.setEnabled(true);
                go.setEnabled(true);
                again.setAlpha(1f);
                go.setAlpha(1f);
                updateSummary();
              });
        });
  }

  private int missingRequired() {
    int n = 0;
    for (Item item : items)
      if (item.requirement.required && (item.result == null || item.result.state != State.MET))
        n++;
    return n;
  }

  private void updateSummary() {
    int required = 0, ready = 0, optionalOpen = 0;
    for (Item item : items) {
      boolean met = item.result != null && item.result.state == State.MET;
      if (item.requirement.required) {
        required++;
        if (met) ready++;
      } else if (!met) optionalOpen++;
    }
    summary.setText(
        I18n.t(
            ready
                + " of "
                + required
                + " required items ready"
                + (optionalOpen > 0 ? " · " + optionalOpen + " optional items not ready" : ""),
            "必需项已就绪 "
                + ready
                + " / "
                + required
                + (optionalOpen > 0 ? " · " + optionalOpen + " 个可选项未就绪" : "")));
    summary.setTextColor(
        a.getColor(ready == required ? color.op_success : color.op_text_secondary));
  }

  private void render(Item item) {
    LinearLayout row = item.row;
    row.removeAllViews();
    Requirement req = item.requirement;
    CheckResult r = item.result;

    LinearLayout top = new LinearLayout(a);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.setMinimumHeight(Views.dp(a, 52));
    View mark;
    if (r == null) {
      ProgressBar spin = new ProgressBar(a);
      spin.setIndeterminateTintList(ColorStateList.valueOf(a.getColor(color.op_text_muted)));
      mark = spin;
    } else {
      int glyph, tint;
      switch (r.state) {
        case MET:
          glyph = dev.mokomis.oppopilot.core.R.drawable.op_ic_check_circle;
          tint = color.op_success;
          break;
        case MISSING:
          glyph = dev.mokomis.oppopilot.core.R.drawable.op_ic_cancel;
          tint = req.required ? color.op_danger : color.op_warning;
          break;
        default:
          glyph = dev.mokomis.oppopilot.core.R.drawable.op_ic_help_outline;
          tint = color.op_text_muted;
      }
      mark = Views.icon(a, glyph, a.getColor(tint), 26);
    }
    LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(Views.dp(a, 26), Views.dp(a, 26));
    mp.setMargins(0, 0, Views.dp(a, 14), 0);
    top.addView(mark, mp);
    LinearLayout words = new LinearLayout(a);
    words.setOrientation(LinearLayout.VERTICAL);
    TextView title = new TextView(a);
    title.setText(req.title);
    title.setTextSize(Views.BODY + 1);
    title.setTypeface(Views.medium());
    title.setTextColor(a.getColor(color.op_text));
    words.addView(title);
    TextView detail = new TextView(a);
    String detailText = r == null ? I18n.t("Checking…", "正在检查…") : I18n.translateDynamic(r.detail);
    detail.setText(detailText);
    detail.setTextSize(Views.CAPTION + 1);
    detail.setTextColor(a.getColor(color.op_text_secondary));
    detail.setLineSpacing(0, 1.15f);
    words.addView(detail);
    top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    String state =
        r == null
            ? I18n.t("checking", "检查中")
            : r.state == State.MET
                ? I18n.t("ready", "已就绪")
                : r.state == State.MISSING ? I18n.t("not ready", "未就绪") : I18n.t("unknown", "未知");
    top.setContentDescription(req.title + ": " + state + ". " + (r == null ? "" : detailText));
    row.addView(top);

    if (r == null || r.state == State.MET) {
      row.setPadding(0, Views.dp(a, 6), 0, Views.dp(a, 6));
      return;
    }
    LinearLayout help = new LinearLayout(a);
    help.setOrientation(LinearLayout.VERTICAL);
    help.setPadding(Views.dp(a, 40), 0, 0, Views.dp(a, 8));
    Views.caption(help, req.why);
    String[] steps = req.howTo.split("\n");
    StringBuilder how = new StringBuilder();
    for (int i = 0; i < steps.length; i++)
      how.append(i == 0 ? "" : "\n")
          .append(steps.length > 1 ? (i + 1) + ".  " : "")
          .append(steps[i]);
    TextView howText = Views.body(help, how.toString());
    howText.setTextColor(a.getColor(color.op_text));
    LinearLayout actions = Views.actions(help);
    if (req.action != null)
      Views.primaryButton(actions, req.actionLabel, () -> runAction(req));
    if (req.link != null)
      Views.button(actions, req.linkLabel + " ↗", () -> Views.openLink(a, req.link));
    if (req.openPackage != null
        && a.getPackageManager().getLaunchIntentForPackage(req.openPackage) != null)
      Views.button(
          actions,
          I18n.t("Open KernelSU", "打开 KernelSU"),
          () -> a.startActivity(a.getPackageManager().getLaunchIntentForPackage(req.openPackage)));
    if (actions.getChildCount() == 0) help.removeView(actions);
    row.addView(help);
    row.setPadding(0, Views.dp(a, 6), 0, Views.dp(a, 6));
  }

  private void runAction(Requirement req) {
    worker.execute(
        () -> {
          try {
            req.action.run(a, root);
          } catch (Exception e) {
            String why = e.getMessage() == null ? e.toString() : e.getMessage();
            a.runOnUiThread(
                () ->
                    Toast.makeText(
                            a, req.actionLabel + I18n.t(" failed: ", " 失败：") + why, Toast.LENGTH_LONG)
                        .show());
          }
        });
  }

  /** The user left Ember, likely to follow a step in another app. */
  void left() {
    away = true;
  }

  /** Back in Ember: check again so steps done elsewhere show up without tapping Check again. */
  void returned() {
    if (!away) return;
    away = false;
    check();
  }

  private void proceed() {
    if (running) return;
    int missing = missingRequired();
    if (missing == 0) {
      markDone(a);
      proceed.run();
      return;
    }
    new AlertDialog.Builder(a)
        .setTitle(
            I18n.t(
                missing == 1
                    ? "1 required item isn't ready"
                    : missing + " required items aren't ready",
                "还有 " + missing + " 个必需项未就绪"))
        .setMessage(
            I18n.t(
                "You can look around, but Ember's fixes won't work until every required item has a"
                    + " tick. You can run this checklist again from Recovery.",
                "你可以先浏览界面，但在所有必需项通过前，修复功能无法生效。之后可随时在「恢复」页重新运行此检查。"))
        .setNegativeButton(I18n.t("Stay here", "留在此页"), null)
        .setPositiveButton(
            I18n.t("Proceed anyway", "仍要进入"),
            (d, w) -> {
              markDone(a);
              proceed.run();
            })
        .show();
  }
}

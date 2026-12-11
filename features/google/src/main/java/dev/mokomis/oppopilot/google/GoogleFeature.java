// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google;

import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * Google integrations for China ColorOS, merged from ColorCTS: Circle to Search on the gesture
 * bar, "Hey Google", the power button for the assistant, and protecting Google's apps from the
 * HeyTap store. Hooks run in Ember's Vector module; settings are root-written properties.
 */
public final class GoogleFeature implements Feature {
  static final String CAVEAT_RESTART =
      " Turning a switch on takes effect after a soft reboot; turning it off applies straight"
          + " away.";
  static final String CAVEAT_RESTART_ZH = "开启开关需软重启后生效，关闭开关立即生效。";

  public static final Fix CTS =
      new Fix(
          "google.cts",
          "Circle to Search on the gesture bar",
          "China ColorOS sends a long-press on the gesture bar to Breeno, so Circle to Search"
              + " never opens.",
          "Android's Circle to Search runs through a system service that China firmware never"
              + " starts, and ColorOS's own launcher and SystemUI send the gesture-bar long-press"
              + " to Breeno screen recognition instead. The Google app also only offers Circle to"
              + " Search on devices it recognises.",
          "Ember's hook starts the contextual search service and points it at the Google app, lets"
              + " only SystemUI and the launcher use it, and sends the long-press there. Inside the"
              + " Google app only, the device reports itself as a Pixel. You can set how long to"
              + " hold and a short delay before the search opens.",
          "Needs the Google app installed and enabled, and works best with Google as the default"
              + " digital assistant. Breeno is disabled while this or another Google assistant"
              + " feature is on. ColorOS updates can rename the classes the hooks look for."
              + CAVEAT_RESTART)
          .zh(
              "手势条圈定即搜（Circle to Search）",
              "国行 ColorOS 长按底部手势条默认触发小布识屏，无法调出 Google 圈定即搜。",
              "Android 原生圈定即搜依赖国行固件未启动的上下文搜索系统服务，且 ColorOS 桌面和系统界面会把长按手势条转发给小布识屏；同时 Google 应用仅对受支持机型开放该入口。",
              "Ember 的钩子启动上下文搜索服务并指向 Google 应用，将手势条长按转发过去，且仅在 Google 应用内将机型伪装为 Pixel。你还可以自定义长按触发时间与截屏延迟。",
              "需安装并启用 Google 应用，建议将 Google 设为默认数字助理。启用本功能或任一 Google 助理功能期间，小布会被自动禁用。系统大更新可能改变内部类名。"
                  + CAVEAT_RESTART_ZH);

  public static final Fix HOTWORD =
      new Fix(
          "google.hotword",
          "\"Hey Google\"",
          "The Google app can't use the wake-word hardware on China ColorOS, and loses its voice"
              + " service at every restart.",
          "\"Hey Google\" needs permissions Android only gives to system apps, and on China"
              + " firmware the Google app is an ordinary app. Android also drops it as the voice"
              + " service at every startup for the same reason.",
          "Reports those permissions as granted to the Google app only, keeps Google as the voice"
              + " service when it's the selected assistant, and restores it after startup. ColorOS's"
              + " background freezer (Hans) is also stopped from freezing the Google app, whose"
              + " voice process has to stay awake to hear the wake word. Turning"
              + " it on or off also stops the Google app so it starts fresh.",
          "Google must be the default digital assistant, and you need to set up Voice Match"
              + " once in the Google app: Settings → Google Assistant → \"Hey Google\" & Voice"
              + " Match. Not checked here with the screen off or"
              + " under battery saver."
              + CAVEAT_RESTART)
          .zh(
              "“Hey Google”语音唤醒",
              "国行 ColorOS 上 Google 应用无法调用热词唤醒权限，且每次重启都会丢失语音服务。",
              "“Hey Google”需要仅授予系统特权应用的权限，而国行固件中的 Google 只是普通应用，因此开机后系统还会清除其语音交互服务绑定。",
              "仅向 Google 应用放行所需特权权限、在开机后自动保持并恢复其语音服务，同时阻止 ColorOS 墓碑机制（Hans）冻结 Google 语音监听进程。开关操作会重启一次 Google 应用以刷新状态。",
              "需将 Google 设为默认数字助理，并在 Google 应用「设置 → Google 助理 → “Hey Google”和 Voice Match」中完成一次语音录入。"
                  + CAVEAT_RESTART_ZH);

  public static final Fix POWER_KEY =
      new Fix(
          "google.powerkey",
          "Power button opens the assistant",
          "Holding the power button opens Breeno even when Google is your assistant.",
          "ColorOS only opens the system assistant from the power button when the Breeno feature"
              + " is off and the Google app is a system app. China builds fail both checks, and"
              + " SystemUI drops the power-button assist request.",
          "For that one call, ColorOS's checks are told Breeno is off and Google is present, and"
              + " power-button assist requests open the voice session directly. The Google app is"
              + " kept from being frozen in the background so the session can open.",
          "Google must be the default digital assistant." + CAVEAT_RESTART)
          .zh(
              "长按电源键呼出 Google 助理",
              "即使默认助理已改为 Google，国行长按电源键仍会拉起小布或无响应。",
              "ColorOS 仅在关闭小布特性且 Google 为系统应用时才通过电源键唤起系统助理，国行固件两项均不满足，系统界面会直接丢弃请求。",
              "在电源键唤起判断时返回小布关闭与 Google 就绪状态，直接启动语音助理会话，并防止 Google 被后台冻结导致拉起失败。",
              "需先将 Google 设为默认数字助理。" + CAVEAT_RESTART_ZH);

  public static final Fix GUARD =
      new Fix(
          "google.guard",
          "Protect Google apps",
          "The HeyTap app store can disable or hide Play Store, Play Services, the Google app and"
              + " Gemini.",
          "OPPO's app store has been seen disabling Google's core apps on China firmware, which"
              + " breaks sign-in, updates and everything above. If Gemini is disabled, the power"
              + " button and Hey Google stop working (the assistant session routes through Gemini),"
              + " and re-enabling it alone doesn't fix it until a soft reboot.",
          "Requests from the HeyTap store to disable or hide Play Store, Play Services, Google"
              + " Services Framework, the Google app or Gemini are refused. You and every other app"
              + " can still disable them.",
          "Only covers the two OPPO store package names." + CAVEAT_RESTART)
          .zh(
              "保护 Google 核心应用",
              "国行欢太软件商店可能会自动禁用或隐藏 Play 商店、Play 服务、Google 与 Gemini。",
              "欢太软件商店在国行固件上存在禁用 Google 核心套件的情况，会导致登录、更新及助理功能全部失效；若 Gemini 被禁用，电源键与 Hey Google 也会随之失效。",
              "拦截来自欢太商店针对 Play 商店、Play 服务、Google 服务框架、Google 应用和 Gemini 的禁用或隐藏请求，不影响你手动管理。",
              "仅拦截 OPPO/欢太商店两个包名的操作。" + CAVEAT_RESTART_ZH);

  public String id() {
    return "google";
  }

  public String title() {
    return I18n.t("Google Integrations", "Google 集成");
  }

  public String description() {
    return I18n.t(
        "Circle to Search, \"Hey Google\" and the assistant on China ColorOS.",
        "在国行 ColorOS 上启用圈定即搜、“Hey Google”、电源键 Gemini 与应用保护。");
  }

  public int icon() {
    return R.drawable.op_ic_feature_google;
  }

  public List<Fix> fixes() {
    return Arrays.asList(CTS, HOTWORD, POWER_KEY, GUARD);
  }

  public List<Requirement> requirements() {
    return Arrays.asList(
        new Requirement(
            "google.app",
            false,
            I18n.t("Google app enabled", "已启用 Google 应用"),
            I18n.t(
                "Circle to Search and \"Hey Google\" are part of the Google app, which China"
                    + " ColorOS ships disabled or leaves out.",
                "圈定即搜与“Hey Google”均依赖 Google 应用，国行系统默认禁用或未预装。"),
            I18n.t(
                "Install the Google app from a trusted store if it's missing.\n"
                    + "If it's disabled, tap Enable Google app.",
                "如未安装，请从可信渠道安装 Google 应用。\n如处于禁用状态，点击「启用 Google 应用」。"),
            null,
            null,
            null,
            I18n.t("Enable Google app", "启用 Google 应用"),
            (c, root) -> new GoogleRepository(root).enableGoogleApp(),
            (c, root) -> {
              GoogleRepository.Status s = new GoogleRepository(root).read();
              switch (s.googleApp) {
                case "enabled":
                  return CheckResult.met(
                      I18n.t("The Google app is installed and enabled.", "Google 应用已安装并启用。"));
                case "disabled":
                  return CheckResult.missing(
                      I18n.t("The Google app is installed but disabled.", "Google 应用已安装但处于禁用状态。"));
                default:
                  return CheckResult.missing(
                      I18n.t("The Google app isn't installed.", "尚未安装 Google 应用。"));
              }
            }),
        new Requirement(
            "google.assistant",
            false,
            I18n.t("Google as default assistant", "Google 为默认数字助理"),
            I18n.t(
                "The power button, \"Hey Google\" and Circle to Search's fallback go to the"
                    + " default digital assistant.",
                "电源键呼出、“Hey Google”及圈定即搜均依赖默认数字助理设置。"),
            I18n.t(
                "Tap Make Google the assistant.\n"
                    + "If Android refuses, open Settings → Apps → Default apps → Digital assistant"
                    + " app and choose Google.",
                "点击「设为默认助理」。\n若系统拒绝，请手动前往 设置 → 应用 → 默认应用 → 数字助理应用 中选择 Google。"),
            null,
            null,
            null,
            I18n.t("Make Google the assistant", "设为默认助理"),
            (c, root) -> new GoogleRepository(root).makeGoogleAssistant(),
            (c, root) ->
                new GoogleRepository(root).read().googleAssistantDefault()
                    ? CheckResult.met(
                        I18n.t("Google is the default digital assistant.", "Google 已是默认数字助理。"))
                    : CheckResult.missing(
                        I18n.t("Google isn't the default digital assistant.", "当前默认数字助理不是 Google。"))),
        new Requirement(
            "google.hook",
            false,
            I18n.t("Ember's Google hooks in Vector", "Vector 中的 Ember Google 钩子"),
            I18n.t(
                "The Google integrations run as part of Ember's Vector module, in the system"
                    + " framework, SystemUI, the launcher and the Google app.",
                "Google 集成运行于 Ember 的 Vector 模块中，作用于系统框架、系统界面、桌面和 Google 应用。"),
            I18n.t(
                "Tap Set up Vector: it turns off ColorCTS and MiCTS, turns Ember on and adds System"
                    + " UI, System Launcher and Google to Ember's scope.\n"
                    + SoftReboot.MANUAL,
                "点击「一键配置 Vector」：自动关闭 ColorCTS/MiCTS、启用 Ember 并勾选系统界面、系统桌面与 Google 作用域。\n"
                    + SoftReboot.manual()),
            null,
            null,
            null,
            I18n.t("Set up Vector", "一键配置 Vector"),
            (c, root) -> new GoogleRepository(root).setUpVector(),
            (c, root) -> new GoogleRepository(root).hookStatus()));
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) throws Exception {
    GoogleRepository repo = new GoogleRepository(h.root());
    GoogleRepository.Status s = repo.read();
    List<DashboardControl> out = new ArrayList<>();
    Object[][] rows = {
      {
        CTS,
        GoogleSettings.CTS,
        I18n.t("Circle to Search", "圈定即搜"),
        I18n.t("Long-press the gesture bar", "长按底部手势条触发")
      },
      {
        HOTWORD,
        GoogleSettings.HOTWORD,
        I18n.t("\"Hey Google\"", "“Hey Google”"),
        I18n.t("Wake word and voice service", "语音唤醒与语音服务")
      },
      {
        POWER_KEY,
        GoogleSettings.POWER_KEY,
        I18n.t("Power button assistant", "电源键助理"),
        I18n.t("Hold power for Google", "长按电源键呼出 Google")
      },
      {
        GUARD,
        GoogleSettings.GUARD,
        I18n.t("Protect Google apps", "保护 Google 应用"),
        I18n.t("HeyTap store can't disable them", "防止欢太商店禁用 Google 套件")
      },
    };
    for (Object[] r : rows) {
      String key = (String) r[1];
      out.add(
          new DashboardControl(
                  (String) r[2],
                  (String) r[3],
                  I18n.t("Saved setting; takes effect on a soft reboot", "已保存设置；软重启后生效"),
                  s.on(key),
                  "google",
                  I18n.t("Saved. It loads at your next soft reboot.", "已保存，将在下次软重启后加载。"),
                  I18n.t("Turned off.", "将立即关闭此功能。"),
                  on -> {
                    String r2 = repo.set(key, on ? 1 : 0);
                    if (on) h.softRebootPending((String) r[2]);
                    return r2;
                  })
              .fixes((Fix) r[0]));
    }
    return out;
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout page = Views.page(c);
    GoogleRepository repo = new GoogleRepository(h.root());
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(LinearLayout.VERTICAL);
    Runnable[] refresh = new Runnable[1];
    refresh[0] =
        () ->
            h.task(
                I18n.t("Reading Google integrations", "正在读取 Google 集成状态"),
                repo::read,
                s -> render(body, s, repo, h, refresh[0]));
    Views.header(page, title(), description(), refresh[0]);
    page.addView(body);
    refresh[0].run();
    return Views.scroll(page);
  }

  private void render(
      LinearLayout body, GoogleRepository.Status s, GoogleRepository repo, FeatureHost h, Runnable refresh) {
    body.removeAllViews();
    migration(body, s, repo, h, refresh);

    LinearLayout cts = Views.fixCard(body, CTS);
    toggle(
        cts,
        s,
        repo,
        h,
        refresh,
        GoogleSettings.CTS,
        I18n.t("Circle to Search on the gesture bar", "手势条圈定即搜"),
        I18n.t("The Google app is stopped so it starts fresh.", "将重启一次 Google 应用以刷新状态。"));
    if (s.on(GoogleSettings.CTS)) {
      Views.divider(cts);
      Views.heading(cts, I18n.t("Hold time", "长按触发时长"));
      choices(
          cts,
          s,
          repo,
          h,
          refresh,
          GoogleSettings.HOLD,
          new int[] {0, 300, 400, 500, 600},
          I18n.t("ColorOS (800 ms)", "系统默认 (800 ms)"));
      Views.heading(cts, I18n.t("Delay before the search opens", "弹出搜索前延迟"));
      Views.caption(
          cts,
          I18n.t(
              "Raise it if the screenshot catches the gesture animation.",
              "若截图包含手势动画，可适当调高延迟。"));
      choices(cts, s, repo, h, refresh, GoogleSettings.DELAY, new int[] {0, 150, 250, 400}, null);
    }

    toggle(
        Views.fixCard(body, HOTWORD),
        s,
        repo,
        h,
        refresh,
        GoogleSettings.HOTWORD,
        I18n.t("\"Hey Google\"", "“Hey Google”"),
        I18n.t(
            "The voice service is updated and the Google app is stopped so it starts fresh. Then"
                + " set up Voice Match in the Google app (Settings → Google Assistant → \"Hey"
                + " Google\" & Voice Match) if you haven't.",
            "将更新语音服务并重启 Google 应用。如尚未录入声纹，随后请在 Google 应用「设置 → Google 助理 → “Hey Google”和 Voice Match」中完成设置。"));
    toggle(
        Views.fixCard(body, POWER_KEY),
        s,
        repo,
        h,
        refresh,
        GoogleSettings.POWER_KEY,
        I18n.t("Power button opens the assistant", "长按电源键呼出助理"),
        null);
    toggle(
        Views.fixCard(body, GUARD),
        s,
        repo,
        h,
        refresh,
        GoogleSettings.GUARD,
        I18n.t("Protect Google apps", "保护 Google 应用"),
        null);

    setupCard(body, s, repo, h, refresh);

    LinearLayout undo = Views.card(body);
    Views.title(undo, I18n.t("Turn everything off", "全部关闭"));
    Views.body(
        undo,
        I18n.t(
            "Clears every Google setting so all the hooks pass straight through to ColorOS."
                + " Google's voice service is cleared if it was set, and the Google app is"
                + " stopped.",
            "清空所有 Google 集成设置，让全部钩子直通恢复 ColorOS 默认行为，并清除语音服务绑定、停止 Google 应用。"));
    Views.dangerButton(
        Views.actions(undo),
        I18n.t("Turn everything off…", "全部关闭…"),
        () ->
            h.confirm(
                I18n.t("Turn off all Google integrations?", "关闭所有 Google 集成？"),
                I18n.t(
                    "Gesture bar, \"Hey Google\", power button and app protection go back to"
                        + " ColorOS's behaviour straight away. Nothing restarts.",
                    "手势条、语音唤醒、电源键与应用保护将立即恢复 ColorOS 默认行为，不会触发重启。"),
                I18n.t("Turn off", "全部关闭"),
                () ->
                    h.task(
                        I18n.t("Turning off Google integrations", "正在关闭 Google 集成"),
                        repo::resetAll,
                        r -> refresh.run())));

    LinearLayout details = Views.card(body);
    LinearLayout more =
        Views.disclosure(details, I18n.t("Technical details", "技术详情"), "google.details", false);
    StringBuilder raw = new StringBuilder();
    for (Map.Entry<String, Integer> e : s.values.entrySet())
      raw.append(e.getKey()).append(" = ").append(e.getValue())
          .append(s.raw.containsKey(e.getKey()) ? "" : " (default)").append('\n');
    raw.append("Google app: ").append(s.googleApp)
        .append("\nAssistant: ").append(s.assistant.isEmpty() ? "none" : s.assistant)
        .append("\nVoice service: ").append(s.voiceService.isEmpty() ? "none" : s.voiceService)
        .append("\nHooks ready in: ").append(s.ready.isEmpty() ? "none" : String.join(", ", s.ready));
    Views.output(more, raw.toString());
  }

  /**
   * Everything the integrations need on the tablet, each with a read-back status and a confirmed
   * action that does it in Ember: Vector, the Google app, the default assistant and screen context.
   */
  private static void setupCard(
      LinearLayout body, GoogleRepository.Status s, GoogleRepository repo, FeatureHost h, Runnable refresh) {
    LinearLayout card = Views.card(body);
    Views.title(card, I18n.t("On this tablet", "本机环境检查"));

    CheckResult hooks = GoogleRepository.hookStatus(s);
    Views.statusRow(
        card,
        I18n.t("Ember's Google hooks", "Ember Google 钩子"),
        hooks.state == CheckResult.State.MET ? Boolean.TRUE : hooks.state == CheckResult.State.MISSING ? Boolean.FALSE : null,
        hooks.state == CheckResult.State.MET
            ? I18n.t("Loaded", "已加载")
            : hooks.state == CheckResult.State.MISSING
                ? I18n.t("Not ready", "未就绪")
                : I18n.t("Unknown", "未知"));
    Views.caption(card, I18n.translateDynamic(hooks.detail));
    if (s.vectorNeedsSetup() || hooks.state != CheckResult.State.MET)
      action(
          card, h, refresh,
          I18n.t("Set up Vector…", "一键配置 Vector…"),
          I18n.t("Set up Vector for Ember?", "为 Ember 配置 Vector？"),
          (s.conflict()
                  ? I18n.t(
                      "Turns off ColorCTS/MiCTS in Vector (they hook the same code). ",
                      "将在 Vector 中关闭冲突的 ColorCTS/MiCTS。")
                  : "")
              + I18n.t(
                  "Turns Ember on and saves its scope as System Framework, System UI, System"
                      + " Launcher and Google, keeping anything else already ticked. Saving the"
                      + " scope again also fixes Vector forgetting it after a re-root. Loads at"
                      + " the next soft reboot.",
                  "启用 Ember 并将其作用域配置为系统框架、系统界面、系统桌面与 Google（保留已有其他勾选）。重新保存也可修复重获 Root 后作用域丢失的问题，将在下次软重启生效。"),
          I18n.t("Set up", "配置"),
          repo::setUpVector,
          I18n.t("Vector setup", "Vector 配置"));

    Views.divider(card);
    boolean appOn = s.googleApp.equals("enabled");
    Views.statusRow(
        card,
        I18n.t("Google app", "Google 应用"),
        appOn,
        appOn
            ? I18n.t("Enabled", "已启用")
            : s.googleApp.equals("disabled")
                ? I18n.t("Disabled", "已禁用")
                : I18n.t("Not installed", "未安装"));
    if (s.googleApp.equals("disabled"))
      action(
          card,
          h,
          refresh,
          I18n.t("Enable Google app…", "启用 Google 应用…"),
          I18n.t("Enable the Google app?", "启用 Google 应用？"),
          I18n.t("China ColorOS ships it disabled. It's enabled with Android's package manager.", "国行默认禁用该应用，将通过包管理器重新启用。"),
          I18n.t("Enable", "启用"),
          repo::enableGoogleApp,
          null);

    if (!s.geminiApp.equals("absent")) {
      boolean geminiOn = s.geminiApp.equals("enabled");
      Views.statusRow(
          card,
          "Gemini",
          geminiOn,
          geminiOn ? I18n.t("Enabled", "已启用") : I18n.t("Disabled", "已禁用"));
      if (!geminiOn) {
        Views.caption(
            card,
            I18n.t(
                "The power button and Hey Google route the assistant session through Gemini. While"
                    + " it's disabled, both stop working. \"Protect Google apps\" keeps the HeyTap"
                    + " store from disabling it.",
                "电源键与 Hey Google 的助理会话会经由 Gemini，禁用时两者均失效。开启「保护 Google 应用」可防止欢太商店将其禁用。"));
        action(
            card,
            h,
            refresh,
            I18n.t("Enable Gemini…", "启用 Gemini…"),
            I18n.t("Enable Gemini?", "启用 Gemini？"),
            I18n.t(
                "The assistant session routes through Gemini, so disabling it breaks the power"
                    + " button and Hey Google. Re-enabling needs a soft reboot to restore the live"
                    + " session.",
                "助理会话依赖 Gemini，重新启用后需执行一次软重启以恢复实时会话。"),
            I18n.t("Enable", "启用"),
            repo::enableGemini,
            I18n.t("Gemini re-enabled", "重新启用 Gemini"));
      }
    }

    boolean assistant = s.googleAssistantDefault();
    Views.statusRow(
        card,
        I18n.t("Default digital assistant", "默认数字助理"),
        assistant,
        assistant
            ? "Google"
            : s.assistant.isEmpty() ? I18n.t("None", "未设置") : I18n.t("Not Google", "非 Google"));
    if (!assistant && appOn)
      action(
          card,
          h,
          refresh,
          I18n.t("Make Google the assistant…", "设 Google 为默认助理…"),
          I18n.t("Make Google the default assistant?", "将 Google 设为默认数字助理？"),
          I18n.t(
              "Uses Android's own assistant role, then checks that the role and the assistant"
                  + " setting both show Google. If Android refuses, choose it in Settings → Apps →"
                  + " Default apps.",
              "通过 Android 角色接口设置并核验。如系统拒绝，请前往 设置 → 应用 → 默认应用 手动选择 Google。"),
          I18n.t("Make default", "设为默认"),
          repo::makeGoogleAssistant,
          null);

    boolean screen = s.screenContext();
    Views.statusRow(
        card,
        I18n.t("Assistant can see the screen", "允许助理读取屏幕"),
        screen,
        screen ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"));
    Views.caption(
        card,
        I18n.t(
            "Android's \"Use text from screen\" and \"Use screenshot\", so the assistant and Circle"
                + " to Search can use what's on screen.",
            "开启系统的「分析屏幕文字」与「分析屏幕截图」，供助理和圈定即搜读取当前画面。"));
    if (!screen)
      action(
          card,
          h,
          refresh,
          I18n.t("Turn on…", "开启…"),
          I18n.t("Let the assistant see the screen?", "允许助理读取屏幕内容？"),
          I18n.t(
              "Turns on \"Use text from screen\" and \"Use screenshot\" for the default assistant.",
              "为默认数字助理开启「分析屏幕文字」和「分析屏幕截图」。"),
          I18n.t("Turn on", "开启"),
          repo::allowScreenContext,
          null);

    PackageSwitch.State b = s.breeno;
    if (b != null) {
      boolean off = b.allDisabled();
      boolean any = !b.states.values().stream().allMatch("absent"::equals);
      Views.statusRow(
          card,
          I18n.t("Breeno (ColorOS assistant)", "小布助手 (ColorOS)"),
          !any ? null : off,
          !any
              ? I18n.t("Not installed", "未安装")
              : off
                  ? (b.ours.isEmpty() ? I18n.t("Disabled", "已禁用") : I18n.t("Disabled by Ember", "由 Ember 禁用"))
                  : I18n.t("Enabled", "已启用"));
      Views.caption(
          card,
          I18n.t(
              "Disabled automatically while Circle to Search, \"Hey Google\" or the power-button"
                  + " assistant is on, so it can't compete for the gesture bar, power button or"
                  + " wake word. Ember only re-enables packages it disabled itself.",
              "启用圈定即搜、“Hey Google”或电源键助理期间会自动禁用小布，防止抢占手势条、电源键或热词。关闭后仅会恢复由 Ember 自己禁用的包。"));
    }

    Views.callout(
        card,
        Views.Tone.WARNING,
        I18n.t("Soft reboot only", "建议仅用软重启"),
        I18n.t(
            "When you've finished changing settings, do one soft reboot from the side bar. On a"
                + " temporary root a full reboot loses root.",
            "修改完多项设置后，从侧边栏点一次「软重启」即可生效（临时 Root 下完整重启会丢失 Root）。"));
  }

  private static void action(
      LinearLayout card, FeatureHost h, Runnable refresh, String button, String title,
      String message, String verb, java.util.concurrent.Callable<String> work, String pending) {
    Views.button(
        Views.actions(card),
        button,
        () ->
            h.confirm(title, message, verb, () ->
                h.task(title.replace("?", "").replace("？", ""), work, r -> {
                  h.message(r);
                  if (pending != null) h.softRebootPending(pending);
                  refresh.run();
                })));
  }

  /** ColorCTS migration: warn while it's enabled, and offer to copy its settings. */
  private static void migration(
      LinearLayout body, GoogleRepository.Status s, GoogleRepository repo, FeatureHost h, Runnable refresh) {
    boolean enabled = "enabled".equals(s.colorCtsModule);
    if (!s.colorCtsInstalled && !enabled) return;
    LinearLayout card = Views.card(body);
    Views.title(card, I18n.t("Moving from ColorCTS", "从 ColorCTS 迁移"));
    if (enabled)
      Views.callout(
          card,
          Views.Tone.WARNING,
          I18n.t("ColorCTS is still enabled in Vector", "Vector 中仍启用着 ColorCTS"),
          I18n.t(
              "Ember won't turn anything on while it is, because both would hook the same code."
                  + " Use Set up Vector below, then soft reboot. Its settings stay readable for"
                  + " the import. Ember doesn't uninstall other apps.",
              "两者会 hook 同一处代码，ColorCTS 启用期间 Ember 不会开启对应功能。请点下方「一键配置 Vector」并软重启；导入配置前无需卸载 ColorCTS。"));
    else
      Views.body(
          card,
          I18n.t(
              "ColorCTS is off in Vector. You can uninstall it once Ember's hooks work.",
              "ColorCTS 已在 Vector 中关闭。确认 Ember 钩子生效后即可卸载它。"));
    if (s.colorCtsPrefs || s.colorCtsInstalled)
      Views.button(
          Views.actions(card),
          I18n.t("Import ColorCTS settings…", "导入 ColorCTS 配置…"),
          () ->
              h.task(
                  I18n.t("Reading ColorCTS settings", "正在读取 ColorCTS 配置"),
                  repo::colorCtsSettings,
                  values ->
                      h.confirm(
                          I18n.t("Use ColorCTS's settings?", "导入 ColorCTS 的配置？"),
                          describe(values)
                              + (s.untouched()
                                  ? ""
                                  : I18n.t(
                                      "\n\nThis replaces the Google settings already saved in Ember.",
                                      "\n\n这将覆盖 Ember 中已保存的 Google 集成设置。")),
                          I18n.t("Import", "导入"),
                          () ->
                              h.task(
                                  I18n.t("Importing ColorCTS settings", "正在导入 ColorCTS 配置"),
                                  () -> repo.setAll(values),
                                  r -> {
                                    h.softRebootPending(I18n.t("ColorCTS settings", "ColorCTS 配置"));
                                    refresh.run();
                                  }))));
  }

  private static String describe(Map<String, Integer> v) {
    return I18n.t("Circle to Search: ", "圈定即搜：") + onOff(v.get(GoogleSettings.CTS))
        + I18n.t("\nHold time: ", "\n长按时长：")
        + (v.get(GoogleSettings.HOLD) == 0 ? I18n.t("ColorOS default", "系统默认") : v.get(GoogleSettings.HOLD) + " ms")
        + I18n.t("\nDelay: ", "\n弹出延迟：") + v.get(GoogleSettings.DELAY) + " ms"
        + I18n.t("\n\"Hey Google\": ", "\n“Hey Google”：") + onOff(v.get(GoogleSettings.HOTWORD))
        + I18n.t("\nPower button assistant: ", "\n电源键助理：") + onOff(v.get(GoogleSettings.POWER_KEY))
        + I18n.t("\nProtect Google apps: ", "\n保护 Google 应用：") + onOff(v.get(GoogleSettings.GUARD));
  }

  private static String onOff(Integer v) {
    return v != null && v == 1 ? I18n.t("on", "开") : I18n.t("off", "关");
  }

  private static void toggle(
      LinearLayout card,
      GoogleRepository.Status s,
      GoogleRepository repo,
      FeatureHost h,
      Runnable refresh,
      String key,
      String label,
      String sideEffect) {
    boolean on = s.on(key);
    Views.statusRow(card, label, on, on ? I18n.t("ON", "已开启") : I18n.t("OFF", "已关闭"));
    Views.caption(
        card,
        I18n.t(
            "Saved setting. Turning on loads at the next soft reboot; you can change several"
                + " settings first.",
            "已保存设置。开启需下次软重启生效，你可以先改完多项设置再一次性软重启。"));
    Runnable apply =
        () ->
            h.confirm(
                on
                    ? I18n.t("Turn off " + label + "?", "关闭「" + label + "」？")
                    : I18n.t("Turn on " + label + "?", "开启「" + label + "」？"),
                (on
                        ? I18n.t(
                            "ColorOS's own behaviour returns straight away.",
                            "将立即恢复 ColorOS 默认行为。")
                        : I18n.t("Takes effect after a soft reboot.", "将在下次软重启后生效。"))
                    + (sideEffect == null ? "" : " " + sideEffect)
                    + (Arrays.asList(GoogleRepository.REPLACES_BREENO).contains(key)
                        ? on
                            ? I18n.t(
                                " If no other Google assistant feature is on, Breeno is re-enabled"
                                    + " (only what Ember disabled).",
                                " 若已无其他 Google 助理功能开启，将自动恢复由 Ember 禁用的小布组件。")
                            : I18n.t(
                                " Breeno (ColorOS's assistant and its screen recognition) is"
                                    + " disabled while any Google assistant feature is on.",
                                " 启用任意 Google 助理功能期间，将自动禁用小布助手与小布识屏。")
                        : ""),
                on ? I18n.t("Turn off", "关闭") : I18n.t("Turn on", "开启"),
                () ->
                    h.task(
                        (on ? I18n.t("Turning off ", "正在关闭 ") : I18n.t("Turning on ", "正在开启 ")) + label,
                        () -> repo.set(key, on ? 0 : 1),
                        r -> {
                          if (!on) h.softRebootPending(label);
                          refresh.run();
                        }));
    if (on) Views.button(Views.actions(card), I18n.t("Turn off…", "关闭…"), apply);
    else Views.primaryButton(Views.actions(card), I18n.t("Turn on…", "开启…"), apply);
  }

  private static void choices(
      LinearLayout card,
      GoogleRepository.Status s,
      GoogleRepository repo,
      FeatureHost h,
      Runnable refresh,
      String key,
      int[] options,
      String zeroLabel) {
    int current = s.values.get(key);
    LinearLayout row = Views.actions(card);
    for (int v : options) {
      String label = v == 0 && zeroLabel != null ? zeroLabel : v + " ms";
      Runnable pick =
          () -> h.task(I18n.t("Saving", "正在保存"), () -> repo.set(key, v), r -> refresh.run());
      if (v == current) Views.primaryButton(row, "✓ " + label, pick);
      else Views.button(row, label, pick);
    }
    boolean listed = false;
    for (int v : options) listed |= v == current;
    if (!listed)
      Views.caption(
          card,
          I18n.t("Currently " + current + " ms (imported).", "当前值：" + current + " ms（导入自旧配置）。"));
  }
}

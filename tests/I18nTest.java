// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.tests;

import dev.mokomis.oppopilot.core.Fix;
import dev.mokomis.oppopilot.core.I18n;
import java.util.Locale;

public final class I18nTest {
  public static void main(String[] args) {
    Locale original = Locale.getDefault();
    try {
      I18n.setMode(I18n.MODE_ZH);
      check(I18n.zh(), "MODE_ZH should enable zh");
      check("总览".equals(I18n.t("Dashboard", "总览")), "zh translation");
      check("已连接".equals(I18n.statusToken("Connected")), "zh status token");
      check(
          I18n.translateDynamic("Ready in: system, systemui.").startsWith("已就绪进程："),
          "zh dynamic prefix translation");

      Fix fix =
          new Fix("k", "EN name", "EN sum", "EN prob", "EN sol", "EN cav")
              .zh("中文名", "中文简介", "中文问题", "中文方案", "中文注意");
      check("中文名".equals(fix.displayName()), "fix zh name");
      check("中文注意".equals(fix.displayCaveats()), "fix zh caveats");

      I18n.setMode(I18n.MODE_EN);
      check(!I18n.zh(), "MODE_EN should disable zh");
      check("Dashboard".equals(I18n.t("Dashboard", "总览")), "en fallback");
      check("Connected".equals(I18n.statusToken("Connected")), "en status token");
      check("EN name".equals(fix.displayName()), "fix en name");

      I18n.setMode(I18n.MODE_SYSTEM);
      Locale.setDefault(Locale.SIMPLIFIED_CHINESE);
      check(I18n.zh(), "system zh locale");
      Locale.setDefault(Locale.US);
      check(!I18n.zh(), "system en locale");

      System.out.println("I18nTest passed");
    } finally {
      Locale.setDefault(original);
      I18n.setMode(I18n.MODE_SYSTEM);
    }
  }

  private static void check(boolean cond, String msg) {
    if (!cond) throw new AssertionError(msg);
  }
}

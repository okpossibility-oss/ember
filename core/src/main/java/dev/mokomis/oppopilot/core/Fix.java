// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

/**
 * Plain-language explanation of one fix, owned by the feature that implements it. The dashboard
 * shows the summary; feature pages show the full problem, mechanism and caveats next to the
 * controls. Keep claims to what has been observed; say so when an effect is unmeasured.
 */
public final class Fix {
  /** Stable key, used to remember whether the explanation is expanded. */
  public final String key;

  public final String name, summary, problem, solution, caveats;
  private final String zhName, zhSummary, zhProblem, zhSolution, zhCaveats;

  public Fix(
      String key, String name, String summary, String problem, String solution, String caveats) {
    this(key, name, summary, problem, solution, caveats, null, null, null, null, null);
  }

  private Fix(
      String key,
      String name,
      String summary,
      String problem,
      String solution,
      String caveats,
      String zhName,
      String zhSummary,
      String zhProblem,
      String zhSolution,
      String zhCaveats) {
    this.key = key;
    this.name = name;
    this.summary = summary;
    this.problem = problem;
    this.solution = solution;
    this.caveats = caveats;
    this.zhName = zhName;
    this.zhSummary = zhSummary;
    this.zhProblem = zhProblem;
    this.zhSolution = zhSolution;
    this.zhCaveats = zhCaveats;
  }

  public Fix zh(String name, String summary, String problem, String solution, String caveats) {
    return new Fix(
        key, this.name, this.summary, this.problem, this.solution, this.caveats,
        name, summary, problem, solution, caveats);
  }

  public String displayName() {
    return I18n.zh() && zhName != null ? zhName : name;
  }

  public String displaySummary() {
    return I18n.zh() && zhSummary != null ? zhSummary : summary;
  }

  public String displayProblem() {
    return I18n.zh() && zhProblem != null ? zhProblem : problem;
  }

  public String displaySolution() {
    return I18n.zh() && zhSolution != null ? zhSolution : solution;
  }

  public String displayCaveats() {
    return I18n.zh() && zhCaveats != null ? zhCaveats : caveats;
  }
}

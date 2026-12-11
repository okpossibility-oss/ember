// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/**
 * Shared design system: theme-aware colors (res/values[-night]/colors.xml), a small type scale
 * and the components every page is built from. Features never hard-code colors.
 */
public final class Views {
  private Views() {}

  /** Type scale, in sp. */
  public static final int DISPLAY = 26, TITLE = 20, HEADING = 17, BODY = 15, CAPTION = 13;

  private static final int LABEL = 12, READABLE_WIDTH = 960;

  public enum Tone {
    INFO,
    WARNING,
    DANGER,
    SUCCESS
  }

  public static int dp(Context c, int n) {
    return Math.round(c.getResources().getDisplayMetrics().density * n);
  }

  public static int color(Context c, int res) {
    return c.getColor(res);
  }

  public static Typeface medium() {
    return Typeface.create("sans-serif-medium", Typeface.NORMAL);
  }

  public static boolean wide(Context c) {
    return c.getResources().getConfiguration().screenWidthDp >= 600;
  }

  public static GradientDrawable rounded(Context c, int fill, int radiusDp) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(fill);
    d.setCornerRadius(dp(c, radiusDp));
    return d;
  }

  // ---- Layout ----

  public static LinearLayout column(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 24));
    return l;
  }

  /** A page body whose width is capped for readable line lengths on large screens. */
  public static LinearLayout page(Context c) {
    LinearLayout l = new Clamped(c, dp(c, READABLE_WIDTH));
    l.setOrientation(LinearLayout.VERTICAL);
    int side = wide(c) ? 28 : 16;
    l.setPadding(dp(c, side), dp(c, 20), dp(c, side), dp(c, 40));
    return l;
  }

  public static View scroll(LinearLayout l) {
    ScrollView s = new ScrollView(l.getContext());
    s.setFillViewport(true);
    s.setClipToPadding(false);
    s.addView(l, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
    return s;
  }

  /** Buttons side by side on wide screens, stacked on phones. */
  public static LinearLayout actions(LinearLayout parent) {
    Context c = parent.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setOrientation(wide(c) ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, 8), 0, 0);
    parent.addView(row, p);
    return row;
  }

  public static LinearLayout card(LinearLayout parent) {
    Context c = parent.getContext();
    LinearLayout card = new LinearLayout(c);
    card.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable bg = rounded(c, color(c, R.color.op_surface), 20);
    bg.setStroke(dp(c, 1), color(c, R.color.op_outline));
    card.setBackground(bg);
    card.setPadding(dp(c, 18), dp(c, 16), dp(c, 18), dp(c, 18));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(c, 16));
    parent.addView(card, p);
    return card;
  }

  public static void divider(LinearLayout parent) {
    Context c = parent.getContext();
    View line = new View(c);
    line.setBackgroundColor(color(c, R.color.op_outline));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1)));
    p.setMargins(0, dp(c, 14), 0, dp(c, 10));
    parent.addView(line, p);
  }

  // ---- Text ----

  private static TextView styled(
      LinearLayout parent, String value, int size, int colorRes, boolean emphasis) {
    Context c = parent.getContext();
    TextView t = new TextView(c);
    t.setText(value);
    t.setTextSize(size);
    t.setTextColor(color(c, colorRes));
    if (emphasis) t.setTypeface(medium());
    t.setLineSpacing(0, 1.18f);
    parent.addView(t);
    return t;
  }

  /** General text; larger sizes read as headings. */
  public static TextView text(LinearLayout l, String value, int size) {
    TextView t =
        styled(
            l,
            value,
            size,
            size >= HEADING ? R.color.op_text : R.color.op_text_secondary,
            size >= HEADING);
    t.setPadding(0, dp(l.getContext(), 6), 0, dp(l.getContext(), 6));
    return t;
  }

  public static TextView title(LinearLayout parent, String value) {
    TextView t = styled(parent, value, TITLE, R.color.op_text, true);
    t.setPadding(0, 0, 0, dp(parent.getContext(), 4));
    return t;
  }

  public static TextView heading(LinearLayout parent, String value) {
    TextView t = styled(parent, value, HEADING, R.color.op_text, true);
    t.setPadding(0, dp(parent.getContext(), 2), 0, dp(parent.getContext(), 4));
    return t;
  }

  public static TextView body(LinearLayout parent, String value) {
    TextView t = styled(parent, value, BODY, R.color.op_text_secondary, false);
    t.setPadding(0, dp(parent.getContext(), 2), 0, dp(parent.getContext(), 6));
    return t;
  }

  public static TextView caption(LinearLayout parent, String value) {
    TextView t = styled(parent, value, CAPTION, R.color.op_text_muted, false);
    t.setPadding(0, dp(parent.getContext(), 2), 0, dp(parent.getContext(), 2));
    return t;
  }

  /** Small all-caps label above a heading. */
  public static TextView overline(LinearLayout parent, String value) {
    TextView t =
        styled(parent, value.toUpperCase(Locale.ROOT), LABEL, R.color.op_primary, true);
    t.setLetterSpacing(0.08f);
    t.setPadding(0, 0, 0, dp(parent.getContext(), 4));
    return t;
  }

  /** Selectable monospace box for raw device output. */
  public static TextView output(LinearLayout parent, String value) {
    Context c = parent.getContext();
    TextView t = new TextView(c);
    t.setText(value);
    t.setTextSize(CAPTION);
    t.setTypeface(Typeface.MONOSPACE);
    t.setTextColor(color(c, R.color.op_text_secondary));
    t.setTextIsSelectable(true);
    t.setBackground(rounded(c, color(c, R.color.op_surface_high), 12));
    t.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
    t.setLineSpacing(0, 1.15f);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, 8), 0, dp(c, 4));
    parent.addView(t, p);
    return t;
  }

  /** Page title with a one-line summary and an optional refresh action. */
  public static void header(LinearLayout page, String title, String summary, Runnable refresh) {
    Context c = page.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout words = new LinearLayout(c);
    words.setOrientation(LinearLayout.VERTICAL);
    TextView t = styled(words, title, DISPLAY, R.color.op_text, false);
    t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    if (summary != null) {
      TextView s = styled(words, summary, BODY, R.color.op_text_secondary, false);
      s.setPadding(0, dp(c, 4), 0, 0);
    }
    row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    if (refresh != null)
      row.addView(iconButton(c, R.drawable.op_ic_refresh, I18n.t("Refresh", "刷新"), refresh));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(c, 20));
    page.addView(row, p);
  }

  // ---- Buttons ----

  /** Opens a web page in the browser, or says where to find it when there is no browser. */
  public static void openLink(Context c, String url) {
    try {
      c.startActivity(
          new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
    } catch (android.content.ActivityNotFoundException e) {
      Toast.makeText(
              c, I18n.t("No browser available. Visit ", "未找到可用浏览器，请手动访问 ") + url, Toast.LENGTH_LONG)
          .show();
    }
  }

  /** Tonal button for ordinary actions. */
  public static Button button(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l,
        title,
        action,
        color(c, R.color.op_primary_container),
        color(c, R.color.op_on_primary_container));
  }

  /** Filled button for the one recommended action in a section. */
  public static Button primaryButton(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l, title, action, color(c, R.color.op_primary), color(c, R.color.op_on_primary));
  }

  /** Button for removal, restore-to-stock and other actions that undo work. */
  public static Button dangerButton(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l, title, action, color(c, R.color.op_danger_container), color(c, R.color.op_danger));
  }

  private static Button styledButton(
      LinearLayout l, String title, Runnable action, int fill, int textColor) {
    Context c = l.getContext();
    Button b = new Button(c);
    b.setText(title);
    b.setAllCaps(false);
    b.setTextSize(BODY);
    b.setTypeface(medium());
    b.setTextColor(textColor);
    b.setStateListAnimator(null);
    b.setBackgroundTintList(null);
    b.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf((textColor & 0x00ffffff) | 0x33000000),
            rounded(c, fill, 14),
            null));
    b.setMinHeight(dp(c, 48));
    b.setMinimumHeight(dp(c, 48));
    b.setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10));
    b.setOnClickListener(v -> action.run());
    LinearLayout.LayoutParams p;
    if (l.getOrientation() == LinearLayout.HORIZONTAL) {
      p = new LinearLayout.LayoutParams(0, -2, 1);
      p.setMargins(0, dp(c, 4), dp(c, 8), dp(c, 4));
    } else {
      p = new LinearLayout.LayoutParams(-1, -2);
      p.setMargins(0, dp(c, 4), 0, dp(c, 4));
    }
    l.addView(b, p);
    return b;
  }

  public static ImageView icon(Context c, int res, int tint, int sizeDp) {
    ImageView i = new ImageView(c);
    i.setImageResource(res);
    i.setImageTintList(ColorStateList.valueOf(tint));
    i.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
    return i;
  }

  public static ImageButton iconButton(
      Context c, int res, String description, Runnable action) {
    ImageButton b = new ImageButton(c);
    b.setImageResource(res);
    b.setImageTintList(ColorStateList.valueOf(color(c, R.color.op_text_secondary)));
    b.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)), null, null));
    b.setContentDescription(description);
    b.setTooltipText(description);
    b.setOnClickListener(v -> action.run());
    b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
    return b;
  }

  // ---- Status ----

  /** Colored, text-labeled state: green ON, red OFF, gray for unknown or not applicable. */
  public static TextView pill(Context c, Boolean on, String label) {
    int fg =
        color(
            c,
            on == null ? R.color.op_text_secondary : on ? R.color.op_success : R.color.op_danger);
    int bg =
        color(
            c,
            on == null
                ? R.color.op_surface_high
                : on ? R.color.op_success_container : R.color.op_danger_container);
    TextView t = new TextView(c);
    t.setText(label);
    t.setTextSize(LABEL);
    t.setTypeface(medium());
    t.setLetterSpacing(0.04f);
    t.setTextColor(fg);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setBackground(rounded(c, bg, 999));
    t.setPadding(dp(c, 10), dp(c, 4), dp(c, 12), dp(c, 4));
    GradientDrawable dot = new GradientDrawable();
    dot.setShape(GradientDrawable.OVAL);
    dot.setColor(fg);
    dot.setSize(dp(c, 8), dp(c, 8));
    t.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
    t.setCompoundDrawablePadding(dp(c, 6));
    return t;
  }

  /** "Label ........ [● value]" row. */
  public static TextView statusRow(LinearLayout parent, String label, Boolean on, String value) {
    Context c = parent.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(c, 40));
    TextView name = new TextView(c);
    name.setText(label);
    name.setTextSize(BODY);
    name.setTextColor(color(c, R.color.op_text));
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
    np.setMargins(0, 0, dp(c, 12), 0);
    row.addView(name, np);
    TextView state = pill(c, on, value);
    row.addView(state, new LinearLayout.LayoutParams(-2, -2));
    parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    return state;
  }

  /** Thumb and track follow the ON/OFF colors; the caller keeps its own text label. */
  public static void tint(Switch s) {
    Context c = s.getContext();
    int on = color(c, R.color.op_success), off = color(c, R.color.op_danger);
    int[][] states = {{android.R.attr.state_checked}, {}};
    s.setThumbTintList(new ColorStateList(states, new int[] {on, off}));
    s.setTrackTintList(
        new ColorStateList(
            states, new int[] {(on & 0x00ffffff) | 0x66000000, (off & 0x00ffffff) | 0x55000000}));
  }

  // ---- Explanations ----

  /** Highlighted note with an icon: information, caution or a problem that needs attention. */
  public static LinearLayout callout(LinearLayout parent, Tone tone, String title, String text) {
    Context c = parent.getContext();
    int fg, bg, glyph;
    switch (tone) {
      case WARNING:
        fg = R.color.op_warning;
        bg = R.color.op_warning_container;
        glyph = R.drawable.op_ic_warning;
        break;
      case DANGER:
        fg = R.color.op_danger;
        bg = R.color.op_danger_container;
        glyph = R.drawable.op_ic_warning;
        break;
      case SUCCESS:
        fg = R.color.op_success;
        bg = R.color.op_success_container;
        glyph = R.drawable.op_ic_check_circle;
        break;
      default:
        fg = R.color.op_primary;
        bg = R.color.op_primary_container;
        glyph = R.drawable.op_ic_info;
    }
    LinearLayout box = new LinearLayout(c);
    box.setBackground(rounded(c, color(c, bg), 14));
    box.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
    ImageView i = icon(c, glyph, color(c, fg), 20);
    ((LinearLayout.LayoutParams) i.getLayoutParams()).setMargins(0, dp(c, 1), dp(c, 12), 0);
    box.addView(i);
    LinearLayout words = new LinearLayout(c);
    words.setOrientation(LinearLayout.VERTICAL);
    if (title != null) {
      TextView t = styled(words, title, BODY, fg, true);
      t.setPadding(0, 0, 0, dp(c, 2));
    }
    styled(words, text, CAPTION + 1, R.color.op_text, false);
    box.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, 8), 0, dp(c, 8));
    parent.addView(box, p);
    return box;
  }

  /** Collapsible section; its open/closed state is remembered under the given key. */
  public static LinearLayout disclosure(
      LinearLayout parent, String title, String key, boolean openByDefault) {
    Context c = parent.getContext();
    android.content.SharedPreferences prefs =
        c.getSharedPreferences("ui", Context.MODE_PRIVATE);
    String pref = "open." + key;
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(c, 44));
    row.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            null,
            rounded(c, 0xffffffff, 12)));
    TextView label = new TextView(c);
    label.setText(title);
    label.setTextSize(BODY);
    label.setTypeface(medium());
    label.setTextColor(color(c, R.color.op_primary));
    row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView chevron = icon(c, R.drawable.op_ic_expand_more, color(c, R.color.op_primary), 24);
    row.addView(chevron);
    LinearLayout content = new LinearLayout(c);
    content.setOrientation(LinearLayout.VERTICAL);
    boolean open = prefs.getBoolean(pref, openByDefault);
    content.setVisibility(open ? View.VISIBLE : View.GONE);
    chevron.setRotation(open ? 180 : 0);
    row.setContentDescription(title + (open ? I18n.t(", expanded", "，已展开") : I18n.t(", collapsed", "，已折叠")));
    row.setOnClickListener(
        v -> {
          boolean show = content.getVisibility() != View.VISIBLE;
          content.setVisibility(show ? View.VISIBLE : View.GONE);
          chevron.animate().rotation(show ? 180 : 0).setDuration(150).start();
          row.setContentDescription(
              title + (show ? I18n.t(", expanded", "，已展开") : I18n.t(", collapsed", "，已折叠")));
          prefs.edit().putBoolean(pref, show).apply();
        });
    parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    parent.addView(content, new LinearLayout.LayoutParams(-1, -2));
    return content;
  }

  /**
   * Card that explains one fix (what goes wrong, how it is fixed, what to keep in mind) and then
   * holds that fix's status and controls, which the caller adds to the returned card.
   */
  public static LinearLayout fixCard(LinearLayout parent, Fix fix) {
    LinearLayout card = card(parent);
    overline(card, I18n.t("Fixes", "修复项"));
    title(card, fix.displayName());
    TextView summary = styled(card, fix.displaySummary(), BODY, R.color.op_text, false);
    summary.setPadding(0, 0, 0, dp(card.getContext(), 4));
    LinearLayout more = disclosure(card, I18n.t("Why and how", "原理与说明"), "fix." + fix.key, true);
    explanation(more, I18n.t("The problem", "存在的问题"), fix.displayProblem());
    explanation(more, I18n.t("How Ember fixes it", "Ember 如何修复"), fix.displaySolution());
    String caveats = fix.displayCaveats();
    if (caveats != null && !caveats.isEmpty())
      callout(more, Tone.WARNING, I18n.t("Keep in mind", "注意事项"), caveats);
    divider(card);
    return card;
  }

  private static void explanation(LinearLayout parent, String title, String text) {
    TextView t = styled(parent, title, BODY, R.color.op_text, true);
    t.setPadding(0, dp(parent.getContext(), 8), 0, dp(parent.getContext(), 2));
    body(parent, text);
  }

  /** LinearLayout capped at a maximum width, centered by its parent. */
  private static final class Clamped extends LinearLayout {
    private final int max;

    Clamped(Context c, int max) {
      super(c);
      this.max = max;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
      int size = MeasureSpec.getSize(widthSpec);
      if (size > max) widthSpec = MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY);
      super.onMeasure(widthSpec, heightSpec);
    }
  }
}

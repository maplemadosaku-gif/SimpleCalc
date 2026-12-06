package jp.simplecalc.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** シンプルな電卓 */
public class MainActivity extends Activity {

    private final Calc calc = new Calc();
    private TextView lastLine, exprLine, previewLine;
    private SharedPreferences prefs;

    private static final int NUM = 0, FN = 1, OP = 2, EQ = 3;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("calc", MODE_PRIVATE);
        calc.restore(prefs.getString("state", null));
        build();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        build(); // 縦横で並びを作り直す（計算中の式はそのまま）
    }

    @Override
    protected void onPause() {
        super.onPause();
        prefs.edit().putString("state", calc.save()).apply();
    }

    // ===== 画面 =====

    private void build() {
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;

        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        final int pad = dp(12);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(pad + i.left, pad + i.top, pad + i.right, pad + i.bottom);
            return WindowInsets.CONSUMED;
        });

        // 表示部分
        LinearLayout display = new LinearLayout(this);
        display.setOrientation(LinearLayout.VERTICAL);
        display.setGravity(Gravity.BOTTOM | Gravity.END);
        display.setPadding(dp(12), dp(8), dp(12), dp(16));

        lastLine = line(20, R.color.sub);
        exprLine = line(64, R.color.text);
        exprLine.setMaxLines(2);
        exprLine.setAutoSizeTextTypeUniformWithConfiguration(24, 64, 2, TypedValue.COMPLEX_UNIT_SP);
        exprLine.setOnClickListener(v -> copy());
        exprLine.setOnLongClickListener(v -> { copy(); return true; });
        previewLine = line(28, R.color.sub);

        display.addView(lastLine);
        display.addView(exprLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(landscape ? 110 : 160)));
        display.addView(previewLine);

        // ボタン
        LinearLayout pad4 = new LinearLayout(this);
        pad4.setOrientation(LinearLayout.VERTICAL);
        String[][] rows = {
                {"C", "⌫", "%", "÷"},
                {"7", "8", "9", "×"},
                {"4", "5", "6", "−"},
                {"1", "2", "3", "+"},
                {"00", "0", ".", "="},
        };
        for (String[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String k : r) row.addView(key(k), new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            pad4.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        if (landscape) {
            root.addView(display, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            root.addView(pad4, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1.1f));
        } else {
            root.addView(display, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            root.addView(pad4, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        setContentView(root);

        // ステータスバーの文字色（画面を作ったあとでないと設定できない）
        WindowInsetsController wic = getWindow().getInsetsController();
        if (wic != null) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            wic.setSystemBarsAppearance(night ? 0 : light, light);
        }
        refresh();
    }

    private TextView line(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(getColor(color));
        t.setGravity(Gravity.END | Gravity.BOTTOM);
        t.setSingleLine(false);
        t.setMaxLines(1);
        t.setIncludeFontPadding(false);
        return t;
    }

    private View key(String label) {
        int kind;
        switch (label) {
            case "C": case "⌫": case "%": kind = FN; break;
            case "÷": case "×": case "−": case "+": kind = OP; break;
            case "=": kind = EQ; break;
            default: kind = NUM;
        }
        TextView b = new TextView(this);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, kind == NUM ? 28 : 26);
        b.setTextColor(kind == EQ ? 0xFFFFFFFF
                : getColor(kind == OP ? R.color.key_op_text : R.color.text));
        if (label.equals("C")) b.setTextColor(0xFFE5484D);
        int[][] colors = {
                {R.color.key_num, R.color.key_num_pressed},
                {R.color.key_fn, R.color.key_fn_pressed},
                {R.color.key_op, R.color.key_op_pressed},
                {R.color.key_eq, R.color.key_eq_pressed},
        };
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, rounded(colors[kind][1]));
        bg.addState(new int[]{}, rounded(colors[kind][0]));
        b.setBackground(bg);
        b.setClickable(true);
        b.setHapticFeedbackEnabled(true);
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            press(label);
        });
        if (label.equals("⌫")) {
            b.setOnLongClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                calc.clear();
                refresh();
                return true;
            });
        }
        LinearLayout wrap = new LinearLayout(this);
        int m = dp(5);
        wrap.setPadding(m, m, m, m);
        wrap.addView(b, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    private GradientDrawable rounded(int colorRes) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(colorRes));
        d.setCornerRadius(dp(20));
        return d;
    }

    // ===== 操作 =====

    private void press(String k) {
        switch (k) {
            case "C": calc.clear(); break;
            case "⌫": calc.backspace(); break;
            case "%": calc.percent(); break;
            case "÷": calc.op(Calc.DIV); break;
            case "×": calc.op(Calc.MUL); break;
            case "−": calc.op(Calc.SUB); break;
            case "+": calc.op(Calc.ADD); break;
            case ".": calc.dot(); break;
            case "=":
                if (!calc.equals() && !calc.justEvaluated()) {
                    String p = calc.preview();
                    if (!p.isEmpty() && !Character.isDigit(p.charAt(p.length() - 1))) toast(p);
                }
                break;
            default: calc.digit(k);
        }
        refresh();
    }

    private void refresh() {
        String last = calc.lastExpr();
        lastLine.setText(last.isEmpty() ? "" : Calc.withCommas(last) + " =");
        String e = calc.expr();
        exprLine.setText(e.isEmpty() ? "0" : Calc.withCommas(e));
        String p = calc.preview();
        boolean isNumber = !p.isEmpty() && Character.isDigit(p.charAt(p.length() - 1));
        previewLine.setText(p.isEmpty() ? "" : (isNumber ? "= " + Calc.withCommas(p) : p));
    }

    private void copy() {
        String text = calc.justEvaluated() || calc.preview().isEmpty()
                ? calc.expr() : calc.preview();
        if (text.isEmpty()) return;
        text = text.replace('−', '-');
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("計算結果", text));
        toast("コピーしました：" + text);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

}

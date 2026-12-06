package jp.simplecalc.app;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * 式の入力と計算（Androidに依存しない部分）。
 * 演算子は + − × ÷ と %（直前の数を100で割る）。かけ算・わり算が先。
 */
final class Calc {

    static final char ADD = '+', SUB = '−', MUL = '×', DIV = '÷', PCT = '%';
    private static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);

    private final StringBuilder expr = new StringBuilder();
    private String lastExpr = "";
    private boolean justEvaluated;

    String expr() { return expr.toString(); }
    String lastExpr() { return lastExpr; }
    boolean justEvaluated() { return justEvaluated; }

    // ===== 入力 =====

    void digit(String d) {
        if (justEvaluated) { expr.setLength(0); lastExpr = ""; }
        justEvaluated = false;
        if (expr.length() > 0 && last() == PCT) expr.append(MUL); // 50%3 → 50%×3
        String cur = currentNumber();
        if (cur.equals("0")) {               // 先頭の0を置き換える
            if (d.startsWith("0")) return;
            expr.setLength(expr.length() - 1);
        }
        if (cur.isEmpty() && d.equals("00")) d = "0";
        if (digitsIn(cur) + d.length() > 15) return;
        expr.append(d);
    }

    void dot() {
        if (justEvaluated) { expr.setLength(0); lastExpr = ""; }
        justEvaluated = false;
        if (expr.length() > 0 && last() == PCT) expr.append(MUL);
        String cur = currentNumber();
        if (cur.contains(".")) return;
        if (cur.isEmpty()) expr.append('0');
        expr.append('.');
    }

    void op(char o) {
        justEvaluated = false;
        if (expr.length() == 0) {
            if (o == SUB) expr.append(SUB);  // マイナスから始める
            return;
        }
        char l = last();
        if (isOp(l)) {
            if (expr.length() == 1) return;  // 「−」だけの時
            expr.setLength(expr.length() - 1);
            if (expr.length() > 0 && isOp(last())) return;
        } else if (l == '.') {
            expr.setLength(expr.length() - 1);
        }
        expr.append(o);
    }

    void percent() {
        justEvaluated = false;
        if (expr.length() == 0) return;
        char l = last();
        if (Character.isDigit(l)) expr.append(PCT);
    }

    void backspace() {
        if (justEvaluated) { clear(); return; }
        if (expr.length() > 0) expr.setLength(expr.length() - 1);
    }

    void clear() {
        expr.setLength(0);
        lastExpr = "";
        justEvaluated = false;
    }

    /** ＝ を押した時。計算できたら true */
    boolean equals() {
        if (expr.length() == 0 || justEvaluated) return false;
        BigDecimal r = evaluate(expr.toString());
        if (r == null) return false;
        lastExpr = expr.toString();
        expr.setLength(0);
        expr.append(format(r));
        justEvaluated = true;
        return true;
    }

    /** 途中の計算結果（式が完成していない・数だけの時は空文字） */
    String preview() {
        if (justEvaluated || expr.length() == 0) return "";
        String s = expr.toString();
        while (!s.isEmpty() && (isOp(s.charAt(s.length() - 1)) || s.endsWith("."))) {
            s = s.substring(0, s.length() - 1);
        }
        boolean hasOp = false;
        for (int i = 1; i < s.length(); i++) if (isOp(s.charAt(i)) || s.charAt(i) == PCT) hasOp = true;
        if (!hasOp) return "";
        BigDecimal r = evaluate(s);
        if (r == null) return isDivByZero(s) ? "0では割れません" : "";
        return format(r);
    }

    // ===== 計算 =====

    private String src;
    private int pos;
    private boolean divZero;

    BigDecimal evaluate(String s) {
        src = s;
        pos = 0;
        divZero = false;
        try {
            BigDecimal v = parseSum();
            if (pos != src.length()) return null;
            return v;
        } catch (ArithmeticException | NumberFormatException | IndexOutOfBoundsException e) {
            return null;
        }
    }

    private boolean isDivByZero(String s) {
        evaluate(s);
        return divZero;
    }

    private BigDecimal parseSum() {
        BigDecimal v = parseProduct();
        while (pos < src.length() && (src.charAt(pos) == ADD || src.charAt(pos) == SUB)) {
            char o = src.charAt(pos++);
            BigDecimal r = parseProduct();
            v = o == ADD ? v.add(r, MC) : v.subtract(r, MC);
        }
        return v;
    }

    private BigDecimal parseProduct() {
        BigDecimal v = parseFactor();
        while (pos < src.length() && (src.charAt(pos) == MUL || src.charAt(pos) == DIV)) {
            char o = src.charAt(pos++);
            BigDecimal r = parseFactor();
            if (o == MUL) {
                v = v.multiply(r, MC);
            } else {
                if (r.signum() == 0) { divZero = true; throw new ArithmeticException("div0"); }
                v = v.divide(r, MC);
            }
        }
        return v;
    }

    private BigDecimal parseFactor() {
        if (pos < src.length() && src.charAt(pos) == SUB) {
            pos++;
            return parseFactor().negate();
        }
        int start = pos;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            boolean expSign = (c == '-' || c == '+') && pos > start && src.charAt(pos - 1) == 'e';
            if (Character.isDigit(c) || c == '.' || c == 'e' || expSign) pos++;
            else break;
        }
        BigDecimal v = new BigDecimal(src.substring(start, pos));
        while (pos < src.length() && src.charAt(pos) == PCT) {
            pos++;
            v = v.movePointLeft(2);
        }
        return v;
    }

    // ===== 表示 =====

    static String format(BigDecimal v) {
        String t = formatRaw(v);
        return t.startsWith("-") ? SUB + t.substring(1) : t;
    }

    private static String formatRaw(BigDecimal v) {
        BigDecimal r = v.round(new MathContext(15, RoundingMode.HALF_EVEN)).stripTrailingZeros();
        if (r.signum() == 0) return "0";
        if (r.abs().compareTo(new BigDecimal("1e15")) >= 0 || r.abs().compareTo(new BigDecimal("1e-10")) < 0) {
            return r.toString().replace("E+", "e").replace("E", "e"); // とても大きい／小さい数
        }
        return r.toPlainString();
    }

    /** 3桁ごとにカンマを入れる（式の中の数すべて） */
    static String withCommas(String s) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                int j = i;
                while (j < s.length() && Character.isDigit(s.charAt(j))) j++;
                boolean afterDot = i > 0 && s.charAt(i - 1) == '.';
                boolean exponent = i > 0 && s.charAt(i - 1) == 'e' || (i > 1 && s.charAt(i - 1) == '-' && s.charAt(i - 2) == 'e');
                String digits = s.substring(i, j);
                out.append(afterDot || exponent ? digits : group(digits));
                i = j;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static String group(String d) {
        StringBuilder b = new StringBuilder();
        int n = d.length();
        for (int k = 0; k < n; k++) {
            if (k > 0 && (n - k) % 3 == 0) b.append(',');
            b.append(d.charAt(k));
        }
        return b.toString();
    }

    // ===== 小道具 =====

    private char last() { return expr.charAt(expr.length() - 1); }

    static boolean isOp(char c) { return c == ADD || c == SUB || c == MUL || c == DIV; }

    private String currentNumber() {
        int i = expr.length();
        while (i > 0 && (Character.isDigit(expr.charAt(i - 1)) || expr.charAt(i - 1) == '.')) i--;
        return expr.substring(i);
    }

    private static int digitsIn(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) n++;
        return n;
    }

    /** 画面の回転で消えないように保存・復元 */
    String save() { return (justEvaluated ? "1" : "0") + "\n" + lastExpr + "\n" + expr; }

    void restore(String s) {
        if (s == null) return;
        String[] p = s.split("\n", -1);
        if (p.length != 3) return;
        justEvaluated = p[0].equals("1");
        lastExpr = p[1];
        expr.setLength(0);
        expr.append(p[2]);
    }
}

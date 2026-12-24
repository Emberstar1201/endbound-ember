package com.emberstar.endbounember.client.sorceress;

import java.util.ArrayList;
import java.util.List;

/**
 * 精简 Molang 表达式编译器，仅覆盖星荧模型待机动画（pre_parallel / parallel 系列）用到的语法子集：
 * 算术、比较、逻辑、三元、空值合并（??）、变量读写、函数调用与向量分量读取（.x/.y/.z）。
 * <p>
 * 语法树编译一次后按帧重复求值，避免每帧解析字符串。
 */
final class MolangExpression {
    private MolangExpression() {
    }

    /** 求值上下文：提供变量读写、函数调用与随机数。 */
    interface Context {
        Object getVar(String name);

        void setVar(String name, double value);

        Object call(String function, List<Object> args);

        double randomBetween(double min, double max);
    }

    interface Expr {
        /** 返回 Double / String / double[3] / null（未定义变量）。 */
        Object eval(Context ctx);
    }

    private enum Kind {
        NUMBER, STRING, IDENT, SYMBOL, EOF
    }

    private record Token(Kind kind, String text, double number) {
    }

    /** 把整段语句（以分号分隔）编译为顺序执行的表达式列表。单独出现的字符串字面量视为注释忽略。 */
    static List<Expr> compileProgram(String source) {
        List<Token> tokens = tokenize(source);
        Parser parser = new Parser(tokens);
        return parser.parseProgram();
    }

    /** 单个标量表达式（用于骨骼通道的数值或表达式分量）。 */
    static Expr compileExpression(String source) {
        List<Token> tokens = tokenize(source);
        Parser parser = new Parser(tokens);
        return parser.parseExpr();
    }

    static Expr constant(double value) {
        return ctx -> value;
    }

    static Expr constantVector(double x, double y, double z) {
        double[] vec = {x, y, z};
        return ctx -> vec;
    }

    static double number(Object value) {
        if (value instanceof Double d) {
            return d;
        }
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        if (value instanceof double[] vec) {
            return vec.length > 0 ? vec[0] : 0.0;
        }
        return 0.0;
    }

    // ===== 词法分析 =====
    private static List<Token> tokenize(String src) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        int n = src.length();
        while (i < n) {
            char c = src.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '\'' || c == '"') {
                char quote = c;
                i++;
                StringBuilder sb = new StringBuilder();
                while (i < n && src.charAt(i) != quote) {
                    char ch = src.charAt(i++);
                    if (ch == '\\' && i < n) {
                        ch = src.charAt(i++);
                    }
                    sb.append(ch);
                }
                if (i < n) {
                    i++;
                }
                out.add(new Token(Kind.STRING, sb.toString(), 0.0));
                continue;
            }
            if (Character.isDigit(c) || (c == '.' && i + 1 < n && Character.isDigit(src.charAt(i + 1)))) {
                int start = i;
                while (i < n && (Character.isDigit(src.charAt(i)) || src.charAt(i) == '.')) {
                    i++;
                }
                if (i < n && (src.charAt(i) == 'e' || src.charAt(i) == 'E')) {
                    int save = i;
                    i++;
                    if (i < n && (src.charAt(i) == '+' || src.charAt(i) == '-')) {
                        i++;
                    }
                    if (i < n && Character.isDigit(src.charAt(i))) {
                        while (i < n && Character.isDigit(src.charAt(i))) {
                            i++;
                        }
                    } else {
                        i = save;
                    }
                }
                String text = src.substring(start, i);
                out.add(new Token(Kind.NUMBER, text, Double.parseDouble(text)));
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(src.charAt(i)) || src.charAt(i) == '_' || src.charAt(i) == '.')) {
                    i++;
                }
                out.add(new Token(Kind.IDENT, src.substring(start, i), 0.0));
                continue;
            }
            if (i + 1 < n) {
                String two = src.substring(i, i + 2);
                if (two.equals("??") || two.equals("&&") || two.equals("||") || two.equals("==")
                        || two.equals("!=") || two.equals("<=") || two.equals(">=")) {
                    out.add(new Token(Kind.SYMBOL, two, 0.0));
                    i += 2;
                    continue;
                }
            }
            out.add(new Token(Kind.SYMBOL, String.valueOf(c), 0.0));
            i++;
        }
        out.add(new Token(Kind.EOF, "", 0.0));
        return out;
    }

    // ===== 递归下降语法分析 =====
    private static final class Parser {
        private final List<Token> tokens;
        private int pos;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        List<Expr> parseProgram() {
            List<Expr> statements = new ArrayList<>();
            while (!peek(Kind.EOF, 0)) {
                if (peekSymbol(";")) {
                    pos++;
                    continue;
                }
                if (peek(Kind.STRING, 0)) {
                    // Molang 时间轴里单独出现的字符串是注释
                    pos++;
                    continue;
                }
                if (peek(Kind.IDENT, 0) && peekSymbolAt(1, "=")) {
                    String name = next().text();
                    pos++; // '='
                    Expr value = parseExpr();
                    statements.add(ctx -> {
                        double v = number(value.eval(ctx));
                        ctx.setVar(name, v);
                        return v;
                    });
                } else {
                    statements.add(parseExpr());
                }
                if (peekSymbol(";")) {
                    pos++;
                }
            }
            return statements;
        }

        Expr parseExpr() {
            Expr cond = parseCoalesce();
            if (matchSymbol("?")) {
                Expr whenTrue = parseExpr();
                expectSymbol(":");
                Expr whenFalse = parseExpr();
                return ctx -> number(cond.eval(ctx)) != 0.0 ? whenTrue.eval(ctx) : whenFalse.eval(ctx);
            }
            return cond;
        }

        private Expr parseCoalesce() {
            Expr left = parseOr();
            while (matchSymbol("??")) {
                Expr l = left;
                Expr r = parseOr();
                left = ctx -> {
                    Object v = l.eval(ctx);
                    return v == null ? r.eval(ctx) : v;
                };
            }
            return left;
        }

        private Expr parseOr() {
            Expr left = parseAnd();
            while (matchSymbol("||")) {
                Expr l = left;
                Expr r = parseAnd();
                left = ctx -> number(l.eval(ctx)) != 0.0 || number(r.eval(ctx)) != 0.0 ? 1.0 : 0.0;
            }
            return left;
        }

        private Expr parseAnd() {
            Expr left = parseEquality();
            while (matchSymbol("&&")) {
                Expr l = left;
                Expr r = parseEquality();
                left = ctx -> number(l.eval(ctx)) != 0.0 && number(r.eval(ctx)) != 0.0 ? 1.0 : 0.0;
            }
            return left;
        }

        private Expr parseEquality() {
            Expr left = parseRelational();
            while (true) {
                if (matchSymbol("==")) {
                    Expr l = left;
                    Expr r = parseRelational();
                    left = ctx -> number(l.eval(ctx)) == number(r.eval(ctx)) ? 1.0 : 0.0;
                } else if (matchSymbol("!=")) {
                    Expr l = left;
                    Expr r = parseRelational();
                    left = ctx -> number(l.eval(ctx)) != number(r.eval(ctx)) ? 1.0 : 0.0;
                } else {
                    return left;
                }
            }
        }

        private Expr parseRelational() {
            Expr left = parseAdditive();
            while (true) {
                if (matchSymbol("<")) {
                    Expr l = left;
                    Expr r = parseAdditive();
                    left = ctx -> number(l.eval(ctx)) < number(r.eval(ctx)) ? 1.0 : 0.0;
                } else if (matchSymbol("<=")) {
                    Expr l = left;
                    Expr r = parseAdditive();
                    left = ctx -> number(l.eval(ctx)) <= number(r.eval(ctx)) ? 1.0 : 0.0;
                } else if (matchSymbol(">")) {
                    Expr l = left;
                    Expr r = parseAdditive();
                    left = ctx -> number(l.eval(ctx)) > number(r.eval(ctx)) ? 1.0 : 0.0;
                } else if (matchSymbol(">=")) {
                    Expr l = left;
                    Expr r = parseAdditive();
                    left = ctx -> number(l.eval(ctx)) >= number(r.eval(ctx)) ? 1.0 : 0.0;
                } else {
                    return left;
                }
            }
        }

        private Expr parseAdditive() {
            Expr left = parseMultiplicative();
            while (true) {
                if (matchSymbol("+")) {
                    Expr l = left;
                    Expr r = parseMultiplicative();
                    left = ctx -> number(l.eval(ctx)) + number(r.eval(ctx));
                } else if (matchSymbol("-")) {
                    Expr l = left;
                    Expr r = parseMultiplicative();
                    left = ctx -> number(l.eval(ctx)) - number(r.eval(ctx));
                } else {
                    return left;
                }
            }
        }

        private Expr parseMultiplicative() {
            Expr left = parseUnary();
            while (true) {
                if (matchSymbol("*")) {
                    Expr l = left;
                    Expr r = parseUnary();
                    left = ctx -> number(l.eval(ctx)) * number(r.eval(ctx));
                } else if (matchSymbol("/")) {
                    Expr l = left;
                    Expr r = parseUnary();
                    left = ctx -> {
                        double divisor = number(r.eval(ctx));
                        return divisor == 0.0 ? 0.0 : number(l.eval(ctx)) / divisor;
                    };
                } else {
                    return left;
                }
            }
        }

        private Expr parseUnary() {
            if (matchSymbol("-")) {
                Expr inner = parseUnary();
                return ctx -> -number(inner.eval(ctx));
            }
            if (matchSymbol("!")) {
                Expr inner = parseUnary();
                return ctx -> number(inner.eval(ctx)) == 0.0 ? 1.0 : 0.0;
            }
            if (matchSymbol("+")) {
                return parseUnary();
            }
            return parsePostfix();
        }

        private Expr parsePostfix() {
            Expr expr = parsePrimary();
            while (matchSymbol(".")) {
                if (!peek(Kind.IDENT, 0)) {
                    break;
                }
                String axis = next().text();
                int index = axis.equals("x") ? 0 : axis.equals("y") ? 1 : axis.equals("z") ? 2 : -1;
                if (index < 0) {
                    continue;
                }
                Expr target = expr;
                expr = ctx -> {
                    Object v = target.eval(ctx);
                    if (v instanceof double[] vec && vec.length > index) {
                        return vec[index];
                    }
                    return v;
                };
            }
            return expr;
        }

        private Expr parsePrimary() {
            Token token = next();
            switch (token.kind()) {
                case NUMBER:
                    return constant(token.number());
                case STRING:
                    String text = token.text();
                    return ctx -> text;
                case SYMBOL:
                    if (token.text().equals("(")) {
                        Expr inner = parseExpr();
                        expectSymbol(")");
                        return inner;
                    }
                    // 语法错误：跳过该符号，返回 0 继续容错
                    return constant(0.0);
                case IDENT:
                default:
                    break;
            }
            String name = token.text();
            if (peekSymbol("(")) {
                pos++;
                List<Expr> args = new ArrayList<>();
                if (!peekSymbol(")")) {
                    args.add(parseExpr());
                    while (matchSymbol(",")) {
                        args.add(parseExpr());
                    }
                }
                expectSymbol(")");
                return ctx -> {
                    List<Object> values = new ArrayList<>(args.size());
                    for (Expr arg : args) {
                        values.add(arg.eval(ctx));
                    }
                    return ctx.call(name, values);
                };
            }
            if (name.equals("math.pi") || name.equals("PI")) {
                return constant(Math.PI);
            }
            return ctx -> ctx.getVar(name);
        }

        private Token next() {
            Token token = tokens.get(pos);
            if (token.kind() != Kind.EOF) {
                pos++;
            }
            return token;
        }

        private boolean peek(Kind kind, int offset) {
            int index = pos + offset;
            if (index >= tokens.size()) {
                return kind == Kind.EOF;
            }
            return tokens.get(index).kind() == kind;
        }

        private boolean peekSymbol(String symbol) {
            return peekSymbolAt(0, symbol);
        }

        private boolean peekSymbolAt(int offset, String symbol) {
            int index = pos + offset;
            if (index >= tokens.size()) {
                return false;
            }
            Token token = tokens.get(index);
            return token.kind() == Kind.SYMBOL && token.text().equals(symbol);
        }

        private boolean matchSymbol(String symbol) {
            if (peekSymbol(symbol)) {
                pos++;
                return true;
            }
            return false;
        }

        private void expectSymbol(String symbol) {
            if (peekSymbol(symbol)) {
                pos++;
            }
        }
    }
}

package com.risk.dshr.semver.parser;

/**
 * 版本约束运算符。
 *
 * 用于表示插件依赖声明中的比较操作。
 */
public enum ConstraintOperator {

    /** 精确版本 */
    EQUAL("="),

    /** 大于 */
    GREATER_THAN(">"),

    /** 大于等于 */
    GREATER_THAN_OR_EQUAL(">="),

    /** 小于 */
    LESS_THAN("<"),

    /** 小于等于 */
    LESS_THAN_OR_EQUAL("<="),

    /** Caret 兼容版本 */
    CARET("^"),

    /** Tilde 兼容版本 */
    TILDE("~"),

    /** 通配符 */
    WILDCARD("*");

    private final String symbol;

    ConstraintOperator(String symbol) {
        this.symbol = symbol;
    }

    public String getSymbol() {
        return symbol;
    }

    /**
     * 根据符号解析运算符。
     *
     * @param symbol 运算符字符串
     * @return 对应运算符
     * @throws IllegalArgumentException 不支持的运算符
     */
    public static ConstraintOperator fromSymbol(String symbol) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("运算符不能为空");
        }

        for (ConstraintOperator operator : values()) {
            if (operator.symbol.equals(symbol)) {
                return operator;
            }
        }

        throw new IllegalArgumentException(
                "不支持的版本约束运算符：" + symbol
        );
    }
}

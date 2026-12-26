package com.risk.dshr.semver.parser;

import com.risk.dshr.semver.model.SemanticVersion;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.model.VersionRange;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ConstraintParser 单元测试。
 */
@DisplayName("插件版本约束解析器单元测试")
class ConstraintParserTest {

    private SemanticVersion version(String value) {
        return VersionParser.parse(value);
    }

    @Test
    @DisplayName("解析精确版本")
    void testExactVersion() {

        VersionConstraint result =
                ConstraintParser.parse("1.2.3");

        assertTrue(result.contains(version("1.2.3")));
        assertFalse(result.contains(version("1.2.4")));
        assertEquals(1, result.getBranchCount());
    }

    @Test
    @DisplayName("解析等号精确版本")
    void testEqualOperator() {

        VersionConstraint result =
                ConstraintParser.parse("=1.2.3");

        assertTrue(result.contains(version("1.2.3")));
        assertFalse(result.contains(version("1.2.2")));
    }

    @Test
    @DisplayName("解析任意版本通配符")
    void testAnyWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("*");

        assertTrue(result.isAny());
        assertTrue(result.contains(version("1.0.0")));
        assertTrue(result.contains(version("9.9.9")));
    }

    @Test
    @DisplayName("解析小写 x 通配符")
    void testLowercaseXWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("x");

        assertTrue(result.isAny());
    }

    @Test
    @DisplayName("解析大写 X 通配符")
    void testUppercaseXWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("X");

        assertTrue(result.isAny());
    }

    @Test
    @DisplayName("解析主版本通配符")
    void testMajorWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("1.x");

        assertTrue(result.contains(version("1.0.0")));
        assertTrue(result.contains(version("1.9.9")));

        assertFalse(result.contains(version("2.0.0")));
        assertFalse(result.contains(version("0.9.9")));
    }

    @Test
    @DisplayName("解析主版本星号通配符")
    void testMajorStarWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("1.*");

        assertTrue(result.contains(version("1.5.0")));
        assertFalse(result.contains(version("2.0.0")));
    }

    @Test
    @DisplayName("解析次版本通配符")
    void testMinorWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("1.2.x");

        assertTrue(result.contains(version("1.2.0")));
        assertTrue(result.contains(version("1.2.9")));

        assertFalse(result.contains(version("1.3.0")));
        assertFalse(result.contains(version("1.1.9")));
    }

    @Test
    @DisplayName("解析次版本星号通配符")
    void testMinorStarWildcard() {

        VersionConstraint result =
                ConstraintParser.parse("1.2.*");

        assertTrue(result.contains(version("1.2.5")));
        assertFalse(result.contains(version("1.3.0")));
    }

    @Test
    @DisplayName("解析大于条件")
    void testGreaterThan() {

        VersionConstraint result =
                ConstraintParser.parse(">1.2.3");

        assertFalse(result.contains(version("1.2.3")));
        assertTrue(result.contains(version("1.2.4")));
        assertTrue(result.contains(version("2.0.0")));
    }

    @Test
    @DisplayName("解析大于等于条件")
    void testGreaterThanOrEqual() {

        VersionConstraint result =
                ConstraintParser.parse(">=1.2.3");

        assertTrue(result.contains(version("1.2.3")));
        assertTrue(result.contains(version("1.2.4")));
        assertFalse(result.contains(version("1.2.2")));
    }

    @Test
    @DisplayName("解析小于条件")
    void testLessThan() {

        VersionConstraint result =
                ConstraintParser.parse("<2.0.0");

        assertTrue(result.contains(version("1.9.9")));
        assertFalse(result.contains(version("2.0.0")));
    }

    @Test
    @DisplayName("解析小于等于条件")
    void testLessThanOrEqual() {

        VersionConstraint result =
                ConstraintParser.parse("<=2.0.0");

        assertTrue(result.contains(version("2.0.0")));
        assertTrue(result.contains(version("1.9.9")));
        assertFalse(result.contains(version("2.0.1")));
    }

    @Test
    @DisplayName("解析 Caret 主版本大于零")
    void testCaretMajorGreaterThanZero() {

        VersionConstraint result =
                ConstraintParser.parse("^1.2.3");

        assertTrue(result.contains(version("1.2.3")));
        assertTrue(result.contains(version("1.9.9")));

        assertFalse(result.contains(version("2.0.0")));
        assertFalse(result.contains(version("1.2.2")));
    }

    @Test
    @DisplayName("解析 Caret 主版本为零且次版本大于零")
    void testCaretMajorZero() {

        VersionConstraint result =
                ConstraintParser.parse("^0.2.3");

        assertTrue(result.contains(version("0.2.3")));
        assertTrue(result.contains(version("0.2.9")));

        assertFalse(result.contains(version("0.3.0")));
        assertFalse(result.contains(version("0.2.2")));
    }

    @Test
    @DisplayName("解析 Caret 主次版本均为零")
    void testCaretMajorAndMinorZero() {

        VersionConstraint result =
                ConstraintParser.parse("^0.0.3");

        assertTrue(result.contains(version("0.0.3")));

        assertFalse(result.contains(version("0.0.4")));
        assertFalse(result.contains(version("0.0.2")));
    }

    @Test
    @DisplayName("解析 Tilde 条件")
    void testTilde() {

        VersionConstraint result =
                ConstraintParser.parse("~1.2.3");

        assertTrue(result.contains(version("1.2.3")));
        assertTrue(result.contains(version("1.2.9")));

        assertFalse(result.contains(version("1.3.0")));
        assertFalse(result.contains(version("1.2.2")));
    }

    @Test
    @DisplayName("解析两个 AND 条件")
    void testAndConditions() {

        VersionConstraint result =
                ConstraintParser.parse(">=1.0.0 <2.0.0");

        assertTrue(result.contains(version("1.0.0")));
        assertTrue(result.contains(version("1.5.0")));

        assertFalse(result.contains(version("2.0.0")));
        assertFalse(result.contains(version("0.9.9")));
    }

    @Test
    @DisplayName("解析逗号分隔的 AND 条件")
    void testCommaSeparatedAndConditions() {

        VersionConstraint result =
                ConstraintParser.parse(">=1.0.0, <2.0.0");

        assertTrue(result.contains(version("1.5.0")));
        assertFalse(result.contains(version("2.0.0")));
    }

    @Test
    @DisplayName("解析多个 OR 分支")
    void testOrConditions() {

        VersionConstraint result =
                ConstraintParser.parse(
                        ">=1.0.0 <2.0.0 || >=3.0.0 <4.0.0"
                );

        assertEquals(2, result.getBranchCount());

        assertTrue(result.contains(version("1.5.0")));
        assertTrue(result.contains(version("3.5.0")));

        assertFalse(result.contains(version("2.5.0")));
        assertFalse(result.contains(version("4.0.0")));
    }

    @Test
    @DisplayName("解析 OR 与 AND 混合表达式")
    void testMixedAndOrConditions() {

        VersionConstraint result =
                ConstraintParser.parse(
                        "^1.0.0 || >=3.0.0 <4.0.0"
                );

        assertTrue(result.contains(version("1.5.0")));
        assertTrue(result.contains(version("3.5.0")));

        assertFalse(result.contains(version("2.5.0")));
        assertFalse(result.contains(version("4.0.0")));
    }

    @Test
    @DisplayName("OR 中的无效范围不会影响其他有效分支")
    void testUnsatisfiableOrBranch() {

        VersionConstraint result =
                ConstraintParser.parse(
                        ">=2.0.0 <1.0.0 || 3.0.0"
                );

        assertEquals(1, result.getBranchCount());

        assertTrue(result.contains(version("3.0.0")));
        assertFalse(result.contains(version("2.5.0")));
    }

    @Test
    @DisplayName("所有 OR 分支均不可满足时返回空约束")
    void testAllOrBranchesUnsatisfiable() {

        VersionConstraint result =
                ConstraintParser.parse(
                        ">=2.0.0 <1.0.0 || >=4.0.0 <3.0.0"
                );

        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("解析前后空格")
    void testWhitespace() {

        VersionConstraint result =
                ConstraintParser.parse(
                        "  >=1.0.0   <2.0.0  "
                );

        assertTrue(result.contains(version("1.5.0")));
        assertFalse(result.contains(version("2.0.0")));
    }

    @Test
    @DisplayName("空表达式应抛出异常")
    void testEmptyExpression() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("   ")
        );
    }

    @Test
    @DisplayName("null 表达式应抛出异常")
    void testNullExpression() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse(null)
        );
    }

    @Test
    @DisplayName("OR 运算符左侧为空应抛出异常")
    void testEmptyLeftOrBranch() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("|| 1.0.0")
        );
    }

    @Test
    @DisplayName("OR 运算符右侧为空应抛出异常")
    void testEmptyRightOrBranch() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("1.0.0 ||")
        );
    }

    @Test
    @DisplayName("非法版本号应抛出异常")
    void testInvalidVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("abc")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("1.2")
        );
    }

    @Test
    @DisplayName("不支持的比较运算符应抛出异常")
    void testUnsupportedOperator() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("!=1.2.3")
        );
    }

    @Test
    @DisplayName("非法通配符表达式应抛出异常")
    void testInvalidWildcard() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("1.x.3")
        );
    }

    @Test
    @DisplayName("Caret 缺少版本号应抛出异常")
    void testCaretWithoutVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("^")
        );
    }

    @Test
    @DisplayName("Tilde 缺少版本号应抛出异常")
    void testTildeWithoutVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintParser.parse("~")
        );
    }

    @Test
    @DisplayName("解析预发布版本精确约束")
    void testPrereleaseExactVersion() {

        VersionConstraint result =
                ConstraintParser.parse("1.0.0-alpha");

        assertTrue(
                result.contains(version("1.0.0-alpha"))
        );

        assertFalse(
                result.contains(version("1.0.0"))
        );
    }

    @Test
    @DisplayName("比较器支持预发布版本")
    void testPrereleaseComparator() {

        VersionConstraint result =
                ConstraintParser.parse(">=1.0.0-alpha");

        assertTrue(
                result.contains(version("1.0.0-alpha"))
        );

        assertTrue(
                result.contains(version("1.0.0"))
        );

        assertFalse(
                result.contains(version("0.9.9"))
        );
    }

    @Test
    @DisplayName("运算符枚举能够解析合法符号")
    void testConstraintOperatorFromSymbol() {

        assertEquals(
                ConstraintOperator.GREATER_THAN,
                ConstraintOperator.fromSymbol(">")
        );

        assertEquals(
                ConstraintOperator.GREATER_THAN_OR_EQUAL,
                ConstraintOperator.fromSymbol(">=")
        );

        assertEquals(
                ConstraintOperator.LESS_THAN,
                ConstraintOperator.fromSymbol("<")
        );

        assertEquals(
                ConstraintOperator.LESS_THAN_OR_EQUAL,
                ConstraintOperator.fromSymbol("<=")
        );

        assertEquals(
                ConstraintOperator.EQUAL,
                ConstraintOperator.fromSymbol("=")
        );

        assertEquals(
                ConstraintOperator.CARET,
                ConstraintOperator.fromSymbol("^")
        );

        assertEquals(
                ConstraintOperator.TILDE,
                ConstraintOperator.fromSymbol("~")
        );
    }

    @Test
    @DisplayName("运算符枚举拒绝非法符号")
    void testInvalidConstraintOperator() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintOperator.fromSymbol("!=")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintOperator.fromSymbol(null)
        );
    }
}

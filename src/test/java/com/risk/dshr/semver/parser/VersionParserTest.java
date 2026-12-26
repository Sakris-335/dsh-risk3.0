package com.risk.dshr.semver.parser;

import com.risk.dshr.semver.model.SemanticVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * VersionParser 单元测试。
 *
 * 测试范围：
 * 1. 普通版本解析。
 * 2. 预发布版本解析。
 * 3. 构建元数据解析。
 * 4. 完整版本格式解析。
 * 5. 非法格式识别。
 * 6. 前导零校验。
 * 7. 数值溢出处理。
 */
@DisplayName("语义化版本解析器 VersionParser 单元测试")
class VersionParserTest {

    /**
     * 测试普通版本解析。
     */
    @Test
    @DisplayName("解析普通版本号")
    void testParseNormalVersion() {

        SemanticVersion version =
                VersionParser.parse("1.2.3");

        assertEquals(1, version.getMajor());
        assertEquals(2, version.getMinor());
        assertEquals(3, version.getPatch());

        assertTrue(version.isRelease());
        assertEquals("1.2.3", version.toString());
    }

    /**
     * 测试零版本解析。
     */
    @Test
    @DisplayName("解析零版本号")
    void testParseZeroVersion() {

        SemanticVersion version =
                VersionParser.parse("0.0.0");

        assertEquals(0, version.getMajor());
        assertEquals(0, version.getMinor());
        assertEquals(0, version.getPatch());
    }

    /**
     * 测试较大的正常版本号。
     */
    @Test
    @DisplayName("解析较大版本号")
    void testParseLargeVersion() {

        SemanticVersion version =
                VersionParser.parse("10.20.30");

        assertEquals(10, version.getMajor());
        assertEquals(20, version.getMinor());
        assertEquals(30, version.getPatch());
    }

    /**
     * 测试预发布版本解析。
     */
    @Test
    @DisplayName("解析预发布版本")
    void testParsePrereleaseVersion() {

        SemanticVersion version =
                VersionParser.parse("1.2.3-alpha");

        assertEquals(
                List.of("alpha"),
                version.getPrereleaseIdentifiers()
        );

        assertFalse(version.isRelease());
    }

    /**
     * 测试多个预发布标识符。
     */
    @Test
    @DisplayName("解析多个预发布标识符")
    void testParseMultiplePrereleaseIdentifiers() {

        SemanticVersion version =
                VersionParser.parse("1.2.3-alpha.1.beta");

        assertEquals(
                List.of("alpha", "1", "beta"),
                version.getPrereleaseIdentifiers()
        );
    }

    /**
     * 测试纯数字预发布标识符。
     */
    @Test
    @DisplayName("解析数字预发布标识符")
    void testParseNumericPrerelease() {

        SemanticVersion version =
                VersionParser.parse("1.2.3-123");

        assertEquals(
                List.of("123"),
                version.getPrereleaseIdentifiers()
        );
    }

    /**
     * 测试构建元数据解析。
     */
    @Test
    @DisplayName("解析构建元数据")
    void testParseBuildMetadata() {

        SemanticVersion version =
                VersionParser.parse("1.2.3+build.123");

        assertEquals(
                List.of("build", "123"),
                version.getBuildMetadataIdentifiers()
        );
    }

    /**
     * 测试构建元数据允许前导零。
     */
    @Test
    @DisplayName("构建元数据允许数字前导零")
    void testParseBuildMetadataLeadingZero() {

        SemanticVersion version =
                VersionParser.parse("1.2.3+build.001");

        assertEquals(
                List.of("build", "001"),
                version.getBuildMetadataIdentifiers()
        );
    }

    /**
     * 测试预发布版本和构建元数据同时存在。
     */
    @Test
    @DisplayName("解析完整 SemVer 版本")
    void testParseFullVersion() {

        SemanticVersion version =
                VersionParser.parse(
                        "1.2.3-alpha.1+build.123"
                );

        assertEquals(
                List.of("alpha", "1"),
                version.getPrereleaseIdentifiers()
        );

        assertEquals(
                List.of("build", "123"),
                version.getBuildMetadataIdentifiers()
        );

        assertEquals(
                "1.2.3-alpha.1+build.123",
                version.toString()
        );
    }

    /**
     * 测试预发布版本中的连字符。
     */
    @Test
    @DisplayName("预发布标识符允许连字符")
    void testParseHyphenIdentifier() {

        SemanticVersion version =
                VersionParser.parse("1.2.3-alpha-beta");

        assertEquals(
                List.of("alpha-beta"),
                version.getPrereleaseIdentifiers()
        );
    }

    /**
     * 测试构建元数据中的连字符。
     */
    @Test
    @DisplayName("构建元数据允许连字符")
    void testParseBuildMetadataHyphen() {

        SemanticVersion version =
                VersionParser.parse("1.2.3+build-123");

        assertEquals(
                List.of("build-123"),
                version.getBuildMetadataIdentifiers()
        );
    }

    /**
     * 测试主版本号前导零。
     */
    @Test
    @DisplayName("主版本号不能包含前导零")
    void testMajorLeadingZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("01.2.3")
        );
    }

    /**
     * 测试次版本号前导零。
     */
    @Test
    @DisplayName("次版本号不能包含前导零")
    void testMinorLeadingZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.02.3")
        );
    }

    /**
     * 测试修订版本号前导零。
     */
    @Test
    @DisplayName("修订版本号不能包含前导零")
    void testPatchLeadingZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.03")
        );
    }

    /**
     * 测试预发布数字标识符前导零。
     */
    @Test
    @DisplayName("预发布数字标识符不能包含前导零")
    void testPrereleaseLeadingZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.3-alpha.01")
        );
    }

    /**
     * 测试缺失主版本号。
     */
    @Test
    @DisplayName("缺少主版本号应解析失败")
    void testMissingMajor() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse(".2.3")
        );
    }

    /**
     * 测试缺少次版本号。
     */
    @Test
    @DisplayName("缺少次版本号应解析失败")
    void testMissingMinor() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1..3")
        );
    }

    /**
     * 测试缺少修订版本号。
     */
    @Test
    @DisplayName("缺少修订版本号应解析失败")
    void testMissingPatch() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2")
        );
    }

    /**
     * 测试额外版本字段。
     */
    @Test
    @DisplayName("多余版本字段应解析失败")
    void testExtraVersionComponent() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.3.4")
        );
    }

    /**
     * 测试空预发布标识符。
     */
    @Test
    @DisplayName("空预发布标识符应解析失败")
    void testEmptyPrerelease() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.3-")
        );
    }

    /**
     * 测试空构建元数据。
     */
    @Test
    @DisplayName("空构建元数据应解析失败")
    void testEmptyBuildMetadata() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.3+")
        );
    }

    /**
     * 测试空的点号分隔标识符。
     */
    @Test
    @DisplayName("空标识符应解析失败")
    void testEmptyIdentifier() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.3-alpha..1")
        );
    }

    /**
     * 测试非法字符。
     */
    @Test
    @DisplayName("非法字符应解析失败")
    void testInvalidCharacter() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("1.2.3-alpha_1")
        );
    }

    /**
     * 测试不允许自动处理前后空格。
     */
    @Test
    @DisplayName("前后空格应解析失败")
    void testWhitespace() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse(" 1.2.3 ")
        );
    }

    /**
     * 测试 null。
     */
    @Test
    @DisplayName("null 版本字符串应解析失败")
    void testNullVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse(null)
        );
    }

    /**
     * 测试空字符串。
     */
    @Test
    @DisplayName("空字符串应解析失败")
    void testEmptyVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse("")
        );
    }

    /**
     * 测试主版本号溢出。
     */
    @Test
    @DisplayName("主版本号超出当前整数范围应解析失败")
    void testMajorOverflow() {

        assertThrows(
                IllegalArgumentException.class,
                () -> VersionParser.parse(
                        "2147483648.0.0"
                )
        );
    }

    /**
     * 测试版本对象比较。
     *
     * 验证解析后的对象可以直接参与比较。
     */
    @Test
    @DisplayName("解析结果支持版本比较")
    void testParsedVersionComparison() {

        SemanticVersion v1 =
                VersionParser.parse("1.10.0");

        SemanticVersion v2 =
                VersionParser.parse("1.2.0");

        assertTrue(v1.compareTo(v2) > 0);
    }
}

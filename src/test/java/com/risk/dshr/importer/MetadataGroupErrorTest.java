package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataFileError;
import com.risk.dshr.importer.model.MetadataGroupError;
import com.risk.dshr.importer.model.MetadataGroupParseResult;
import com.risk.dshr.importer.model.MetadataSnapshot;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MetadataGroupErrorTest {

    /**
     * 1. 错误模型在错误码和错误消息为 null 时，
     *    应提供默认值，避免错误对象出现空的核心描述字段。
     */
    @Test
    void shouldApplyDefaultValuesForNullErrorCodeAndMessage() {
        MetadataGroupError groupError = new MetadataGroupError(
                "https://github.com/alice/plugin-a|plugina",
                "PluginA",
                "https://github.com/alice/plugin-a",
                null,
                "plugins[0].versions",
                null,
                "plugins[0]"
        );

        assertEquals(
                "GROUP_PARSE_ERROR",
                groupError.errorCode()
        );

        assertEquals(
                "插件组解析失败",
                groupError.message()
        );

        MetadataFileError fileError = new MetadataFileError(
                null,
                "plugins",
                null,
                "$"
        );

        assertEquals(
                "FILE_PARSE_ERROR",
                fileError.errorCode()
        );

        assertEquals(
                "文件解析失败",
                fileError.message()
        );
    }

    /**
     * 2. 分组解析结果应执行防御性复制，
     *    并正确提供错误状态及成功、失败组数量。
     */
    @Test
    void shouldDefensivelyCopyCollectionsAndCalculateResultStatus() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                "sample-2026",
                ImportFileFormat.JSON,
                List.of(),
                List.of(
                        new MetadataSnapshot.PluginData(
                                "PluginA",
                                "alice",
                                "pkg-a",
                                "https://github.com/alice/pkg-a",
                                null,
                                null,
                                null,
                                List.of()
                        )
                )
        );

        List<MetadataGroupError> groupErrors = new ArrayList<>();
        groupErrors.add(new MetadataGroupError(
                "group-b",
                "PluginB",
                "https://github.com/bob/pkg-b",
                "JSON_PLUGIN_PARSE_ERROR",
                "plugins[1].versions",
                "插件版本数据格式错误",
                "plugins[1]"
        ));

        List<MetadataFileError> fileErrors = new ArrayList<>();
        fileErrors.add(new MetadataFileError(
                "INVALID_DSH_CHANNEL",
                "dshVersions[0].channel",
                "DSH 发布渠道无效",
                "dshVersions[0]"
        ));

        MetadataGroupParseResult result =
                new MetadataGroupParseResult(
                        snapshot,
                        groupErrors,
                        fileErrors
                );

        // 修改原始集合不应影响解析结果。
        groupErrors.clear();
        fileErrors.clear();

        assertEquals(1, result.groupErrors().size());
        assertEquals(1, result.fileErrors().size());

        assertTrue(result.hasGroupErrors());
        assertTrue(result.hasFileErrors());
        assertTrue(result.hasErrors());
        assertFalse(result.isCompletelySuccessful());

        assertEquals(1, result.successfulGroupCount());
        assertEquals(1, result.failedGroupCount());
        assertTrue(result.hasSuccessfulGroups());

        // 返回的集合本身也不允许被外部修改。
        assertThrows(
                UnsupportedOperationException.class,
                () -> result.groupErrors().clear()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.fileErrors().clear()
        );
    }
}
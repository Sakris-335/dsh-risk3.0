package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataGroupParseResult;
import com.risk.dshr.importer.model.MetadataSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MetadataGroupParsingServiceTest {

    private CsvMetadataParser csvParser;
    private JsonMetadataParser jsonParser;
    private MetadataValidator validator;
    private MetadataGroupParsingService service;

    @BeforeEach
    void setUp() {
        csvParser = new CsvMetadataParser();
        jsonParser = new JsonMetadataParser(
                JsonMapper.builder().build()
        );
        validator = new MetadataValidator();

        service = new MetadataGroupParsingService(
                csvParser,
                jsonParser,
                validator
        );
    }

    /**
     * 1. CSV 中一个插件组解析失败时，
     *    不应影响其他合法插件组的导入。
     */
    @Test
    void shouldKeepSuccessfulCsvGroupsWhenAnotherGroupFails() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                PluginA,alice,pkg-a,https://github.com/alice/pkg-a,合法插件,,,1.0.0,,,,,,,,,
                PluginB,bob,pkg-b,https://github.com/bob/pkg-b,非法插件,,,1.0.0,,,,,core,,,,
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.CSV,
                csv
        );

        assertNotNull(result);
        assertFalse(result.snapshot().plugins().isEmpty());
        assertTrue(
                result.snapshot().plugins().stream()
                        .anyMatch(plugin -> "PluginA".equals(plugin.name()))
        );
        assertTrue(result.hasGroupErrors());
        assertTrue(result.hasErrors());
    }

    /**
     * 2. 同一插件组中的多行数据发生冲突时，
     *    应将错误归属于该插件组，而不是影响其他组。
     */
    @Test
    void shouldIsolateCsvRowsBelongingToSamePluginGroup() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                PluginA,alice,pkg-a,https://github.com/alice/pkg-a,,,,1.0.0,,,,,,,,,
                PluginA,alice,pkg-a,https://github.com/alice/pkg-a,,,,1.0.0,,,,core,>=1.0.0,1.0.0,SUPPORTED,
                PluginA,alice,pkg-a,https://github.com/alice/pkg-a,,,,1.0.0,,,,core,>=2.0.0,1.1.0,SUPPORTED,
                PluginB,bob,pkg-b,https://github.com/bob/pkg-b,,,,1.0.0,,,,,,,,,
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.CSV,
                csv
        );

        assertNotNull(result);

        assertTrue(
                result.snapshot().plugins().stream()
                        .anyMatch(plugin -> "PluginB".equals(plugin.name()))
        );

        assertTrue(result.hasGroupErrors());

        assertTrue(
                result.groupErrors().stream()
                        .anyMatch(error ->
                                "PluginA".equals(error.pluginName())
                        )
        );
    }

    /**
     * 3. CSV 表头结构错误属于文件级错误，
     *    不应被错误归类为某个插件组解析失败。
     */
    @Test
    void shouldReportCsvStructuralErrorsAsFileErrors() {
        String csv = """
                name,repoUrl
                PluginA,https://github.com/alice/pkg-a
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.CSV,
                csv
        );

        assertNotNull(result);
        assertTrue(result.hasFileErrors());
        assertTrue(result.groupErrors().isEmpty());
        assertTrue(result.snapshot().plugins().isEmpty());
    }

    /**
     * 4. JSON 中单个插件节点解析失败时，
     *    应保留其他合法插件节点。
     */
    @Test
    void shouldKeepSuccessfulJsonPluginsWhenAnotherPluginFails() {
        String json = """
                {
                  "datasetVersion": "sample-2026",
                  "plugins": [
                    {
                      "name": "PluginA",
                      "authorPrefix": "alice",
                      "packageName": "pkg-a",
                      "repoUrl": "https://github.com/alice/pkg-a",
                      "versions": [
                        {
                          "version": "1.0.0"
                        }
                      ]
                    },
                    {
                      "name": "PluginB",
                      "authorPrefix": "bob",
                      "packageName": "pkg-b",
                      "repoUrl": "https://github.com/bob/pkg-b",
                      "versions": {}
                    }
                  ]
                }
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.JSON,
                json
        );

        assertNotNull(result);

        assertTrue(
                result.snapshot().plugins().stream()
                        .anyMatch(plugin -> "PluginA".equals(plugin.name()))
        );

        assertFalse(
                result.snapshot().plugins().stream()
                        .anyMatch(plugin -> "PluginB".equals(plugin.name()))
        );

        assertTrue(result.hasGroupErrors());
    }

    /**
     * 5. JSON 语法错误属于文件级错误。
     */
    @Test
    void shouldReportInvalidJsonAsFileError() {
        String json = """
                {
                  "plugins": [
                    { "name": "PluginA" }
                  ],
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.JSON,
                json
        );

        assertNotNull(result);
        assertTrue(result.hasFileErrors());
        assertTrue(result.groupErrors().isEmpty());
        assertTrue(result.snapshot().plugins().isEmpty());
    }

    /**
     * 6. JSON plugins 数组中出现非对象节点时，
     *    应记录对应插件组错误，同时继续处理其他节点。
     */
    @Test
    void shouldIsolateNonObjectJsonPluginNodes() {
        String json = """
                {
                  "plugins": [
                    123,
                    {
                      "name": "PluginA",
                      "authorPrefix": "alice",
                      "packageName": "pkg-a",
                      "repoUrl": "https://github.com/alice/pkg-a",
                      "versions": [
                        {
                          "version": "1.0.0"
                        }
                      ]
                    }
                  ]
                }
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.JSON,
                json
        );

        assertNotNull(result);

        assertEquals(
                1,
                result.snapshot().plugins().size()
        );

        assertEquals(
                "PluginA",
                result.snapshot().plugins().get(0).name()
        );

        assertTrue(result.hasGroupErrors());
    }

    /**
     * 7. 独立插件组校验必须保留原始插件索引，
     *    不能因为前面的插件组解析失败而重新编号。
     */
    @Test
    void shouldPreserveOriginalPluginIndexDuringGroupValidation() {
        MetadataSnapshot.PluginData invalidPlugin =
                new MetadataSnapshot.PluginData(
                        null,
                        "alice",
                        "pkg-a",
                        "https://github.com/alice/pkg-a",
                        null,
                        null,
                        null,
                        List.of(
                                new MetadataSnapshot.PluginVersionData(
                                        "1.0.0",
                                        null,
                                        null,
                                        null,
                                        null,
                                        List.of(),
                                        List.of()
                                )
                        )
                );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validatePluginGroup(invalidPlugin, 4);

        assertFalse(issues.isEmpty());

        assertTrue(
                issues.stream().anyMatch(issue ->
                        issue.fieldPath().equals("plugins[4].name")
                )
        );
    }

    /**
     * 8. 全局 DSH 版本校验失败应产生文件级错误，
     *    不应错误归属于某个插件组。
     */
    @Test
    void shouldReportInvalidGlobalDshVersionAsFileError() {
        String json = """
                {
                  "dshVersions": [
                    {
                      "version": "1.0.0",
                      "channel": "INVALID_CHANNEL"
                    }
                  ],
                  "plugins": [
                    {
                      "name": "PluginA",
                      "authorPrefix": "alice",
                      "packageName": "pkg-a",
                      "repoUrl": "https://github.com/alice/pkg-a",
                      "versions": [
                        {
                          "version": "1.0.0"
                        }
                      ]
                    }
                  ]
                }
                """;

        MetadataGroupParseResult result = service.parseGroups(
                ImportFileFormat.JSON,
                json
        );

        assertNotNull(result);

        assertEquals(
                1,
                result.snapshot().plugins().size()
        );

        assertTrue(result.hasFileErrors());
        assertTrue(result.groupErrors().isEmpty());

        assertTrue(
                result.fileErrors().stream()
                        .anyMatch(error ->
                                "INVALID_DSH_CHANNEL".equals(
                                        error.errorCode()
                                )
                        )
        );
    }
}
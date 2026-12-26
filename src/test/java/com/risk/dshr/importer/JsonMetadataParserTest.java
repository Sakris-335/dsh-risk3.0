package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class JsonMetadataParserTest {

    private JsonMetadataParser parser;

    @BeforeEach
    void setUp() {
        parser = new JsonMetadataParser(
                JsonMapper.builder().build()
        );
    }

    @Test
    void shouldParseNestedJsonSnapshot() {
        String json = """
                {
                  "datasetVersion": "sample-2026-10",
                  "dshVersions": [
                    {
                      "version": "1.0.0",
                      "channel": "STABLE",
                      "releaseDate": "2026-10-01",
                      "sourceUrl": "https://example.com/releases/1.0.0"
                    },
                    {
                      "version": "1.1.0",
                      "channel": "STABLE",
                      "releaseDate": "2026-10-20"
                    }
                  ],
                  "plugins": [
                    {
                      "name": "PluginA",
                      "authorPrefix": "alice",
                      "packageName": "dsh-plugin-a",
                      "repoUrl": "https://github.com/alice/dsh-plugin-a",
                      "summary": "示例插件",
                      "description": "完整描述",
                      "versions": [
                        {
                          "version": "1.0.0",
                          "packageVersion": "1.0.0",
                          "releaseDate": "2026-10-01",
                          "releaseNotes": "首次发布",
                          "dependencies": [
                            {
                              "name": "core",
                              "constraint": ">=2.0.0 <3.0.0",
                              "evidenceUrl": "https://example.com/dependency"
                            }
                          ],
                          "claims": [
                            {
                              "dshVersion": "1.0.0",
                              "supportStatus": "SUPPORTED"
                            },
                            {
                              "dshVersion": "1.1.0",
                              "supportStatus": "UNSUPPORTED"
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """;

        MetadataSnapshot snapshot = parser.parse(json);

        assertEquals(ImportFileFormat.JSON, snapshot.sourceFormat());
        assertEquals("sample-2026-10", snapshot.datasetVersion());

        assertEquals(2, snapshot.dshVersions().size());
        assertEquals(1, snapshot.plugins().size());

        MetadataSnapshot.PluginData plugin = snapshot.plugins().get(0);

        assertEquals("PluginA", plugin.name());
        assertEquals("完整描述", plugin.description());

        MetadataSnapshot.PluginVersionData version =
                plugin.versions().get(0);

        assertEquals(1, version.dependencies().size());
        assertEquals(2, version.claims().size());

        assertEquals(
                ">=2.0.0 <3.0.0",
                version.dependencies().get(0).constraint()
        );
    }

    @Test
    void shouldParseMultiplePluginVersions() {
        String json = """
                {
                  "plugins": [
                    {
                      "name": "PluginA",
                      "repoUrl": "https://github.com/a/a",
                      "versions": [
                        { "version": "1.0.0" },
                        { "version": "2.0.0" }
                      ]
                    }
                  ]
                }
                """;

        MetadataSnapshot snapshot = parser.parse(json);

        assertEquals(
                2,
                snapshot.plugins().get(0).versions().size()
        );
    }

    @Test
    void shouldAllowOptionalArraysToBeAbsent() {
        String json = """
                {
                  "plugins": [
                    {
                      "name": "PluginA",
                      "repoUrl": "https://github.com/a/a",
                      "versions": [
                        { "version": "1.0.0" }
                      ]
                    }
                  ]
                }
                """;

        MetadataSnapshot snapshot = parser.parse(json);

        assertTrue(snapshot.dshVersions().isEmpty());
        assertTrue(
                snapshot.plugins().get(0)
                        .versions().get(0)
                        .dependencies().isEmpty()
        );
    }

    @Test
    void shouldRejectInvalidDate() {
        String json = """
                {
                  "dshVersions": [
                    {
                      "version": "1.0.0",
                      "channel": "STABLE",
                      "releaseDate": "2026/10/01"
                    }
                  ],
                  "plugins": []
                }
                """;

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(json)
        );

        assertTrue(exception.getMessage().contains("releaseDate"));
    }

    @Test
    void shouldRejectNonArrayPlugins() {
        String json = """
                {
                  "plugins": {}
                }
                """;

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(json)
        );
    }

    @Test
    void shouldRejectInvalidJson() {
        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse("{ invalid json }")
        );
    }
}
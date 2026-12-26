package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CsvMetadataParserTest {

    private CsvMetadataParser parser;

    @BeforeEach
    void setUp() {
        parser = new CsvMetadataParser();
    }

    @Test
    void shouldParseSampleCsvAndGroupPluginVersions() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                PluginA,alice,dsh-plugin-a,https://github.com/alice/dsh-plugin-a,示例插件 A,,,1.0.0,1.0.0,,2026-10-01,,core,">=2.0.0 <3.0.0",1.0.0,SUPPORTED,
                PluginA,alice,dsh-plugin-a,https://github.com/alice/dsh-plugin-a,示例插件 A,,,1.0.0,1.0.0,,2026-10-01,,core,">=2.0.0 <3.0.0",1.1.0,SUPPORTED,
                PluginB,alice,dsh-plugin-b,https://github.com/alice/dsh-plugin-b,示例插件 B,,,1.0.0,1.0.0,,2026-10-02,,core,">=2.5.0 <4.0.0",1.0.0,SUPPORTED,
                """;

        MetadataSnapshot snapshot = parser.parse(csv);

        assertEquals(ImportFileFormat.CSV, snapshot.sourceFormat());
        assertEquals(2, snapshot.plugins().size());

        MetadataSnapshot.PluginData pluginA = snapshot.plugins().get(0);

        assertEquals("PluginA", pluginA.name());
        assertEquals(1, pluginA.versions().size());

        MetadataSnapshot.PluginVersionData version =
                pluginA.versions().get(0);

        assertEquals("1.0.0", version.version());
        assertEquals(1, version.dependencies().size());
        assertEquals(2, version.claims().size());

        assertEquals(
                ">=2.0.0 <3.0.0",
                version.dependencies().get(0).constraint()
        );
    }

    @Test
    void shouldSupportUtf8Bom() {
        String csv = "\uFEFF"
                + "name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl\n"
                + "插件甲,alice,pkg-a,https://github.com/a/a,中文简介,,,1.0.0,,,,,,,,,";

        MetadataSnapshot snapshot = parser.parse(csv);

        assertEquals("插件甲", snapshot.plugins().get(0).name());
    }

    @Test
    void shouldSupportQuotedCommaAndNewline() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                "Plugin, A",alice,pkg-a,https://github.com/a/a,"第一行,
                第二行",,,1.0.0,,,,,,,,,
                """;

        MetadataSnapshot snapshot = parser.parse(csv);

        assertEquals("Plugin, A", snapshot.plugins().get(0).name());
        assertTrue(
                snapshot.plugins().get(0).summary().contains("第二行")
        );
    }

    @Test
    void shouldRejectMissingRequiredHeader() {
        String csv = """
                name,repoUrl
                PluginA,https://github.com/a/a
                """;

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(csv)
        );

        assertTrue(exception.getMessage().contains("缺少必要列"));
    }

    @Test
    void shouldRejectIncompleteDependency() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                PluginA,alice,pkg-a,https://github.com/a/a,,,,1.0.0,,,,,core,,,,
                """;

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(csv)
        );

        assertTrue(exception.getMessage().contains("rawConstraint"));
    }

    @Test
    void shouldRejectConflictingDuplicateDependency() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                PluginA,alice,pkg-a,https://github.com/a/a,,,,1.0.0,,,,core,>=1.0.0,1.0.0,SUPPORTED,
                PluginA,alice,pkg-a,https://github.com/a/a,,,,1.0.0,,,,core,>=2.0.0,1.1.0,SUPPORTED,
                """;

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(csv)
        );
    }

    @Test
    void shouldNotMergeSameNamePluginsFromDifferentRepositories() {
        String csv = """
                name,authorPrefix,packageName,repoUrl,summary,description,publisher,version,packageVersion,releaseNotes,releaseDate,sourceUrl,dependencyName,rawConstraint,hostVersion,supportStatus,evidenceUrl
                formatter,alice,pkg-a,https://github.com/alice/formatter,,,,1.0.0,,,,,,,,,
                formatter,bob,pkg-b,https://github.com/bob/formatter,,,,1.0.0,,,,,,,,,
                """;

        MetadataSnapshot snapshot = parser.parse(csv);

        assertEquals(2, snapshot.plugins().size());
        assertEquals(
                "https://github.com/alice/formatter",
                snapshot.plugins().get(0).repoUrl()
        );
        assertEquals(
                "https://github.com/bob/formatter",
                snapshot.plugins().get(1).repoUrl()
        );
    }
}
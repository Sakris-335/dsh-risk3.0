package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MetadataValidatorTest {

    private MetadataValidator validator;

    @BeforeEach
    void setUp() {
        validator = new MetadataValidator();
    }

    @Test
    void shouldAcceptValidSnapshot() {
        MetadataSnapshot snapshot = validSnapshot();

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.isEmpty());
    }

    @Test
    void shouldRejectMissingPluginName() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                "sample",
                ImportFileFormat.JSON,
                List.of(),
                List.of(new PluginData(
                        null,
                        "alice",
                        "pkg-a",
                        "https://github.com/alice/pkg-a",
                        null,
                        null,
                        null,
                        List.of(new PluginVersionData(
                                "1.0.0",
                                "1.0.0",
                                null,
                                null,
                                null,
                                List.of(),
                                List.of()
                        ))
                ))
        );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.stream().anyMatch(
                issue -> issue.fieldPath().equals("plugins[0].name")
        ));
    }

    @Test
    void shouldRejectInvalidRepositoryUrl() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                null,
                ImportFileFormat.JSON,
                List.of(),
                List.of(new PluginData(
                        "PluginA",
                        null,
                        null,
                        "file:///tmp/plugin",
                        null,
                        null,
                        null,
                        List.of(new PluginVersionData(
                                "1.0.0",
                                null,
                                null,
                                null,
                                null,
                                List.of(),
                                List.of()
                        ))
                ))
        );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.stream().anyMatch(
                issue -> issue.errorCode().equals("INVALID_URL")
        ));
    }

    @Test
    void shouldRejectInvalidSemver() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                null,
                ImportFileFormat.JSON,
                List.of(),
                List.of(new PluginData(
                        "PluginA",
                        null,
                        null,
                        "https://github.com/a/a",
                        null,
                        null,
                        null,
                        List.of(new PluginVersionData(
                                "1.0",
                                null,
                                null,
                                null,
                                null,
                                List.of(),
                                List.of()
                        ))
                ))
        );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.stream().anyMatch(
                issue -> issue.errorCode().equals("INVALID_SEMVER")
        ));
    }

    @Test
    void shouldRejectInvalidSupportStatus() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                null,
                ImportFileFormat.JSON,
                List.of(),
                List.of(new PluginData(
                        "PluginA",
                        null,
                        null,
                        "https://github.com/a/a",
                        null,
                        null,
                        null,
                        List.of(new PluginVersionData(
                                "1.0.0",
                                null,
                                null,
                                null,
                                null,
                                List.of(),
                                List.of(new ClaimData(
                                        "1.0.0",
                                        "MAYBE",
                                        null
                                ))
                        ))
                ))
        );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.stream().anyMatch(
                issue -> issue.errorCode().equals("INVALID_SUPPORT_STATUS")
        ));
    }

    @Test
    void shouldRejectDuplicateDependencyNames() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                null,
                ImportFileFormat.JSON,
                List.of(),
                List.of(new PluginData(
                        "PluginA",
                        null,
                        null,
                        "https://github.com/a/a",
                        null,
                        null,
                        null,
                        List.of(new PluginVersionData(
                                "1.0.0",
                                null,
                                null,
                                null,
                                null,
                                List.of(
                                        new DependencyData(
                                                "core",
                                                ">=1.0.0",
                                                null
                                        ),
                                        new DependencyData(
                                                "CORE",
                                                ">=2.0.0",
                                                null
                                        )
                                ),
                                List.of()
                        ))
                ))
        );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.stream().anyMatch(
                issue -> issue.errorCode().equals("DUPLICATE_DEPENDENCY")
        ));
    }

    @Test
    void shouldRejectDuplicatePluginVersion() {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                null,
                ImportFileFormat.JSON,
                List.of(),
                List.of(new PluginData(
                        "PluginA",
                        null,
                        null,
                        "https://github.com/a/a",
                        null,
                        null,
                        null,
                        List.of(
                                new PluginVersionData(
                                        "1.0.0",
                                        null,
                                        null,
                                        null,
                                        null,
                                        List.of(),
                                        List.of()
                                ),
                                new PluginVersionData(
                                        "1.0.0",
                                        null,
                                        null,
                                        null,
                                        null,
                                        List.of(),
                                        List.of()
                                )
                        )
                ))
        );

        List<MetadataValidator.ValidationIssue> issues =
                validator.validate(snapshot);

        assertTrue(issues.stream().anyMatch(
                issue -> issue.errorCode().equals("DUPLICATE_PLUGIN_VERSION")
        ));
    }

    private MetadataSnapshot validSnapshot() {
        return new MetadataSnapshot(
                "sample-2026-10",
                ImportFileFormat.JSON,
                List.of(new DshVersionData(
                        "1.0.0",
                        "STABLE",
                        null,
                        "https://example.com/dsh/1.0.0"
                )),
                List.of(new PluginData(
                        "PluginA",
                        "alice",
                        "dsh-plugin-a",
                        "https://github.com/alice/dsh-plugin-a",
                        "示例插件",
                        "插件描述",
                        null,
                        List.of(new PluginVersionData(
                                "1.0.0",
                                "1.0.0",
                                null,
                                null,
                                null,
                                List.of(new DependencyData(
                                        "core",
                                        ">=2.0.0 <3.0.0",
                                        null
                                )),
                                List.of(new ClaimData(
                                        "1.0.0",
                                        "SUPPORTED",
                                        null
                                ))
                        ))
                ))
        );
    }
}
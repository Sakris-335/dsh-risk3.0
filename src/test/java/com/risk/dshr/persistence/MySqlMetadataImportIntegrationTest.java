package com.risk.dshr.persistence;

import com.risk.dshr.config.AdminBootstrapRunner;
import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.service.MetadataImportPersistenceService;
import com.risk.dshr.service.MetadataImportService;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import com.risk.dshr.service.dto.MetadataImportRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
class MySqlMetadataImportIntegrationTest {

    @Autowired
    private MetadataImportService metadataImportService;

    @Autowired
    private MetadataImportPersistenceService persistenceService;

    @Autowired
    private ImportBatchRepository batchRepository;

    @Autowired
    private ImportBatchDetailRepository detailRepository;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    @Autowired
    private PluginDependencyRepository dependencyRepository;

    @Autowired
    private CompatibilityClaimRepository claimRepository;

    @Autowired
    private ReviewTaskRepository reviewTaskRepository;

    private String suffix() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    private String repoUrl(String suffix) {
        return "https://example.com/plugins/" + suffix;
    }

    /**
     * 构造一个包含一个插件版本的 JSON 插件组。
     */
    private String pluginJson(
            String name,
            String repoUrl,
            boolean withDependency,
            boolean withClaim
    ) {
        return pluginJson(
                name,
                repoUrl,
                withDependency,
                withClaim,
                "1.0.0"
        );
    }

    private String pluginJson(
            String name,
            String repoUrl,
            boolean withDependency,
            boolean withClaim,
            String packageVersion
    ) {
        String dependencies = withDependency
                ? """
                  "dependencies": [
                    {
                      "name": "shared-core",
                      "constraint": ">=1.0.0 <2.0.0"
                    }
                  ],
                  """
                : "";

        String claims = withClaim
                ? """
                  "claims": [
                    {
                      "dshVersion": "1.0.0",
                      "supportStatus": "SUPPORTED"
                    }
                  ]
                  """
                : """
                  "claims": []
                  """;

        return """
                {
                  "name": "%s",
                  "authorPrefix": "integration-test",
                  "packageName": "test-package",
                  "repoUrl": "%s",
                  "summary": "MySQL metadata import integration test",
                  "versions": [
                    {
                      "version": "1.0.0",
                      "packageVersion": "%s",
                      %s
                      %s
                    }
                  ]
                }
                """.formatted(
                escapeJson(name),
                escapeJson(repoUrl),
                escapeJson(packageVersion),
                dependencies,
                claims
        );
    }

    private String jsonDocument(String... plugins) {
        return """
                {
                  "datasetVersion": "mysql-import-test",
                  "dshVersions": [
                    {
                      "version": "1.0.0",
                      "channel": "STABLE",
                      "releaseDate": "2026-01-01",
                      "sourceUrl": "https://example.com/dsh/1.0.0"
                    }
                  ],
                  "plugins": [
                    %s
                  ]
                }
                """.formatted(String.join(",", plugins));
    }

    private String escapeJson(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }

    private MetadataImportBatchResponse importJson(
            String fileName,
            String content
    ) {
        return metadataImportService.importMetadata(
                new MetadataImportRequest(
                        fileName,
                        ImportFileFormat.JSON,
                        content
                )
        );
    }

    private String normalizeRepoUrl(String value) {
        String normalized = value.trim().toLowerCase();

        while (normalized.endsWith("/")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 1
            );
        }

        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 4
            );
        }

        return normalized;
    }

    /**
     * B4-01：
     * 验证完整插件组写入、来源标识、审核任务和批次明细。
     */
    @Test
    void shouldImportPluginGroupAndPersistReviewTasks() {
        String suffix = suffix();
        String pluginName = "mysql-import-" + suffix;
        String repositoryUrl = repoUrl(suffix);

        String content = jsonDocument(
                pluginJson(
                        pluginName,
                        repositoryUrl,
                        true,
                        true
                )
        );

        MetadataImportBatchResponse response = importJson(
                "mysql-import-" + suffix + ".json",
                content
        );

        assertEquals(ImportBatchStatus.COMPLETED, response.status());
        assertEquals(1, response.totalPlugins());
        assertEquals(1, response.successCount());
        assertEquals(0, response.failedCount());

        ImportBatch batch = batchRepository.findById(
                response.batchId()
        ).orElseThrow();

        SysUser systemUser = sysUserRepository.findByUsername(
                AdminBootstrapRunner.SYSTEM_METADATA_IMPORT_USERNAME
        ).orElseThrow();

        assertEquals(
                systemUser.getId(),
                batch.getCreatedBy().getId()
        );
        assertEquals(UserRole.PUBLISHER, systemUser.getRole());

        assertEquals(UserRole.PUBLISHER, systemUser.getRole());
        assertEquals(UserStatus.ACTIVE, systemUser.getStatus());

        Plugin plugin = pluginRepository.findAll()
                .stream()
                .filter(item ->
                        item.getName().equals(pluginName)
                                && item.getRepoUrlNorm().equals(
                                        normalizeRepoUrl(repositoryUrl)
                                )
                )
                .findFirst()
                .orElseThrow();

        assertEquals(PluginStatus.PENDING, plugin.getStatus());
        assertEquals(systemUser.getId(), plugin.getPublisher().getId());

        PluginVersion version = pluginVersionRepository.findAll()
                .stream()
                .filter(item ->
                        item.getPlugin().getId().equals(plugin.getId())
                )
                .findFirst()
                .orElseThrow();

        assertEquals(PluginVersionStatus.ACTIVE, version.getStatus());

        PluginDependency dependency = dependencyRepository
                .findByPluginVersion_Id(version.getId())
                .stream()
                .filter(item ->
                        item.getDependencyName().equals("shared-core")
                )
                .findFirst()
                .orElseThrow();

        assertEquals(
                DependencySourceType.IMPORT,
                dependency.getSourceType()
        );
        assertEquals(
                DependencyParseStatus.PARSED,
                dependency.getParseStatus()
        );

        CompatibilityClaim claim = claimRepository
                .findByPluginVersion_Id(version.getId())
                .stream()
                .findFirst()
                .orElseThrow();

        assertEquals(ClaimSourceType.IMPORT, claim.getSourceType());
        assertEquals(
                ClaimReviewStatus.PENDING,
                claim.getReviewStatus()
        );
        assertEquals(systemUser.getId(), claim.getCreatedBy().getId());

        assertTrue(
                reviewTaskRepository.existsByTargetTypeAndTargetIdAndStatus(
                        ReviewTargetType.PLUGIN,
                        plugin.getId(),
                        ReviewTaskStatus.PENDING
                )
        );

        assertTrue(
                reviewTaskRepository.existsByTargetTypeAndTargetIdAndStatus(
                        ReviewTargetType.CLAIM,
                        claim.getId(),
                        ReviewTaskStatus.PENDING
                )
        );

        List<ImportBatchDetail> details =
                detailRepository.findByBatch_IdOrderByIdAsc(
                        response.batchId()
                );

        assertEquals(1, details.size());
        assertEquals(ImportDetailStatus.IMPORTED, details.get(0).getStatus());
        assertEquals(pluginName, details.get(0).getPluginName());
    }

    /**
     * B4-02：
     * 验证相同文件 SHA 的幂等行为，以及数据库唯一约束。
     */
    @Test
    void shouldReturnExistingBatchAndRejectDuplicateShaAtDatabaseLevel() {
        String suffix = suffix();

        String content = jsonDocument(
                pluginJson(
                        "sha-test-" + suffix,
                        repoUrl(suffix),
                        false,
                        false
                )
        );

        MetadataImportBatchResponse first = importJson(
                "sha-test-" + suffix + ".json",
                content
        );

        long batchCount = batchRepository.count();

        MetadataImportBatchResponse second = importJson(
                "renamed-" + suffix + ".json",
                content
        );

        assertEquals(first.batchId(), second.batchId());
        assertEquals(batchCount, batchRepository.count());

        ImportBatch original = batchRepository.findById(
                first.batchId()
        ).orElseThrow();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> persistenceService.createBatch(
                        "duplicate-" + suffix + ".json",
                        ImportFileFormat.JSON,
                        original.getFileSha256(),
                        "duplicate-test"
                )
        );

        assertEquals(
                batchCount,
                batchRepository.count()
        );
    }

    /**
     * B4-03：
     * 通过超长 pluginKey 触发明细插入失败。
     *
     * 插件、版本和审核任务此前已经写入，
     * 但全部必须随插件组 REQUIRES_NEW 事务一起回滚。
     */
    @Test
    void shouldRollbackEntirePluginGroupWhenDetailInsertFails() {
        String suffix = suffix();

        String longName = "n".repeat(150);
        String longRepoUrl =
                "https://example.com/" + "x".repeat(470);

        assertTrue(
                (longRepoUrl + "|" + longName).length() > 600
        );

        long reviewTaskBaseline = reviewTaskRepository.count();

        String content = jsonDocument(
                pluginJson(
                        longName,
                        longRepoUrl,
                        true,
                        false
                )
        );

        MetadataImportBatchResponse response = importJson(
                "rollback-" + suffix + ".json",
                content
        );

        assertEquals(ImportBatchStatus.FAILED, response.status());
        assertEquals(1, response.totalPlugins());
        assertEquals(0, response.successCount());
        assertEquals(1, response.failedCount());

        assertFalse(
                pluginRepository.existsByRepoUrlNormAndName(
                        normalizeRepoUrl(longRepoUrl),
                        longName
                )
        );

        assertEquals(
                reviewTaskBaseline,
                reviewTaskRepository.count()
        );

        List<ImportBatchDetail> details =
                detailRepository.findByBatch_IdOrderByIdAsc(
                        response.batchId()
                );

        assertEquals(1, details.size());
        assertEquals(
                ImportDetailStatus.FAILED,
                details.get(0).getStatus()
        );
        assertEquals(
                "IMPORT_GROUP_WRITE_FAILED",
                details.get(0).getErrorCode()
        );
    }

    /**
     * B4-04：
     * 一个插件组失败、另一个插件组成功。
     *
     * 验证组级事务相互独立，批次最终为 PARTIAL。
     */
    @Test
    void shouldCommitSuccessfulGroupWhenAnotherGroupRollsBack() {
        String suffix = suffix();

        String successfulName = "success-" + suffix;
        String successfulRepo = repoUrl("success-" + suffix);

        String failedName = "fail-" + suffix;
        String failedRepo = repoUrl("fail-" + suffix);

        long reviewTaskBaseline = reviewTaskRepository.count();

        String content = jsonDocument(
                pluginJson(
                        successfulName,
                        successfulRepo,
                        true,
                        false
                ),
                pluginJson(
                        failedName,
                        failedRepo,
                        true,
                        false,
                        "1".repeat(81)
                )
        );

        MetadataImportBatchResponse response = importJson(
                "partial-" + suffix + ".json",
                content
        );

        assertEquals(ImportBatchStatus.PARTIAL, response.status());
        assertEquals(2, response.totalPlugins());
        assertEquals(1, response.successCount());
        assertEquals(0, response.skippedCount());
        assertEquals(1, response.failedCount());

        assertTrue(
                pluginRepository.existsByRepoUrlNormAndName(
                        normalizeRepoUrl(successfulRepo),
                        successfulName
                )
        );

        assertFalse(
                pluginRepository.existsByRepoUrlNormAndName(
                        normalizeRepoUrl(failedRepo),
                        failedName
                )
        );

        assertEquals(
                reviewTaskBaseline + 1,
                reviewTaskRepository.count()
        );

        List<ImportBatchDetail> details =
                detailRepository.findByBatch_IdOrderByIdAsc(
                        response.batchId()
                );

        assertEquals(2, details.size());

        assertTrue(
                details.stream().anyMatch(detail ->
                        detail.getPluginName().equals(successfulName)
                                && detail.getStatus()
                                == ImportDetailStatus.IMPORTED
                )
        );

        assertTrue(
                details.stream().anyMatch(detail ->
                        detail.getPluginName().equals(failedName)
                                && detail.getStatus()
                                == ImportDetailStatus.FAILED
                )
        );
    }
}

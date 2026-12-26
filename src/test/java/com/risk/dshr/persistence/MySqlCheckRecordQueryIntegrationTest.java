package com.risk.dshr.persistence;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.CheckRecordQueryService;
import com.risk.dshr.service.CheckRecordService;
import com.risk.dshr.service.dto.CheckRecordDetailResponse;
import com.risk.dshr.service.dto.CheckRecordPageResponse;
import com.risk.dshr.service.dto.CheckRecordSummary;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
class MySqlCheckRecordQueryIntegrationTest {

    @Autowired
    private CheckRecordQueryService queryService;

    @Autowired
    private CheckRecordService checkRecordService;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    @Test
    void shouldOnlyReturnCurrentPublisherRecordsInDatabasePageQuery() {
        TestData publisherA = createTestData("query_a");
        TestData publisherB = createTestData("query_b");

        saveRecord(publisherA, "input-a-1");
        saveRecord(publisherA, "input-a-2");
        saveRecord(publisherB, "input-b-1");

        CurrentUser currentUser = currentUser(publisherA.user());

        CheckRecordPageResponse result =
                queryService.findPage(currentUser, 0, 10);

        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.content())
                .hasSize(2)
                .extracting(CheckRecordSummary::recordId)
                .doesNotContainNull();

        assertThat(result.content())
                .extracting(CheckRecordSummary::dshVersion)
                .containsOnly(publisherA.dshVersion().getVersion());
    }

    @Test
    void shouldReturnAllUsersRecordsForAdminPageQuery() {
        TestData publisherA = createTestData("admin_a");
        TestData publisherB = createTestData("admin_b");

        saveRecord(publisherA, "admin-input-a");
        saveRecord(publisherB, "admin-input-b");

        CurrentUser admin = new CurrentUser(
                999L,
                "query-admin",
                UserRole.ADMIN
        );

        CheckRecordPageResponse result =
                queryService.findPage(admin, 0, 10);

        assertThat(result.totalElements()).isGreaterThanOrEqualTo(2);

        assertThat(result.content())
                .extracting(CheckRecordSummary::dshVersion)
                .contains(
                        publisherA.dshVersion().getVersion(),
                        publisherB.dshVersion().getVersion()
                );
    }

    @Test
    void shouldRejectPublisherAccessToAnotherUsersRecord() {
        TestData publisherA = createTestData("owner_a");
        TestData publisherB = createTestData("owner_b");

        saveRecord(publisherB, "owner-b-input");

        CheckRecordPageResponse publisherBPage =
                queryService.findPage(currentUser(publisherB.user()), 0, 10);

        Long anotherUsersRecordId =
                publisherBPage.content().get(0).recordId();

        assertThatThrownBy(() ->
                queryService.findDetail(
                        currentUser(publisherA.user()),
                        anotherUsersRecordId
                )
        ).isInstanceOf(jakarta.persistence.EntityNotFoundException.class)
                .hasMessage("未找到该检查记录");
    }

    @Test
    void shouldAllowAdminToReadAnotherUsersRecordDetail() {
        TestData publisher = createTestData("detail_owner");
        saveRecord(publisher, "detail-input");

        CheckRecordPageResponse page =
                queryService.findPage(currentUser(publisher.user()), 0, 10);

        Long recordId = page.content().get(0).recordId();

        CurrentUser admin = new CurrentUser(
                999L,
                "query-admin-detail",
                UserRole.ADMIN
        );

        CheckRecordDetailResponse detail =
                queryService.findDetail(admin, recordId);

        assertThat(detail.recordId()).isEqualTo(recordId);
        assertThat(detail.dshVersion())
                .isEqualTo(publisher.dshVersion().getVersion());
        assertThat(detail.inputSnapshot()).contains("detail-input");
        assertThat(detail.items()).hasSize(1);
    }

    @Test
    void shouldRejectInvalidPageParameters() {
        CurrentUser publisher = new CurrentUser(
                10L,
                "query-publisher",
                UserRole.PUBLISHER
        );

        assertThatThrownBy(() ->
                queryService.findPage(publisher, -1, 10)
        ).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() ->
                queryService.findPage(publisher, 0, 0)
        ).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() ->
                queryService.findPage(publisher, 0, 101)
        ).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldReturnEmptyPageWhenPublisherHasNoRecords() {
        TestData publisher = createTestData("empty");

        CheckRecordPageResponse result =
                queryService.findPage(currentUser(publisher.user()), 0, 10);

        assertThat(result.totalElements()).isZero();
        assertThat(result.content()).isEmpty();
        assertThat(result.totalPages()).isZero();
        assertThat(result.first()).isTrue();
        assertThat(result.last()).isTrue();
    }

    private void saveRecord(TestData data, String inputSnapshot) {
        checkRecordService.saveCheckRecord(
                new CheckRecordService.SaveCheckRecordRequest(
                        data.user().getId(),
                        data.dshVersion().getId(),
                        List.of(data.pluginVersion().getId()),
                        CheckVerdict.SAT,
                        "test-parser",
                        "test-algorithm",
                        "{\"input\":\"" + inputSnapshot + "\"}",
                        "{\"constraints\":[]}",
                        12L,
                        List.of()
                )
        );
    }

    private CurrentUser currentUser(SysUser user) {
        return new CurrentUser(
                user.getId(),
                user.getUsername(),
                UserRole.PUBLISHER
        );
    }

    private TestData createTestData(String prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        SysUser user = new SysUser(
                "mc_" + prefix + "_" + suffix,
                "integration-test-password-hash",
                "MySQL Query Integration Test",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );
        user = sysUserRepository.saveAndFlush(user);

        DshVersion dshVersion = new DshVersion(
                "1.0." + suffix.substring(0, 6),
                firstEnumValue(DshVersionChannel.class),
                LocalDate.of(2026, 1, 1),
                "https://example.com/dsh",
                firstEnumValue(DshVersionStatus.class)
        );
        dshVersion = dshVersionRepository.saveAndFlush(dshVersion);

        Plugin plugin = new Plugin(
                "mysql-query-plugin-" + suffix,
                "integration-test",
                "com.test.plugin." + suffix,
                "https://example.com/plugin/" + suffix,
                "https://example.com/plugin/" + suffix,
                "MySQL Query Integration Test Plugin",
                "用于检查历史查询测试",
                firstEnumValue(PluginStatus.class)
        );
        plugin.setPublisher(user);
        plugin = pluginRepository.saveAndFlush(plugin);

        PluginVersion pluginVersion = new PluginVersion(
                "1.0.0",
                "1.0.0",
                "Query Integration Test Version",
                LocalDate.of(2026, 1, 1),
                "https://example.com/plugin/version/1",
                firstEnumValue(PluginVersionStatus.class)
        );
        pluginVersion.setPlugin(plugin);
        pluginVersion = pluginVersionRepository.saveAndFlush(pluginVersion);

        return new TestData(user, dshVersion, pluginVersion);
    }

    private <E extends Enum<E>> E firstEnumValue(Class<E> enumClass) {
        E[] values = enumClass.getEnumConstants();

        if (values == null || values.length == 0) {
            throw new IllegalStateException(
                    "枚举没有可用值：" + enumClass.getName()
            );
        }

        return values[0];
    }

    private record TestData(
            SysUser user,
            DshVersion dshVersion,
            PluginVersion pluginVersion
    ) {
    }
}

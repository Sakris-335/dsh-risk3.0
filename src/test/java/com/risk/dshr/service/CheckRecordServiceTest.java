package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckRecordServiceTest {

    @Mock
    private CheckRecordRepository checkRecordRepository;

    @Mock
    private DshVersionRepository dshVersionRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @InjectMocks
    private CheckRecordService checkRecordService;

    private SysUser user;
    private DshVersion dshVersion;
    private PluginVersion pluginVersionA;
    private PluginVersion pluginVersionB;

    @BeforeEach
    void setUp() {
        user = new SysUser(
                "publisher",
                "password-hash",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        dshVersion = new DshVersion(
                "1.0.0",
                DshVersionChannel.STABLE,
                null,
                null,
                DshVersionStatus.ACTIVE
        );

        pluginVersionA = new PluginVersion(
                "1.0.0",
                "1.0.0",
                null,
                null,
                null,
                PluginVersionStatus.ACTIVE
        );

        pluginVersionB = new PluginVersion(
                "2.0.0",
                "2.0.0",
                null,
                null,
                null,
                PluginVersionStatus.ACTIVE
        );
    }

    private CheckRecordService.SaveCheckRecordRequest validRequest() {
        return new CheckRecordService.SaveCheckRecordRequest(
                1L,
                10L,
                List.of(100L, 200L),
                CheckVerdict.SAT,
                "1.0.0",
                "1.0.0",
                """
                {"dshVersionId":10,"pluginVersionIds":[100,200]}
                """,
                """
                {"modules":[]}
                """,
                125L,
                List.of()
        );
    }

    private void mockValidDependencies() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(user));

        when(dshVersionRepository.findById(10L))
                .thenReturn(Optional.of(dshVersion));

        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(pluginVersionA));

        when(pluginVersionRepository.findById(200L))
                .thenReturn(Optional.of(pluginVersionB));

        when(checkRecordRepository.saveAndFlush(any(CheckRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldSaveCheckRecordWithItems() {
        mockValidDependencies();

        CheckRecord result =
                checkRecordService.saveCheckRecord(validRequest());

        assertNotNull(result);
        assertEquals(2, result.getPluginCount());
        assertEquals(CheckVerdict.SAT, result.getVerdict());
        assertEquals(2, result.getItems().size());
        assertEquals(125L, result.getDurationMs());

        verify(checkRecordRepository).saveAndFlush(any(CheckRecord.class));
    }

    @Test
    void shouldSaveFindingsWithCheckRecord() {
        mockValidDependencies();

        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        1L,
                        10L,
                        List.of(100L, 200L),
                        CheckVerdict.UNSAT,
                        "1.0.0",
                        "1.0.0",
                        "{\"plugins\":[100,200]}",
                        "{\"module\":\"shared-lib\"}",
                        300L,
                        List.of(
                                new CheckRecordService.FindingInput(
                                        FindingType.CSP_UNSAT,
                                        "shared-lib",
                                        FindingSeverity.HIGH,
                                        "{\"reason\":\"empty intersection\"}",
                                        "依赖版本约束交集为空"
                                ),
                                new CheckRecordService.FindingInput(
                                        FindingType.MUS_CONFLICT,
                                        "shared-lib",
                                        FindingSeverity.HIGH,
                                        "{\"members\":[100,200]}",
                                        "发现包含意义下极小冲突子集"
                                )
                        )
                );

        CheckRecord result =
                checkRecordService.saveCheckRecord(request);

        assertEquals(2, result.getFindings().size());
        assertEquals(
                FindingType.CSP_UNSAT,
                result.getFindings().get(0).getFindingType()
        );
        assertEquals(
                FindingType.MUS_CONFLICT,
                result.getFindings().get(1).getFindingType()
        );
    }

    @Test
    void shouldRejectNullRequest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> checkRecordService.saveCheckRecord(null)
        );

        verifyNoInteractions(checkRecordRepository);
    }

    @Test
    void shouldRejectGuestHistorySaving() {
        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        null,
                        10L,
                        List.of(100L),
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        10L,
                        List.of()
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> checkRecordService.saveCheckRecord(request)
        );

        verifyNoInteractions(sysUserRepository);
        verifyNoInteractions(checkRecordRepository);
    }

    @Test
    void shouldRejectMoreThanTwentyPlugins() {
        List<Long> ids = java.util.stream.LongStream.rangeClosed(1, 21)
                .boxed()
                .toList();

        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        1L,
                        10L,
                        ids,
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        10L,
                        List.of()
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> checkRecordService.saveCheckRecord(request)
        );

        verifyNoInteractions(sysUserRepository);
    }

    @Test
    void shouldRejectDuplicatePluginVersionIds() {
        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        1L,
                        10L,
                        List.of(100L, 100L),
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        10L,
                        List.of()
                );

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(user));
        when(dshVersionRepository.findById(10L))
                .thenReturn(Optional.of(dshVersion));
        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(pluginVersionA));

        assertThrows(
                IllegalArgumentException.class,
                () -> checkRecordService.saveCheckRecord(request)
        );

        verify(checkRecordRepository, never())
                .saveAndFlush(any(CheckRecord.class));
    }

    @Test
    void shouldRejectMissingPluginVersion() {
        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        1L,
                        10L,
                        List.of(999L),
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        10L,
                        List.of()
                );

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(user));
        when(dshVersionRepository.findById(10L))
                .thenReturn(Optional.of(dshVersion));
        when(pluginVersionRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> checkRecordService.saveCheckRecord(request)
        );

        verify(checkRecordRepository, never())
                .saveAndFlush(any(CheckRecord.class));
    }

    @Test
    void shouldRejectNegativeDuration() {
        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        1L,
                        10L,
                        List.of(100L),
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        -1L,
                        List.of()
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> checkRecordService.saveCheckRecord(request)
        );

        verifyNoInteractions(sysUserRepository);
    }

    @Test
    void shouldRejectInvalidFinding() {
        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        1L,
                        10L,
                        List.of(100L),
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        10L,
                        List.of(
                                new CheckRecordService.FindingInput(
                                        FindingType.UNKNOWN,
                                        null,
                                        FindingSeverity.INFO,
                                        null,
                                        " "
                                )
                        )
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> checkRecordService.saveCheckRecord(request)
        );

        verifyNoInteractions(sysUserRepository);
    }

    @Test
    void shouldFindUserHistory() {
        when(sysUserRepository.existsById(1L)).thenReturn(true);

        List<CheckRecord> expected = List.of(
                new CheckRecord(
                        user,
                        dshVersion,
                        1,
                        CheckVerdict.SAT,
                        "1.0.0",
                        "1.0.0",
                        "{}",
                        "{}",
                        20L
                )
        );

        when(checkRecordRepository.findByUserIdOrderByCreatedAtDesc(1L))
                .thenReturn(expected);

        List<CheckRecord> result =
                checkRecordService.findUserHistory(1L);

        assertEquals(1, result.size());
        verify(checkRecordRepository)
                .findByUserIdOrderByCreatedAtDesc(1L);
    }

    @Test
    void shouldFindRecordBelongingToUser() {
        CheckRecord record = new CheckRecord(
                user,
                dshVersion,
                1,
                CheckVerdict.SAT,
                "1.0.0",
                "1.0.0",
                "{}",
                "{}",
                20L
        );

        when(checkRecordRepository.findByIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(record));

        CheckRecord result =
                checkRecordService.findUserRecord(1L, 10L);

        assertSame(record, result);
    }

    @Test
    void shouldRejectAccessToAnotherUsersRecord() {
        when(checkRecordRepository.findByIdAndUserId(10L, 1L))
                .thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> checkRecordService.findUserRecord(1L, 10L)
        );
    }
}
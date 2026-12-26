package com.risk.dshr.service;

import com.risk.dshr.entity.CheckRecord;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.CheckRecordRepository;
import com.risk.dshr.security.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckRecordQueryServiceTest {

    @Mock
    private CheckRecordRepository checkRecordRepository;

    private CheckRecordQueryService service;

    @BeforeEach
    void setUp() {
        service = new CheckRecordQueryService(checkRecordRepository);
    }

    @Test
    void publisherPageShouldUseUserScopedRepositoryQuery() {
        CurrentUser publisher =
                new CurrentUser(10L, "publisher-test", UserRole.PUBLISHER);

        when(checkRecordRepository.findByUserId(
                eq(10L), any()
        )).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        var result = service.findPage(publisher, 0, 10);

        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.totalElements()).isZero();

        verify(checkRecordRepository).findByUserId(
                eq(10L),
                eq(PageRequest.of(
                        0,
                        10,
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC,
                                "createdAt"
                        )
                ))
        );
        verify(checkRecordRepository, never()).findAll(any(
                org.springframework.data.domain.Pageable.class
        ));
    }

    @Test
    void adminPageShouldUseGlobalRepositoryQuery() {
        CurrentUser admin =
                new CurrentUser(99L, "admin-test", UserRole.ADMIN);

        when(checkRecordRepository.findAll(any(
                org.springframework.data.domain.Pageable.class
        ))).thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 20), 0));

        var result = service.findPage(admin, 1, 20);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(20);

        verify(checkRecordRepository).findAll(any(
                org.springframework.data.domain.Pageable.class
        ));
        verify(checkRecordRepository, never()).findByUserId(
                anyLong(),
                any()
        );
    }

    @Test
    void shouldRejectInvalidPageAndSize() {
        CurrentUser publisher =
                new CurrentUser(10L, "publisher-test", UserRole.PUBLISHER);

        assertThatThrownBy(() -> service.findPage(publisher, -1, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("page 不能小于 0");

        assertThatThrownBy(() -> service.findPage(publisher, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("size 必须在 1 到 100 之间");

        assertThatThrownBy(() -> service.findPage(publisher, 0, 101))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("size 必须在 1 到 100 之间");

        verifyNoInteractions(checkRecordRepository);
    }

    @Test
    void publisherDetailShouldUseIdAndUserIdTogether() {
        CurrentUser publisher =
                new CurrentUser(10L, "publisher-test", UserRole.PUBLISHER);

        when(checkRecordRepository.findByIdAndUserId(100L, 10L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findDetail(publisher, 100L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("未找到该检查记录");

        verify(checkRecordRepository).findByIdAndUserId(100L, 10L);
        verify(checkRecordRepository, never()).findById(anyLong());
    }

    @Test
    void adminDetailShouldUseGlobalIdQuery() {
        CurrentUser admin =
                new CurrentUser(99L, "admin-test", UserRole.ADMIN);

        CheckRecord record = mock(CheckRecord.class);
        DshVersion dshVersion = mock(DshVersion.class);

        when(checkRecordRepository.findById(100L))
                .thenReturn(Optional.of(record));
        when(record.getId()).thenReturn(100L);
        when(record.getDshVersion()).thenReturn(dshVersion);
        when(dshVersion.getVersion()).thenReturn("1.0.0");
        when(record.getItems()).thenReturn(List.of());
        when(record.getFindings()).thenReturn(List.of());

        var result = service.findDetail(admin, 100L);

        assertThat(result.recordId()).isEqualTo(100L);
        assertThat(result.dshVersion()).isEqualTo("1.0.0");
        assertThat(result.items()).isEmpty();
        assertThat(result.findings()).isEmpty();

        verify(checkRecordRepository).findById(100L);
        verify(checkRecordRepository, never()).findByIdAndUserId(
                anyLong(),
                anyLong()
        );
    }

    @Test
    void shouldRejectMissingRecordForAdmin() {
        CurrentUser admin =
                new CurrentUser(99L, "admin-test", UserRole.ADMIN);

        when(checkRecordRepository.findById(100L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findDetail(admin, 100L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("未找到该检查记录");
    }

    @Test
    void shouldRejectInvalidRecordId() {
        CurrentUser publisher =
                new CurrentUser(10L, "publisher-test", UserRole.PUBLISHER);

        assertThatThrownBy(() -> service.findDetail(publisher, 0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("记录 ID 必须为正整数");

        verifyNoInteractions(checkRecordRepository);
    }
}

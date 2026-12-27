package com.risk.dshr.service;

import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicPluginCatalogServiceTest {

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private PluginDependencyRepository dependencyRepository;

    private PublicPluginCatalogService service;

    @BeforeEach
    void setUp() {
        service = new PublicPluginCatalogService(
                pluginRepository,
                pluginVersionRepository,
                dependencyRepository
        );
    }

    @Test
    void shouldSearchKeywordAcrossPublicFields() {
        when(pluginRepository.searchPublished(
                eq(PluginStatus.PUBLISHED),
                eq("dsh"),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                any(Pageable.class)
        )).thenReturn(
                new PageImpl<>(
                        List.of(),
                        PageRequest.of(0, 10),
                        0
                )
        );

        var result = service.search(" dsh ", 0, 10);

        assertNotNull(result);
        assertTrue(result.content().isEmpty());

        verify(pluginRepository).searchPublished(
                eq(PluginStatus.PUBLISHED),
                eq("dsh"),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                any(Pageable.class)
        );
    }

    @Test
    void shouldCombineSpecificSearchFilters() {
        when(pluginRepository.searchPublished(
                eq(PluginStatus.PUBLISHED),
                isNull(),
                eq("risk"),
                eq("sak"),
                eq("risk-package"),
                eq("github.com/example"),
                any(Pageable.class)
        )).thenReturn(
                new PageImpl<>(
                        List.of(),
                        PageRequest.of(1, 20),
                        0
                )
        );

        var result = service.search(
                " ",
                " risk ",
                " sak ",
                " risk-package ",
                " github.com/example ",
                1,
                20
        );

        assertNotNull(result);

        verify(pluginRepository).searchPublished(
                eq(PluginStatus.PUBLISHED),
                isNull(),
                eq("risk"),
                eq("sak"),
                eq("risk-package"),
                eq("github.com/example"),
                any(Pageable.class)
        );
    }

    @Test
    void shouldRejectNegativePage() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.search(null, -1, 10)
        );

        verifyNoInteractions(pluginRepository);
    }

    @Test
    void shouldRejectPageSizeAboveMaximum() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.search(null, 0, 51)
        );

        verifyNoInteractions(pluginRepository);
    }

    @Test
    void shouldNotExposeUnpublishedPluginDetail() {
        when(pluginRepository.findByIdAndStatus(
                10L,
                PluginStatus.PUBLISHED
        )).thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> service.findDetail(10L)
        );

        verify(pluginVersionRepository, never())
                .findByPluginIdAndStatus(anyLong(), any());

        verifyNoInteractions(dependencyRepository);
    }
}

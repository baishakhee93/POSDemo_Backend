package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.AuditLog;
import com.pos.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogControllerTest {

    @Mock private AuditLogRepository auditLogRepository;
    @InjectMocks private AuditLogController controller;

    @Test
    void listGetByIdAndExportCsvWork() {
        AuditLog log = new AuditLog();
        ReflectionTestUtils.setField(log, "id", 1L);
        ReflectionTestUtils.setField(log, "createdAt", Instant.now());
        log.setUserEmail("admin@pos.local");
        log.setAction("LOGIN");
        log.setEntityType("USER");

        when(auditLogRepository.findAll(PageRequest.of(0, 30))).thenReturn(new PageImpl<>(List.of(log)));
        when(auditLogRepository.findById(1L)).thenReturn(Optional.of(log));
        when(auditLogRepository.findAll()).thenReturn(List.of(log));

        assertThat(controller.list(PageRequest.of(0, 30)).getTotalElements()).isEqualTo(1);
        assertThat(controller.getById(1L).getAction()).isEqualTo("LOGIN");
        assertThat(controller.exportCsv().getBody()).contains("admin@pos.local,LOGIN,USER");
    }
}

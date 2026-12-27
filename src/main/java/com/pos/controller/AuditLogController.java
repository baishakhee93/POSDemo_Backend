package com.pos.controller;

import com.pos.entity.AuditLog;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.AuditLogRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-logs")
@Tag(name = "Audit Logs", description = "Immutable system and security audit trail")
public class AuditLogController {

    private final AuditLogRepository auditLogRepository;

    public AuditLogController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping
    @Operation(summary = "Audit history")
    public Page<AuditLog> list(@PageableDefault(size = 30, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return auditLogRepository.findAll(pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Audit log details")
    public AuditLog getById(@PathVariable Long id) {
        return auditLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Audit log not found: " + id));
    }

    @GetMapping("/users/{id}")
    @Operation(summary = "User audit activities")
    public Page<AuditLog> byUser(@PathVariable Long id, @PageableDefault(size = 30, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return auditLogRepository.findAllByUserId(id, pageable);
    }

    @GetMapping("/stores/{id}")
    @Operation(summary = "Store audit activities")
    public Page<AuditLog> byStore(@PathVariable Long id, @PageableDefault(size = 30, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return auditLogRepository.findAllByStoreId(id, pageable);
    }

    @GetMapping("/export")
    @Operation(summary = "Export audit logs CSV")
    public ResponseEntity<String> exportCsv() {
        StringBuilder sb = new StringBuilder("id,userEmail,action,entityType,entityId,storeId,createdAt\n");
        for (AuditLog log : auditLogRepository.findAll()) {
            sb.append(log.getId()).append(',')
                    .append(log.getUserEmail() != null ? log.getUserEmail() : "").append(',')
                    .append(log.getAction()).append(',')
                    .append(log.getEntityType()).append(',')
                    .append(log.getEntityId() != null ? log.getEntityId() : "").append(',')
                    .append(log.getStoreId() != null ? log.getStoreId() : "").append(',')
                    .append(log.getCreatedAt()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=audit-logs.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString());
    }
}

package com.pos.controller;

import com.pos.entity.StoredFile;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.StoredFileRepository;
import com.pos.entity.UserAccount;
import com.pos.service.AuditLogService;
import com.pos.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "File Management", description = "Upload, bulk upload, download, and delete files/images")
public class FileController {

    private final StoredFileRepository fileRepository;
    private final AuditLogService auditLogService;

    public FileController(StoredFileRepository fileRepository, AuditLogService auditLogService) {
        this.fileRepository = fileRepository;
        this.auditLogService = auditLogService;
    }

    @PostMapping(value = {"/files/upload", "/uploads"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload single file")
    public ResponseEntity<Map<String, Object>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean privateFile
    ) throws IOException {
        if (file.isEmpty()) {
            throw new BadRequestException("File is empty");
        }
        UserAccount owner = auditLogService == null ? null : auditLogService.getCurrentUserOrNull();
        StoredFile saved = saveMultipart(file, owner, privateFile);
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(saved));
    }

    public ResponseEntity<Map<String, Object>> upload(MultipartFile file) throws IOException {
        return upload(file, false);
    }

    @PostMapping(value = {"/files/bulk-upload", "/uploads/bulk"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Bulk upload files")
    public ResponseEntity<List<Map<String, Object>>> bulkUpload(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(defaultValue = "false") boolean privateFile
    ) throws IOException {
        UserAccount owner = auditLogService == null ? null : auditLogService.getCurrentUserOrNull();
        List<Map<String, Object>> result = new ArrayList<>();
        for (MultipartFile f : files) {
            if (!f.isEmpty()) {
                result.add(toDto(saveMultipart(f, owner, privateFile)));
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @GetMapping({"/files/{id}", "/uploads/{id}"})
    @Operation(summary = "Download file by ID")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        StoredFile f = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("File not found: " + id));
        if (f.isPrivateFile() && !canRead(f, auditLogService == null ? null : auditLogService.getCurrentUserOrNull())) {
            throw new ResourceNotFoundException("File not found: " + id);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + f.getFileName() + "\"")
                .contentType(MediaType.parseMediaType(f.getContentType()))
                .body(f.getData());
    }

    @DeleteMapping({"/files/{id}", "/uploads/{id}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete file")
    public void delete(@PathVariable Long id) {
        StoredFile file = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("File not found: " + id));
        if (!canRead(file, auditLogService == null ? null : auditLogService.getCurrentUserOrNull())) {
            throw new ResourceNotFoundException("File not found: " + id);
        }
        fileRepository.delete(file);
    }

    private StoredFile saveMultipart(MultipartFile file, UserAccount owner, boolean privateFile) throws IOException {
        StoredFile sf = new StoredFile();
        sf.setFileName(file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.bin");
        sf.setContentType(file.getContentType() != null ? file.getContentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        sf.setSizeBytes(file.getSize());
        sf.setData(file.getBytes());
        sf.setOwnerUserId(owner != null ? owner.getId() : null);
        sf.setPrivateFile(privateFile);
        return fileRepository.save(sf);
    }

    private boolean canRead(StoredFile file, UserAccount user) {
        if (user == null) return false;
        return file.getOwnerUserId() != null && file.getOwnerUserId().equals(user.getId())
                || user.getRoles().stream().anyMatch(role -> "SUPER_ADMIN".equals(role.getName()));
    }

    private Map<String, Object> toDto(StoredFile f) {
        return Map.of(
                "id", f.getId(),
                "fileName", f.getFileName(),
                "contentType", f.getContentType(),
                "sizeBytes", f.getSizeBytes(),
                "url", FileStorageService.buildPublicFileUrl(f.getId()),
                "uploadedAt", f.getUploadedAt()
        );
    }
}

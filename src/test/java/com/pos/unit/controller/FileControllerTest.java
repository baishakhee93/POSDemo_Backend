package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.StoredFile;
import com.pos.exception.BadRequestException;
import com.pos.repository.StoredFileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileControllerTest {

    @Mock private StoredFileRepository fileRepository;
    @InjectMocks private FileController controller;

    @Test
    void uploadAndDownloadFileWork() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "logo.png", "image/png", new byte[]{1, 2, 3});
        when(fileRepository.save(any(StoredFile.class))).thenAnswer(inv -> {
            StoredFile sf = inv.getArgument(0);
            ReflectionTestUtils.setField(sf, "id", 7L);
            ReflectionTestUtils.setField(sf, "uploadedAt", Instant.now());
            return sf;
        });

        var res = controller.upload(file);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody()).containsEntry("url", "/api/v1/files/7");

        StoredFile saved = new StoredFile();
        saved.setFileName("logo.png");
        saved.setContentType("image/png");
        saved.setData(new byte[]{1, 2, 3});
        when(fileRepository.findById(7L)).thenReturn(Optional.of(saved));

        var downloaded = controller.download(7L);
        assertThat(downloaded.getBody()).containsExactly(1, 2, 3);
    }

    @Test
    void uploadRejectsEmptyFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);
        assertThatThrownBy(() -> controller.upload(empty)).isInstanceOf(BadRequestException.class);
    }
}

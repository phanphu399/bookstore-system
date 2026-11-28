package com.bookstore.media;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.config.CloudinaryProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CloudinaryServiceTest {

    @Test
    void folderMappingSeparatesBooksAndBanners() {
        CloudinaryProperties props = new CloudinaryProperties(
                "demo", "key", "secret", "novera/dev/books", false, 5_242_880L);

        assertThat(props.enabled()).isTrue();
        assertThat(props.folderFor(MediaTarget.BOOKS)).isEqualTo("novera/dev/books");
        assertThat(props.folderFor(MediaTarget.BANNERS)).isEqualTo("novera/dev/banners");
        assertThat(MediaTarget.fromParam("banners")).isEqualTo(MediaTarget.BANNERS);
        assertThat(MediaTarget.fromParam("")).isEqualTo(MediaTarget.BOOKS);
    }

    @Test
    void rejectsUnsupportedImageMagicBytes() {
        CloudinaryProperties props = new CloudinaryProperties(
                "demo", "key", "secret", "novera/dev/books", false, 5_242_880L);
        CloudinaryService service = new CloudinaryService(props, new ObjectMapper());

        MockMultipartFile fakeImage = new MockMultipartFile(
                "file", "evil.jpg", "image/jpeg", "not-a-real-image-file".getBytes());

        assertThatThrownBy(() -> service.uploadImage(fakeImage, MediaTarget.BOOKS))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("JPG, PNG hoặc WebP");
    }

    @Test
    void rejectsUploadWhenCloudinaryNotConfigured() {
        CloudinaryProperties props = new CloudinaryProperties(
                "", "", "", "novera/dev/books", false, 5_242_880L);
        CloudinaryService service = new CloudinaryService(props, new ObjectMapper());

        MockMultipartFile file = new MockMultipartFile(
                "file", "cover.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0});

        assertThatThrownBy(() -> service.uploadImage(file, MediaTarget.BOOKS))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("chưa được cấu hình");
    }
}

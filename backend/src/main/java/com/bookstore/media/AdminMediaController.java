package com.bookstore.media;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Upload ảnh quản trị lên Cloudinary (yêu cầu quyền {@code book:write}).
 */
@RestController
@RequestMapping("/api/admin/media")
@Tag(name = "Admin Media", description = "Upload ảnh lên Cloudinary (book:write)")
public class AdminMediaController {

    private final CloudinaryService cloudinaryService;

    public AdminMediaController(CloudinaryService cloudinaryService) {
        this.cloudinaryService = cloudinaryService;
    }

    @Operation(summary = "Tải ảnh lên Cloudinary theo target (books hoặc banners)")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MediaUploadResponse upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "books") String target) {
        return cloudinaryService.uploadImage(file, MediaTarget.fromParam(target));
    }
}

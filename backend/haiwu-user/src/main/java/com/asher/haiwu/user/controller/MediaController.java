package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import com.asher.haiwu.web.media.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/user/media")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "haiwu.media.enabled", havingValue = "true")
public class MediaController {
    private final MediaService media;

    @PostMapping(value = "/avatar", consumes = "multipart/form-data")
    @RequiresPermission("user:profile:edit")
    public ApiResponse<MediaService.Uploaded> avatar(@RequestParam MultipartFile file) {
        return ApiResponse.ok(media.uploadAvatar(UserContextInterceptor.current().requireUserId(), file));
    }

    @GetMapping("/{id}")
    public ResponseEntity<byte[]> read(@PathVariable Long id) { return media.read(id); }
}

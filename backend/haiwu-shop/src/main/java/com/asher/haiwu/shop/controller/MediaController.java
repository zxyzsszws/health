package com.asher.haiwu.shop.controller;

import com.asher.haiwu.web.media.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shop/media")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "haiwu.media.enabled", havingValue = "true")
public class MediaController {
    private final MediaService media;
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> read(@PathVariable Long id) { return media.read(id); }
}

package com.exhibition.control.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/videos")
@CrossOrigin(origins = "*")
public class VideoController {

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> getVideoList() {
        List<Map<String, Object>> videos = Arrays.asList(
            Map.of(
                "id", "video_001",
                "name", "产品介绍A",
                "duration", 180,
                "url", "https://example.com/videos/product_a.mp4"
            ),
            Map.of(
                "id", "video_002",
                "name", "产品介绍B",
                "duration", 240,
                "url", "https://example.com/videos/product_b.mp4"
            ),
            Map.of(
                "id", "video_003",
                "name", "企业宣传片",
                "duration", 300,
                "url", "https://example.com/videos/intro.mp4"
            ),
            Map.of(
                "id", "video_004",
                "name", "技术演示",
                "duration", 200,
                "url", "https://example.com/videos/tech_demo.mp4"
            )
        );
        return ResponseEntity.ok(videos);
    }
}

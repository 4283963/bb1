package com.exhibition.control.controller;

import com.exhibition.control.model.BoothStatus;
import com.exhibition.control.model.SwitchVideoRequest;
import com.exhibition.control.service.BoothManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/booths")
@CrossOrigin(origins = "*")
public class BoothController {

    @Autowired
    private BoothManager boothManager;

    @GetMapping
    public ResponseEntity<List<BoothStatus>> getAllBooths() {
        List<BoothStatus> booths = boothManager.getAllBoothStatuses().values().stream()
                .peek(status -> status.setOnline(boothManager.isBoothOnline(status.getBoothId())))
                .collect(Collectors.toList());
        return ResponseEntity.ok(booths);
    }

    @GetMapping("/{boothId}")
    public ResponseEntity<BoothStatus> getBoothStatus(@PathVariable String boothId) {
        BoothStatus status = boothManager.getBoothStatus(boothId);
        if (status != null) {
            status.setOnline(boothManager.isBoothOnline(boothId));
            return ResponseEntity.ok(status);
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping("/{boothId}/switch-video")
    public ResponseEntity<Map<String, String>> switchVideo(
            @PathVariable String boothId,
            @RequestBody SwitchVideoRequest request) {
        request.setBoothId(boothId);
        if (boothManager.isBoothOnline(boothId)) {
            return ResponseEntity.ok(Map.of("status", "success", "message", "视频切换指令已发送"));
        }
        return ResponseEntity.badRequest().body(Map.of("status", "error", "message", "展位不在线"));
    }
}

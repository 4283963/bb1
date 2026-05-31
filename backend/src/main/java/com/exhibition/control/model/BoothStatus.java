package com.exhibition.control.model;

import lombok.Data;

@Data
public class BoothStatus {
    private String boothId;
    private String boothName;
    private boolean online;
    private String currentVideo;
    private Integer currentPosition;
    private Integer videoDuration;
    private Double gpuTemperature;
    private Double cpuUsage;
    private Long lastUpdateTime;
}

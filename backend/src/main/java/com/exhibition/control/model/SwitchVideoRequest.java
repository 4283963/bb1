package com.exhibition.control.model;

import lombok.Data;

@Data
public class SwitchVideoRequest {
    private String boothId;
    private String videoId;
    private String videoName;
    private String videoUrl;
}

package com.exhibition.control.model;

import lombok.Data;

@Data
public class TemperatureAlert {
    private String boothId;
    private String boothName;
    private Double currentTemperature;
    private Double threshold;
    private String alertLevel;
    private String message;
    private boolean inThermalProtection;
    private Long alertStartTime;
    private Long durationSeconds;
}

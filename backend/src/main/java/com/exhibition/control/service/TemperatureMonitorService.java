package com.exhibition.control.service;

import com.exhibition.control.model.BoothStatus;
import com.exhibition.control.model.MessageType;
import com.exhibition.control.model.TemperatureAlert;
import com.exhibition.control.model.WebSocketMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TemperatureMonitorService {

    private static final double TEMPERATURE_THRESHOLD = 80.0;
    private static final long ALERT_DURATION_THRESHOLD = 120000; // 2分钟

    @Autowired
    private BoothManager boothManager;

    private final Map<String, BoothTemperatureTracker> temperatureTrackers = new ConcurrentHashMap<>();

    private static class BoothTemperatureTracker {
        private String boothId;
        private String boothName;
        private double currentTemperature;
        private long firstOverThresholdTime;
        private boolean isAlertActive;
        private boolean inThermalProtection;
        private long lastNormalTemperatureTime;

        public BoothTemperatureTracker(String boothId) {
            this.boothId = boothId;
            this.lastNormalTemperatureTime = System.currentTimeMillis();
        }

        public synchronized void updateTemperature(double temp) {
            this.currentTemperature = temp;
            
            if (temp >= TEMPERATURE_THRESHOLD) {
                if (this.firstOverThresholdTime == 0) {
                    this.firstOverThresholdTime = System.currentTimeMillis();
                }
            } else {
                this.firstOverThresholdTime = 0;
                this.lastNormalTemperatureTime = System.currentTimeMillis();
                if (this.isAlertActive) {
                    this.isAlertActive = false;
                }
            }
        }

        public synchronized boolean shouldTriggerThermalProtection() {
            if (this.inThermalProtection) {
                return false;
            }
            if (this.firstOverThresholdTime == 0) {
                return false;
            }
            long duration = System.currentTimeMillis() - this.firstOverThresholdTime;
            return duration >= ALERT_DURATION_THRESHOLD;
        }

        public synchronized boolean shouldResumePlayback() {
            if (!this.inThermalProtection) {
                return false;
            }
            long normalDuration = System.currentTimeMillis() - this.lastNormalTemperatureTime;
            return normalDuration >= 60000 && this.currentTemperature < 60.0;
        }

        public synchronized void setThermalProtection(boolean value) {
            this.inThermalProtection = value;
            this.isAlertActive = value;
        }

        public boolean isInThermalProtection() {
            return inThermalProtection;
        }

        public long getAlertDuration() {
            if (firstOverThresholdTime == 0) {
                return 0;
            }
            return System.currentTimeMillis() - firstOverThresholdTime;
        }

        public String getAlertLevel() {
            long duration = getAlertDuration();
            if (duration >= ALERT_DURATION_THRESHOLD) {
                return "CRITICAL";
            } else if (duration >= 60000) {
                return "WARNING";
            }
            return "INFO";
        }
    }

    public void updateBoothTemperature(String boothId, String boothName, double temperature) {
        BoothTemperatureTracker tracker = temperatureTrackers.computeIfAbsent(
            boothId, k -> new BoothTemperatureTracker(boothId)
        );
        tracker.boothName = boothName;
        tracker.updateTemperature(temperature);
    }

    @Scheduled(fixedRate = 10000)
    public void monitorTemperatures() {
        for (Map.Entry<String, BoothTemperatureTracker> entry : temperatureTrackers.entrySet()) {
            String boothId = entry.getKey();
            BoothTemperatureTracker tracker = entry.getValue();

            if (!boothManager.isBoothOnline(boothId)) {
                continue;
            }

            if (tracker.shouldTriggerThermalProtection()) {
                triggerThermalProtection(boothId, tracker);
            } else if (tracker.shouldResumePlayback()) {
                resumePlayback(boothId, tracker);
            } else if (tracker.getAlertDuration() > 0 && !tracker.isInThermalProtection()) {
                sendTemperatureAlert(boothId, tracker);
            }
        }
    }

    private void triggerThermalProtection(String boothId, BoothTemperatureTracker tracker) {
        tracker.setThermalProtection(true);
        
        System.out.println("触发过热保护: 展位 " + boothId + 
            ", 温度: " + tracker.currentTemperature + "°C");

        TemperatureAlert alert = createAlert(boothId, tracker, true);
        alert.setMessage("设备过热！已自动切换到降温模式，视频播放已暂停");

        WebSocketMessage<TemperatureAlert> msg = new WebSocketMessage<>(
            MessageType.THERMAL_PROTECTION,
            boothId,
            alert
        );

        boothManager.sendToBooth(boothId, msg);
        boothManager.broadcastToFrontends(msg);

        BoothStatus status = boothManager.getBoothStatus(boothId);
        if (status != null) {
            status.setCurrentVideo("THERMAL_PROTECTION");
        }
    }

    private void resumePlayback(String boothId, BoothTemperatureTracker tracker) {
        tracker.setThermalProtection(false);
        
        System.out.println("温度恢复正常，恢复播放: 展位 " + boothId + 
            ", 温度: " + tracker.currentTemperature + "°C");

        TemperatureAlert alert = createAlert(boothId, tracker, false);
        alert.setMessage("温度已恢复正常，视频播放已恢复");
        alert.setAlertLevel("INFO");

        WebSocketMessage<TemperatureAlert> msg = new WebSocketMessage<>(
            MessageType.RESUME_PLAYBACK,
            boothId,
            alert
        );

        boothManager.sendToBooth(boothId, msg);
        boothManager.broadcastToFrontends(msg);
    }

    private void sendTemperatureAlert(String boothId, BoothTemperatureTracker tracker) {
        TemperatureAlert alert = createAlert(boothId, tracker, false);
        alert.setMessage("温度超过阈值，请关注设备状态");

        WebSocketMessage<TemperatureAlert> msg = new WebSocketMessage<>(
            MessageType.TEMPERATURE_ALERT,
            boothId,
            alert
        );

        boothManager.broadcastToFrontends(msg);
    }

    private TemperatureAlert createAlert(String boothId, BoothTemperatureTracker tracker, boolean inProtection) {
        TemperatureAlert alert = new TemperatureAlert();
        alert.setBoothId(boothId);
        alert.setBoothName(tracker.boothName);
        alert.setCurrentTemperature(tracker.currentTemperature);
        alert.setThreshold(TEMPERATURE_THRESHOLD);
        alert.setAlertLevel(tracker.getAlertLevel());
        alert.setInThermalProtection(inProtection);
        alert.setAlertStartTime(tracker.firstOverThresholdTime);
        alert.setDurationSeconds(tracker.getAlertDuration() / 1000);
        return alert;
    }

    public boolean isBoothInThermalProtection(String boothId) {
        BoothTemperatureTracker tracker = temperatureTrackers.get(boothId);
        return tracker != null && tracker.isInThermalProtection();
    }

    public void cleanupOfflineBooth(String boothId) {
        temperatureTrackers.remove(boothId);
    }
}

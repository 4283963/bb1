package com.exhibition.control.task;

import com.exhibition.control.service.BoothManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ConnectionCleanupTask {

    @Autowired
    private BoothManager boothManager;

    @Scheduled(fixedRate = 30000)
    public void cleanupDeadConnections() {
        boothManager.cleanup();
    }
}

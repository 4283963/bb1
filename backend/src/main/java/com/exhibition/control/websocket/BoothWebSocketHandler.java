package com.exhibition.control.websocket;

import com.alibaba.fastjson.JSON;
import com.exhibition.control.model.BoothStatus;
import com.exhibition.control.model.MessageType;
import com.exhibition.control.model.WebSocketMessage;
import com.exhibition.control.service.BoothManager;
import com.exhibition.control.service.TemperatureMonitorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import javax.websocket.*;
import javax.websocket.server.PathParam;
import javax.websocket.server.ServerEndpoint;

@Component
@ServerEndpoint("/ws/booth/{boothId}")
public class BoothWebSocketHandler {

    private static BoothManager boothManager;
    private static TemperatureMonitorService temperatureMonitorService;

    @Autowired
    public void setBoothManager(BoothManager boothManager) {
        BoothWebSocketHandler.boothManager = boothManager;
    }

    @Autowired
    public void setTemperatureMonitorService(TemperatureMonitorService service) {
        BoothWebSocketHandler.temperatureMonitorService = service;
    }

    @OnOpen
    public void onOpen(Session session, @PathParam("boothId") String boothId) {
        try {
            boothManager.registerBooth(boothId, session);
            boothManager.broadcastToFrontends(createStatusMessage(boothId, true));
            System.out.println("展位客户端连接: " + boothId);
        } catch (Exception e) {
            System.err.println("展位连接处理异常: " + boothId + ", " + e.getMessage());
            e.printStackTrace();
        }
    }

    @OnClose
    public void onClose(Session session, @PathParam("boothId") String boothId) {
        try {
            boothManager.unregisterBooth(boothId);
            temperatureMonitorService.cleanupOfflineBooth(boothId);
            boothManager.broadcastToFrontends(createStatusMessage(boothId, false));
            System.out.println("展位客户端断开: " + boothId);
        } catch (Exception e) {
            System.err.println("展位断开处理异常: " + boothId + ", " + e.getMessage());
        }
    }

    @OnMessage
    public void onMessage(String message, Session session, @PathParam("boothId") String boothId) {
        try {
            if (message == null || message.isEmpty()) {
                return;
            }

            WebSocketMessage<?> msg;
            try {
                msg = JSON.parseObject(message, WebSocketMessage.class);
            } catch (Exception e) {
                System.err.println("解析消息失败: " + boothId + ", " + e.getMessage());
                return;
            }

            if (msg == null || msg.getType() == null) {
                return;
            }
            
            if (msg.getType() == MessageType.HEARTBEAT) {
                sendAck(session, boothId);
            } else if (msg.getType() == MessageType.BOOTH_STATUS || msg.getType() == MessageType.VIDEO_STATUS) {
                try {
                    BoothStatus status = JSON.parseObject(JSON.toJSONString(msg.getData()), BoothStatus.class);
                    if (status != null) {
                        status.setBoothId(boothId);
                        boothManager.updateBoothStatus(status);
                        
                        if (status.getGpuTemperature() != null) {
                            temperatureMonitorService.updateBoothTemperature(
                                boothId, 
                                status.getBoothName(), 
                                status.getGpuTemperature()
                            );
                        }
                        
                        boothManager.broadcastToFrontends(new WebSocketMessage<>(MessageType.BOOTH_STATUS, boothId, status));
                    }
                } catch (Exception e) {
                    System.err.println("处理展位状态失败: " + boothId + ", " + e.getMessage());
                }
            }
        } catch (Exception e) {
            System.err.println("展位消息处理异常: " + boothId + ", " + e.getMessage());
        }
    }

    @OnError
    public void onError(Session session, Throwable error, @PathParam("boothId") String boothId) {
        System.err.println("展位客户端错误: " + boothId + ", " + error.getMessage());
        try {
            boothManager.unregisterBooth(boothId);
        } catch (Exception e) {
            System.err.println("清理展位会话失败: " + boothId);
        }
    }

    private void sendAck(Session session, String boothId) {
        if (session == null || !session.isOpen()) {
            return;
        }
        
        WebSocketMessage<?> msg = new WebSocketMessage<>(MessageType.ACK, boothId, null);
        try {
            session.getAsyncRemote().sendText(JSON.toJSONString(msg));
        } catch (Exception e) {
            System.err.println("发送ACK失败: " + boothId);
        }
    }

    private WebSocketMessage<BoothStatus> createStatusMessage(String boothId, boolean online) {
        BoothStatus status = new BoothStatus();
        status.setBoothId(boothId);
        status.setOnline(online);
        return new WebSocketMessage<>(MessageType.BOOTH_STATUS, boothId, status);
    }
}

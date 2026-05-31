package com.exhibition.control.service;

import com.alibaba.fastjson.JSON;
import com.exhibition.control.model.BoothStatus;
import com.exhibition.control.model.WebSocketMessage;
import org.springframework.stereotype.Component;
import javax.websocket.Session;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class BoothManager {
    private final Map<String, Session> boothSessions = new ConcurrentHashMap<>();
    private final Map<String, BoothStatus> boothStatuses = new ConcurrentHashMap<>();
    private final Map<String, Session> frontendSessions = new ConcurrentHashMap<>();
    private final List<String> deadSessions = new CopyOnWriteArrayList<>();

    public void registerBooth(String boothId, Session session) {
        boothSessions.put(boothId, session);
        BoothStatus status = new BoothStatus();
        status.setBoothId(boothId);
        status.setOnline(true);
        status.setLastUpdateTime(System.currentTimeMillis());
        boothStatuses.put(boothId, status);
        deadSessions.remove(boothId);
    }

    public void unregisterBooth(String boothId) {
        boothSessions.remove(boothId);
        BoothStatus status = boothStatuses.get(boothId);
        if (status != null) {
            status.setOnline(false);
        }
    }

    public Session getBoothSession(String boothId) {
        return boothSessions.get(boothId);
    }

    public void updateBoothStatus(BoothStatus status) {
        status.setOnline(true);
        status.setLastUpdateTime(System.currentTimeMillis());
        boothStatuses.put(status.getBoothId(), status);
    }

    public BoothStatus getBoothStatus(String boothId) {
        return boothStatuses.get(boothId);
    }

    public Map<String, BoothStatus> getAllBoothStatuses() {
        return new ConcurrentHashMap<>(boothStatuses);
    }

    public void registerFrontend(String sessionId, Session session) {
        frontendSessions.put(sessionId, session);
        deadSessions.remove("frontend_" + sessionId);
    }

    public void unregisterFrontend(String sessionId) {
        frontendSessions.remove(sessionId);
    }

    public List<Session> getFrontendSessionList() {
        return new ArrayList<>(frontendSessions.values());
    }

    public boolean isBoothOnline(String boothId) {
        return boothSessions.containsKey(boothId);
    }

    public void sendToBooth(String boothId, WebSocketMessage<?> message) {
        Session session = boothSessions.get(boothId);
        if (session == null) {
            return;
        }
        
        if (!session.isOpen()) {
            unregisterBooth(boothId);
            return;
        }

        String json = JSON.toJSONString(message);
        try {
            session.getAsyncRemote().sendText(json, result -> {
                if (!result.isOK()) {
                    System.err.println("发送消息到展位失败: " + boothId + ", " + result.getException().getMessage());
                    if (!session.isOpen()) {
                        unregisterBooth(boothId);
                    }
                }
            });
        } catch (Exception e) {
            System.err.println("发送消息到展位异常: " + boothId + ", " + e.getMessage());
            if (!session.isOpen()) {
                unregisterBooth(boothId);
            }
        }
    }

    public void broadcastToFrontends(WebSocketMessage<?> message) {
        String json = JSON.toJSONString(message);
        List<Session> sessions = getFrontendSessionList();
        
        for (Session session : sessions) {
            if (session == null || !session.isOpen()) {
                continue;
            }

            try {
                session.getAsyncRemote().sendText(json, result -> {
                    if (!result.isOK()) {
                        System.err.println("发送消息到前端失败: " + session.getId() + ", " + result.getException().getMessage());
                        if (!session.isOpen()) {
                            unregisterFrontend(session.getId());
                        }
                    }
                });
            } catch (Exception e) {
                System.err.println("发送消息到前端异常: " + session.getId() + ", " + e.getMessage());
                if (!session.isOpen()) {
                    unregisterFrontend(session.getId());
                }
            }
        }
    }

    public void sendToFrontend(String sessionId, WebSocketMessage<?> message) {
        Session session = frontendSessions.get(sessionId);
        if (session == null || !session.isOpen()) {
            return;
        }

        String json = JSON.toJSONString(message);
        try {
            session.getAsyncRemote().sendText(json, result -> {
                if (!result.isOK()) {
                    System.err.println("发送消息到指定前端失败: " + sessionId + ", " + result.getException().getMessage());
                    if (!session.isOpen()) {
                        unregisterFrontend(sessionId);
                    }
                }
            });
        } catch (Exception e) {
            System.err.println("发送消息到指定前端异常: " + sessionId + ", " + e.getMessage());
            if (!session.isOpen()) {
                unregisterFrontend(sessionId);
            }
        }
    }

    public void cleanup() {
        boothSessions.entrySet().removeIf(entry -> {
            Session session = entry.getValue();
            if (session == null || !session.isOpen()) {
                BoothStatus status = boothStatuses.get(entry.getKey());
                if (status != null) {
                    status.setOnline(false);
                }
                return true;
            }
            return false;
        });

        frontendSessions.entrySet().removeIf(entry -> {
            Session session = entry.getValue();
            return session == null || !session.isOpen();
        });
    }
}

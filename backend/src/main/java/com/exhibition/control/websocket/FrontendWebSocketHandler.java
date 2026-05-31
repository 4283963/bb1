package com.exhibition.control.websocket;

import com.alibaba.fastjson.JSON;
import com.exhibition.control.model.*;
import com.exhibition.control.service.BoothManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import javax.websocket.*;
import javax.websocket.server.ServerEndpoint;

@Component
@ServerEndpoint("/ws/frontend")
public class FrontendWebSocketHandler {

    private static BoothManager boothManager;

    @Autowired
    public void setBoothManager(BoothManager boothManager) {
        FrontendWebSocketHandler.boothManager = boothManager;
    }

    @OnOpen
    public void onOpen(Session session) {
        try {
            boothManager.registerFrontend(session.getId(), session);
            boothManager.sendToFrontend(session.getId(), 
                new WebSocketMessage<>(MessageType.ACK, null, boothManager.getAllBoothStatuses()));
            System.out.println("前端控制后台连接: " + session.getId());
        } catch (Exception e) {
            System.err.println("前端连接处理异常: " + session.getId() + ", " + e.getMessage());
            e.printStackTrace();
        }
    }

    @OnClose
    public void onClose(Session session) {
        try {
            boothManager.unregisterFrontend(session.getId());
            System.out.println("前端控制后台断开: " + session.getId());
        } catch (Exception e) {
            System.err.println("前端断开处理异常: " + session.getId() + ", " + e.getMessage());
        }
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        try {
            if (message == null || message.isEmpty()) {
                return;
            }

            WebSocketMessage<?> msg;
            try {
                msg = JSON.parseObject(message, WebSocketMessage.class);
            } catch (Exception e) {
                System.err.println("解析前端消息失败: " + session.getId() + ", " + e.getMessage());
                return;
            }

            if (msg == null || msg.getType() == null) {
                return;
            }
            
            if (msg.getType() == MessageType.SWITCH_VIDEO) {
                try {
                    SwitchVideoRequest request = JSON.parseObject(JSON.toJSONString(msg.getData()), SwitchVideoRequest.class);
                    if (request != null && request.getBoothId() != null) {
                        sendSwitchVideoToBooth(request);
                        System.out.println("前端请求切换视频: 展位=" + request.getBoothId() + ", 视频=" + request.getVideoName());
                    }
                } catch (Exception e) {
                    System.err.println("处理切换视频失败: " + e.getMessage());
                }
            } else if (msg.getType() == MessageType.HEARTBEAT) {
                sendAck(session);
            }
        } catch (Exception e) {
            System.err.println("前端消息处理异常: " + session.getId() + ", " + e.getMessage());
        }
    }

    @OnError
    public void onError(Session session, Throwable error) {
        System.err.println("前端控制后台错误: " + session.getId() + ", " + error.getMessage());
        try {
            boothManager.unregisterFrontend(session.getId());
        } catch (Exception e) {
            System.err.println("清理前端会话失败: " + session.getId());
        }
    }

    private void sendAck(Session session) {
        if (session == null || !session.isOpen()) {
            return;
        }
        
        WebSocketMessage<?> msg = new WebSocketMessage<>(MessageType.ACK, null, null);
        try {
            session.getAsyncRemote().sendText(JSON.toJSONString(msg));
        } catch (Exception e) {
            System.err.println("发送ACK到前端失败: " + session.getId());
        }
    }

    private void sendSwitchVideoToBooth(SwitchVideoRequest request) {
        if (request == null || request.getBoothId() == null) {
            return;
        }

        WebSocketMessage<SwitchVideoRequest> msg = new WebSocketMessage<>(
            MessageType.SWITCH_VIDEO, 
            request.getBoothId(), 
            request
        );
        
        boothManager.sendToBooth(request.getBoothId(), msg);
    }
}

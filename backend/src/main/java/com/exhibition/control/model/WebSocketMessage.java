package com.exhibition.control.model;

import lombok.Data;

@Data
public class WebSocketMessage<T> {
    private MessageType type;
    private String boothId;
    private Long timestamp;
    private T data;

    public WebSocketMessage() {
        this.timestamp = System.currentTimeMillis();
    }

    public WebSocketMessage(MessageType type, String boothId, T data) {
        this.type = type;
        this.boothId = boothId;
        this.data = data;
        this.timestamp = System.currentTimeMillis();
    }
}

package websocket

import (
	"encoding/json"
	"log"
	"net/url"
	"sync"
	"time"

	"github.com/gorilla/websocket"

	"exhibition-client/internal/monitor"
	"exhibition-client/internal/player"
	"exhibition-client/internal/types"
)

type Client struct {
	boothId       string
	boothName     string
	serverAddr    string
	conn          *websocket.Conn
	player        *player.VideoPlayer
	mu            sync.RWMutex
	closeChan     chan struct{}
	connected     bool
	reconnecting  bool
	done          chan struct{}
	messageQueue  chan types.WebSocketMessage
}

func NewClient(boothId, boothName, serverAddr string) *Client {
	return &Client{
		boothId:      boothId,
		boothName:    boothName,
		serverAddr:   serverAddr,
		player:       player.NewVideoPlayer(),
		closeChan:    make(chan struct{}),
		done:         make(chan struct{}),
		messageQueue: make(chan types.WebSocketMessage, 100),
	}
}

func (c *Client) Connect() error {
	return c.connectWithRetry()
}

func (c *Client) connectWithRetry() error {
	maxRetries := 5
	baseDelay := time.Second

	for i := 0; i < maxRetries; i++ {
		err := c.tryConnect()
		if err == nil {
			return nil
		}

		log.Printf("连接失败 (尝试 %d/%d): %v", i+1, maxRetries, err)
		
		if i < maxRetries-1 {
			delay := baseDelay * time.Duration(1<<uint(i))
			log.Printf("等待 %v 后重试...", delay)
			time.Sleep(delay)
		}
	}

	return nil
}

func (c *Client) tryConnect() error {
	u := url.URL{Scheme: "ws", Host: c.serverAddr, Path: "/ws/booth/" + c.boothId}
	
	log.Printf("正在连接服务器: %s", u.String())
	
	conn, _, err := websocket.DefaultDialer.Dial(u.String(), nil)
	if err != nil {
		return err
	}

	c.mu.Lock()
	c.conn = conn
	c.connected = true
	c.reconnecting = false
	c.closeChan = make(chan struct{})
	c.mu.Unlock()

	go c.readLoop()
	go c.heartbeatLoop()
	go c.statusReportLoop()
	go c.messageSender()

	log.Println("连接服务器成功")
	return nil
}

func (c *Client) readLoop() {
	defer func() {
		if r := recover(); r != nil {
			log.Printf("readLoop panic 恢复: %v", r)
		}
	}()

	for {
		c.mu.RLock()
		conn := c.conn
		connected := c.connected
		c.mu.RUnlock()

		if !connected || conn == nil {
			return
		}

		_, msg, err := conn.ReadMessage()
		if err != nil {
			log.Printf("读取消息错误: %v", err)
			c.handleDisconnect()
			return
		}

		c.handleMessage(msg)
	}
}

func (c *Client) handleMessage(msg []byte) {
	defer func() {
		if r := recover(); r != nil {
			log.Printf("handleMessage panic 恢复: %v", r)
		}
	}()

	var wsMsg types.WebSocketMessage
	if err := json.Unmarshal(msg, &wsMsg); err != nil {
		log.Printf("解析消息错误: %v", err)
		return
	}

	switch wsMsg.Type {
	case types.MessageTypeSwitchVideo:
		if c.player.IsInThermalProtection() {
			log.Println("过热保护中，忽略视频切换指令")
			return
		}

		data, err := json.Marshal(wsMsg.Data)
		if err != nil {
			log.Printf("解析切换视频消息错误: %v", err)
			return
		}

		var req types.SwitchVideoRequest
		if err := json.Unmarshal(data, &req); err != nil {
			log.Printf("解析切换视频请求错误: %v", err)
			return
		}

		log.Printf("收到切换视频指令: %s -> %s", req.VideoId, req.VideoName)
		c.player.Play(req.VideoId, req.VideoName, 180)
		c.sendAck()

	case types.MessageTypeThermalProtection:
		data, err := json.Marshal(wsMsg.Data)
		if err != nil {
			log.Printf("解析过热保护消息错误: %v", err)
			return
		}

		var alert types.TemperatureAlert
		if err := json.Unmarshal(data, &alert); err != nil {
			log.Printf("解析过热保护告警错误: %v", err)
			return
		}

		log.Printf("⚠️  过热保护触发: %.1f°C, %s", alert.CurrentTemperature, alert.Message)
		c.player.EnterThermalProtection()
		c.sendAck()

	case types.MessageTypeResumePlayback:
		data, err := json.Marshal(wsMsg.Data)
		if err != nil {
			log.Printf("解析恢复播放消息错误: %v", err)
			return
		}

		var alert types.TemperatureAlert
		if err := json.Unmarshal(data, &alert); err != nil {
			log.Printf("解析恢复播放告警错误: %v", err)
			return
		}

		log.Printf("✅ 温度恢复正常: %.1f°C, %s", alert.CurrentTemperature, alert.Message)
		c.player.ResumeFromThermalProtection()
		c.sendAck()

	case types.MessageTypeTemperatureAlert:
		data, err := json.Marshal(wsMsg.Data)
		if err != nil {
			log.Printf("解析温度告警消息错误: %v", err)
			return
		}

		var alert types.TemperatureAlert
		if err := json.Unmarshal(data, &alert); err != nil {
			log.Printf("解析温度告警错误: %v", err)
			return
		}

		log.Printf("⚠️  温度告警: %.1f°C (阈值: %.1f°C), 级别: %s, %s",
			alert.CurrentTemperature, alert.Threshold, alert.AlertLevel, alert.Message)

	case types.MessageTypeAck:
		log.Println("收到服务器心跳响应")
	}
}

func (c *Client) heartbeatLoop() {
	ticker := time.NewTicker(30 * time.Second)
	defer ticker.Stop()

	for {
		select {
		case <-c.closeChan:
			return
		case <-ticker.C:
			c.sendHeartbeat()
		}
	}
}

func (c *Client) statusReportLoop() {
	ticker := time.NewTicker(2 * time.Second)
	defer ticker.Stop()

	for {
		select {
		case <-c.closeChan:
			return
		case <-ticker.C:
			c.reportStatus()
		}
	}
}

func (c *Client) messageSender() {
	for {
		select {
		case <-c.closeChan:
			return
		case msg := <-c.messageQueue:
			c.sendMessageDirect(msg)
		}
	}
}

func (c *Client) sendHeartbeat() {
	c.mu.RLock()
	defer c.mu.RUnlock()

	if !c.connected || c.conn == nil {
		return
	}

	msg := types.WebSocketMessage{
		Type:      types.MessageTypeHeartbeat,
		BoothId:   c.boothId,
		Timestamp: time.Now().UnixMilli(),
	}

	select {
	case c.messageQueue <- msg:
	default:
		log.Println("消息队列已满，丢弃心跳消息")
	}
}

func (c *Client) sendAck() {
	c.mu.RLock()
	defer c.mu.RUnlock()

	if !c.connected || c.conn == nil {
		return
	}

	msg := types.WebSocketMessage{
		Type:      types.MessageTypeAck,
		BoothId:   c.boothId,
		Timestamp: time.Now().UnixMilli(),
	}

	select {
	case c.messageQueue <- msg:
	default:
		log.Println("消息队列已满，丢弃ACK消息")
	}
}

func (c *Client) reportStatus() {
	c.mu.RLock()
	defer c.mu.RUnlock()

	if !c.connected || c.conn == nil {
		return
	}

	stats, err := monitor.GetSystemStats()
	if err != nil {
		log.Printf("获取系统状态错误: %v", err)
		return
	}

	videoId, videoName, position, duration, isPlaying := c.player.GetStatus()

	status := types.BoothStatus{
		BoothId:         c.boothId,
		BoothName:       c.boothName,
		Online:          true,
		CurrentVideo:    videoId,
		CurrentPosition: position,
		VideoDuration:   duration,
		GPUTemperature:  stats.GPUTemperature,
		CPUUsage:        stats.CPUUsage,
		LastUpdateTime:  time.Now().UnixMilli(),
	}

	msg := types.WebSocketMessage{
		Type:      types.MessageTypeBoothStatus,
		BoothId:   c.boothId,
		Timestamp: time.Now().UnixMilli(),
		Data:      status,
	}

	if isPlaying {
		msg.Type = types.MessageTypeVideoStatus
	}

	select {
	case c.messageQueue <- msg:
	default:
		log.Println("消息队列已满，丢弃状态消息")
	}
}

func (c *Client) sendMessageDirect(msg types.WebSocketMessage) {
	c.mu.RLock()
	conn := c.conn
	connected := c.connected
	c.mu.RUnlock()

	if !connected || conn == nil {
		return
	}

	data, err := json.Marshal(msg)
	if err != nil {
		log.Printf("序列化消息错误: %v", err)
		return
	}

	c.mu.Lock()
	err = conn.WriteMessage(websocket.TextMessage, data)
	c.mu.Unlock()

	if err != nil {
		log.Printf("发送消息错误: %v", err)
		c.handleDisconnect()
	}
}

func (c *Client) handleDisconnect() {
	c.mu.Lock()
	if !c.connected || c.reconnecting {
		c.mu.Unlock()
		return
	}
	
	c.connected = false
	c.reconnecting = true
	close(c.closeChan)
	c.player.Stop()
	c.mu.Unlock()

	log.Println("连接断开，开始自动重连...")
	go c.autoReconnect()
}

func (c *Client) autoReconnect() {
	maxRetries := 0
	baseDelay := time.Second
	retryCount := 0

	for {
		c.mu.RLock()
		if c.connected {
			c.mu.RUnlock()
			return
		}
		c.mu.RUnlock()

		retryCount++
		delay := baseDelay * time.Duration(1<<uint(retryCount-1))
		if delay > 30*time.Second {
			delay = 30 * time.Second
		}

		log.Printf("第 %d 次重连，等待 %v...", retryCount, delay)
		time.Sleep(delay)

		err := c.tryConnect()
		if err == nil {
			log.Println("重连成功")
			return
		}

		log.Printf("重连失败: %v", err)

		if maxRetries > 0 && retryCount >= maxRetries {
			log.Println("达到最大重连次数，停止重连")
			c.mu.Lock()
			c.reconnecting = false
			c.mu.Unlock()
			return
		}
	}
}

func (c *Client) Close() {
	c.mu.Lock()
	defer c.mu.Unlock()

	if !c.connected && !c.reconnecting {
		return
	}

	select {
	case <-c.closeChan:
	default:
		close(c.closeChan)
	}

	c.player.Stop()
	
	if c.conn != nil {
		c.conn.Close()
	}
	
	c.connected = false
	c.reconnecting = false

	log.Println("连接已关闭")
}

func (c *Client) IsConnected() bool {
	c.mu.RLock()
	defer c.mu.RUnlock()
	return c.connected
}

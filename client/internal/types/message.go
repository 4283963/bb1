package types

type MessageType string

const (
	MessageTypeHeartbeat       MessageType = "HEARTBEAT"
	MessageTypeRegister        MessageType = "REGISTER"
	MessageTypeSwitchVideo     MessageType = "SWITCH_VIDEO"
	MessageTypeVideoStatus     MessageType = "VIDEO_STATUS"
	MessageTypeBoothStatus     MessageType = "BOOTH_STATUS"
	MessageTypeError           MessageType = "ERROR"
	MessageTypeAck             MessageType = "ACK"
	MessageTypeTemperatureAlert MessageType = "TEMPERATURE_ALERT"
	MessageTypeThermalProtection MessageType = "THERMAL_PROTECTION"
	MessageTypeResumePlayback  MessageType = "RESUME_PLAYBACK"
)

type WebSocketMessage struct {
	Type      MessageType `json:"type"`
	BoothId   string      `json:"boothId"`
	Timestamp int64       `json:"timestamp"`
	Data      interface{} `json:"data,omitempty"`
}

type BoothStatus struct {
	BoothId         string  `json:"boothId"`
	BoothName       string  `json:"boothName"`
	Online          bool    `json:"online"`
	CurrentVideo    string  `json:"currentVideo"`
	CurrentPosition int     `json:"currentPosition"`
	VideoDuration   int     `json:"videoDuration"`
	GPUTemperature  float64 `json:"gpuTemperature"`
	CPUUsage        float64 `json:"cpuUsage"`
	LastUpdateTime  int64   `json:"lastUpdateTime"`
}

type SwitchVideoRequest struct {
	BoothId   string `json:"boothId"`
	VideoId   string `json:"videoId"`
	VideoName string `json:"videoName"`
	VideoUrl  string `json:"videoUrl"`
}

type VideoStatus struct {
	VideoId     string `json:"videoId"`
	Position    int    `json:"position"`
	Duration    int    `json:"duration"`
	IsPlaying   bool   `json:"isPlaying"`
}

type TemperatureAlert struct {
	BoothId            string  `json:"boothId"`
	BoothName          string  `json:"boothName"`
	CurrentTemperature float64 `json:"currentTemperature"`
	Threshold          float64 `json:"threshold"`
	AlertLevel         string  `json:"alertLevel"`
	Message            string  `json:"message"`
	InThermalProtection bool   `json:"inThermalProtection"`
	AlertStartTime     int64   `json:"alertStartTime"`
	DurationSeconds    int64   `json:"durationSeconds"`
}

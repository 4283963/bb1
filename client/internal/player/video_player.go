package player

import (
	"sync"
	"time"
)

type PlayMode int

const (
	ModeVideo PlayMode = iota
	ModeThermalProtection
	ModePaused
)

type VideoPlayer struct {
	mu            sync.RWMutex
	currentVideo  string
	videoName     string
	position      int
	duration      int
	isPlaying     bool
	mode          PlayMode
	stopChan      chan struct{}
	lastVideoId   string
	lastVideoName string
}

func NewVideoPlayer() *VideoPlayer {
	return &VideoPlayer{
		stopChan: make(chan struct{}),
		mode:     ModePaused,
	}
}

func (vp *VideoPlayer) Play(videoId, videoName string, duration int) {
	vp.mu.Lock()
	defer vp.mu.Unlock()

	vp.lastVideoId = videoId
	vp.lastVideoName = videoName

	if vp.isPlaying {
		close(vp.stopChan)
		vp.stopChan = make(chan struct{})
	}

	vp.currentVideo = videoId
	vp.videoName = videoName
	vp.duration = duration
	vp.position = 0
	vp.isPlaying = true
	vp.mode = ModeVideo

	go vp.playLoop(vp.stopChan)
}

func (vp *VideoPlayer) playLoop(stopChan chan struct{}) {
	ticker := time.NewTicker(time.Second)
	defer ticker.Stop()

	for {
		select {
		case <-ticker.C:
			vp.mu.Lock()
			if vp.mode == ModeVideo && vp.position < vp.duration {
				vp.position++
			} else if vp.mode == ModeVideo {
				vp.position = 0
			}
			vp.mu.Unlock()
		case <-stopChan:
			return
		}
	}
}

func (vp *VideoPlayer) EnterThermalProtection() {
	vp.mu.Lock()
	defer vp.mu.Unlock()

	if vp.mode == ModeThermalProtection {
		return
	}

	if vp.isPlaying {
		close(vp.stopChan)
		vp.stopChan = make(chan struct{})
		vp.isPlaying = false
	}

	vp.mode = ModeThermalProtection
	vp.currentVideo = "THERMAL_PROTECTION"
}

func (vp *VideoPlayer) ResumeFromThermalProtection() {
	vp.mu.Lock()
	defer vp.mu.Unlock()

	if vp.mode != ModeThermalProtection {
		return
	}

	vp.mode = ModeVideo
	vp.currentVideo = vp.lastVideoId
	vp.videoName = vp.lastVideoName
	vp.position = 0
	vp.isPlaying = true

	go vp.playLoop(vp.stopChan)
}

func (vp *VideoPlayer) GetStatus() (string, string, int, int, bool) {
	vp.mu.RLock()
	defer vp.mu.RUnlock()
	return vp.currentVideo, vp.videoName, vp.position, vp.duration, vp.isPlaying
}

func (vp *VideoPlayer) GetMode() PlayMode {
	vp.mu.RLock()
	defer vp.mu.RUnlock()
	return vp.mode
}

func (vp *VideoPlayer) Stop() {
	vp.mu.Lock()
	defer vp.mu.Unlock()

	if vp.isPlaying {
		close(vp.stopChan)
		vp.isPlaying = false
	}
	vp.mode = ModePaused
}

func (vp *VideoPlayer) IsInThermalProtection() bool {
	vp.mu.RLock()
	defer vp.mu.RUnlock()
	return vp.mode == ModeThermalProtection
}

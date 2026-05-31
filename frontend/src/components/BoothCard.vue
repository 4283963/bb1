<template>
  <div class="booth-card" :class="{ 
    online: booth.online, 
    offline: !booth.online,
    'thermal-alert': hasAlert,
    'thermal-protection': inThermalProtection
  }">
    <div class="card-header">
      <div class="booth-info">
        <el-icon class="booth-icon">
          <component :is="inThermalProtection ? 'Warning' : 'Monitor'" />
        </el-icon>
        <div class="booth-name-wrapper">
          <h3 class="booth-name">
            {{ booth.boothName || booth.boothId }}
            <el-icon v-if="hasAlert && !inThermalProtection" class="alert-icon warning">
              <Bell />
            </el-icon>
            <el-icon v-if="inThermalProtection" class="alert-icon danger">
              <WarningFilled />
            </el-icon>
          </h3>
          <span class="booth-id">{{ booth.boothId }}</span>
        </div>
      </div>
      <span class="status-badge" :class="booth.online ? 'online' : 'offline'">
        <span class="status-dot"></span>
        {{ booth.online ? '在线' : '离线' }}
      </span>
    </div>

    <div class="card-body">
      <div class="video-info thermal-protection" v-if="inThermalProtection">
        <el-icon class="thermal-icon"><WarningFilled /></el-icon>
        <div class="thermal-message">
          <div class="thermal-title">设备降温中</div>
          <div class="thermal-desc">温度过高，视频播放已暂停</div>
          <div class="thermal-temp">
            当前温度: <span class="temp-high">{{ alert?.currentTemperature?.toFixed(1) }}°C</span>
          </div>
        </div>
      </div>

      <div class="video-info" v-else-if="booth.online && booth.currentVideo && booth.currentVideo !== 'THERMAL_PROTECTION'">
        <div class="video-label">
          <el-icon><VideoPlay /></el-icon>
          当前播放
        </div>
        <div class="video-name">{{ getVideoName(booth.currentVideo) }}</div>
        <div class="progress-bar">
          <div class="progress-fill" :style="{ width: progressPercent + '%' }"></div>
        </div>
        <div class="progress-text">
          <span>{{ formatTime(booth.currentPosition) }}</span>
          <span>{{ formatTime(booth.videoDuration) }}</span>
        </div>
      </div>

      <div class="video-info empty-video" v-else-if="booth.online">
        <el-icon><VideoPause /></el-icon>
        <span>暂无播放内容</span>
      </div>

      <div class="video-info offline-video" v-else>
        <el-icon><Connection /></el-icon>
        <span>客户端未连接</span>
      </div>

      <div class="system-stats" v-if="booth.online">
        <div class="stat-item">
          <div class="temp-indicator" :class="tempStatus">
            <el-icon><Cpu /></el-icon>
            <span class="stat-label">GPU温度</span>
            <span class="temp-value">{{ booth.gpuTemperature?.toFixed(1) || '--' }}°C</span>
          </div>
        </div>
        <div class="stat-item">
          <div class="cpu-indicator">
            <el-icon><Odometer /></el-icon>
            <span class="stat-label">CPU占用</span>
            <span class="cpu-value">{{ booth.cpuUsage?.toFixed(1) || '--' }}%</span>
          </div>
        </div>
      </div>
    </div>

    <div class="card-footer">
      <el-select
        v-model="selectedVideo"
        placeholder="选择视频"
        :disabled="!booth.online"
        size="small"
        class="video-select"
      >
        <el-option
          v-for="video in videos"
          :key="video.id"
          :label="video.name"
          :value="video.id"
        />
      </el-select>
      <el-button
        type="primary"
        size="small"
        :disabled="!booth.online || !selectedVideo || isSwitching || inThermalProtection"
        :loading="isSwitching"
        @click="handleSwitchVideo"
      >
        <el-icon v-if="!isSwitching"><Switch /></el-icon>
        <el-icon v-else><Loading /></el-icon>
        {{ isSwitching ? '切换中' : '切换' }}
      </el-button>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { Monitor, VideoPlay, VideoPause, Connection, Cpu, Odometer, Switch, Loading, Warning, WarningFilled, Bell } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useBoothStore } from '../stores/booth'

const boothStore = useBoothStore()

const props = defineProps({
  booth: {
    type: Object,
    required: true
  },
  videos: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['switch-video'])

const selectedVideo = ref('')
const isSwitching = ref(false)
let switchCooldown = false

const alert = computed(() => boothStore.getBoothAlert(props.booth.boothId))
const hasAlert = computed(() => alert.value !== null)
const inThermalProtection = computed(() => boothStore.isBoothInThermalProtection(props.booth.boothId))

const progressPercent = computed(() => {
  if (!props.booth.videoDuration || props.booth.videoDuration === 0) return 0
  return (props.booth.currentPosition / props.booth.videoDuration) * 100
})

const tempStatus = computed(() => {
  const temp = props.booth.gpuTemperature || 0
  if (temp >= 70) return 'danger'
  if (temp >= 55) return 'warning'
  return 'normal'
})

const formatTime = (seconds) => {
  if (!seconds) return '00:00'
  const mins = Math.floor(seconds / 60)
  const secs = seconds % 60
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`
}

const getVideoName = (videoId) => {
  const video = props.videos.find(v => v.id === videoId)
  return video ? video.name : videoId
}

const handleSwitchVideo = async () => {
  if (inThermalProtection.value) {
    ElMessage.warning('设备过热保护中，无法切换视频')
    return
  }

  if (switchCooldown || isSwitching.value) {
    ElMessage.warning('操作太频繁，请稍候')
    return
  }

  const video = props.videos.find(v => v.id === selectedVideo.value)
  if (!video) {
    ElMessage.warning('请先选择视频')
    return
  }

  switchCooldown = true
  isSwitching.value = true

  try {
    emit('switch-video', props.booth.boothId, video)
    selectedVideo.value = ''
  } finally {
    setTimeout(() => {
      isSwitching.value = false
    }, 500)
    
    setTimeout(() => {
      switchCooldown = false
    }, 1000)
  }
}
</script>

<style scoped>
.booth-card {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  transition: all 0.3s ease;
}

.booth-card.thermal-alert {
  border-color: #fbbf24 !important;
  box-shadow: 0 0 20px rgba(251, 191, 36, 0.3);
}

.booth-card.thermal-protection {
  border-color: #ef4444 !important;
  box-shadow: 0 0 30px rgba(239, 68, 68, 0.4);
  animation: pulse-danger 2s infinite;
}

@keyframes pulse-danger {
  0%, 100% {
    box-shadow: 0 0 30px rgba(239, 68, 68, 0.4);
  }
  50% {
    box-shadow: 0 0 50px rgba(239, 68, 68, 0.6);
  }
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}

.booth-info {
  display: flex;
  align-items: center;
  gap: 12px;
}

.booth-icon {
  font-size: 28px;
  color: #3b82f6;
}

.booth-name-wrapper {
  display: flex;
  flex-direction: column;
}

.booth-name {
  font-size: 16px;
  font-weight: 600;
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
}

.alert-icon {
  font-size: 18px;

  &.warning {
    color: #fbbf24;
    animation: shake 0.5s infinite;
  }

  &.danger {
    color: #ef4444;
    animation: shake 0.3s infinite;
  }
}

@keyframes shake {
  0%, 100% { transform: rotate(0deg); }
  25% { transform: rotate(-10deg); }
  75% { transform: rotate(10deg); }
}

.booth-id {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.5);
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: currentColor;
}

.card-body {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.video-info {
  background: rgba(0, 0, 0, 0.2);
  border-radius: 8px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;

  &.empty-video,
  &.offline-video {
    flex-direction: row;
    align-items: center;
    justify-content: center;
    gap: 8px;
    color: rgba(255, 255, 255, 0.5);
  }

  &.thermal-protection {
    background: linear-gradient(135deg, rgba(239, 68, 68, 0.3), rgba(239, 68, 68, 0.1));
    border: 2px solid rgba(239, 68, 68, 0.5);
    flex-direction: row;
    align-items: center;
    gap: 16px;
  }
}

.thermal-icon {
  font-size: 48px;
  color: #ef4444;
  flex-shrink: 0;
}

.thermal-message {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.thermal-title {
  font-size: 18px;
  font-weight: 600;
  color: #ef4444;
}

.thermal-desc {
  font-size: 13px;
  color: rgba(255, 255, 255, 0.7);
}

.thermal-temp {
  font-size: 14px;
  margin-top: 4px;
  color: rgba(255, 255, 255, 0.8);

  .temp-high {
    color: #ef4444;
    font-weight: 600;
    font-size: 16px;
  }
}

.video-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.6);
}

.video-name {
  font-size: 14px;
  font-weight: 500;
  color: #fff;
}

.progress-text {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.6);
}

.system-stats {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.stat-item {
  background: rgba(0, 0, 0, 0.2);
  border-radius: 8px;
  padding: 10px;
}

.temp-indicator,
.cpu-indicator {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;

  .stat-label {
    font-size: 11px;
    color: rgba(255, 255, 255, 0.5);
  }

  .temp-value,
  .cpu-value {
    font-size: 16px;
    font-weight: 600;
  }
}

.cpu-indicator {
  .cpu-value {
    color: #60a5fa;
  }
}

.card-footer {
  display: flex;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px solid rgba(255, 255, 255, 0.1);
}

.video-select {
  flex: 1;
}
</style>

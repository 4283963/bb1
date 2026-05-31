import { defineStore } from 'pinia'
import { ref } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'

export const useBoothStore = defineStore('booth', () => {
  const booths = ref({})
  const videos = ref([])
  const wsConnected = ref(false)
  const wsConnecting = ref(false)
  const temperatureAlerts = ref({})
  
  let ws = null
  let reconnectAttempts = 0
  let reconnectTimer = null
  let heartbeatTimer = null
  
  const messageQueue = []
  let isProcessingQueue = false

  const MAX_RECONNECT_ATTEMPTS = 10
  const BASE_RECONNECT_DELAY = 1000
  const MAX_RECONNECT_DELAY = 30000

  const connectWebSocket = () => {
    if (wsConnecting.value || (ws && ws.readyState === WebSocket.OPEN)) {
      return
    }

    wsConnecting.value = true
    
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const wsUrl = `${protocol}//${window.location.host}/ws/frontend`
    
    console.log(`正在连接 WebSocket: ${wsUrl}`)
    
    ws = new WebSocket(wsUrl)

    ws.onopen = () => {
      console.log('WebSocket连接成功')
      wsConnected.value = true
      wsConnecting.value = false
      reconnectAttempts = 0
      startHeartbeat()
      processMessageQueue()
    }

    ws.onmessage = (event) => {
      try {
        const message = JSON.parse(event.data)
        handleMessage(message)
      } catch (error) {
        console.error('解析WebSocket消息失败:', error)
      }
    }

    ws.onclose = (event) => {
      console.log(`WebSocket连接断开, code: ${event.code}, reason: ${event.reason}`)
      wsConnected.value = false
      wsConnecting.value = false
      stopHeartbeat()
      
      if (!event.wasClean) {
        scheduleReconnect()
      }
    }

    ws.onerror = (error) => {
      console.error('WebSocket错误:', error)
      wsConnecting.value = false
    }
  }

  const scheduleReconnect = () => {
    if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
      console.error('达到最大重连次数，停止重连')
      ElMessage.error('连接服务器失败，请刷新页面重试')
      return
    }

    reconnectAttempts++
    const delay = Math.min(
      BASE_RECONNECT_DELAY * Math.pow(2, reconnectAttempts - 1),
      MAX_RECONNECT_DELAY
    )

    console.log(`第 ${reconnectAttempts} 次重连，${delay}ms 后尝试...`)
    
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
    }

    reconnectTimer = setTimeout(() => {
      connectWebSocket()
    }, delay)
  }

  const startHeartbeat = () => {
    stopHeartbeat()
    heartbeatTimer = setInterval(() => {
      if (ws && ws.readyState === WebSocket.OPEN) {
        sendMessage({
          type: 'HEARTBEAT',
          timestamp: Date.now()
        })
      }
    }, 30000)
  }

  const stopHeartbeat = () => {
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer)
      heartbeatTimer = null
    }
  }

  const handleMessage = (message) => {
    switch (message.type) {
      case 'ACK':
        if (message.data && typeof message.data === 'object') {
          Object.values(message.data).forEach(booth => {
            if (booth && booth.boothId) {
              booths.value[booth.boothId] = booth
            }
          })
        }
        break
      case 'BOOTH_STATUS':
      case 'VIDEO_STATUS':
        if (message.data && message.data.boothId) {
          booths.value[message.boothId] = message.data
        }
        break
      case 'TEMPERATURE_ALERT':
        if (message.data && message.data.boothId) {
          temperatureAlerts.value[message.data.boothId] = message.data
          if (message.data.alertLevel === 'WARNING') {
            ElMessage.warning(`展位 ${message.data.boothName} 温度告警: ${message.data.message}`)
          }
        }
        break
      case 'THERMAL_PROTECTION':
        if (message.data && message.data.boothId) {
          temperatureAlerts.value[message.data.boothId] = message.data
          if (booths.value[message.data.boothId]) {
            booths.value[message.data.boothId].currentVideo = 'THERMAL_PROTECTION'
          }
          ElMessage.error(`⚠️ 过热保护触发: 展位 ${message.data.boothName} - ${message.data.message}`)
        }
        break
      case 'RESUME_PLAYBACK':
        if (message.data && message.data.boothId) {
          delete temperatureAlerts.value[message.data.boothId]
          ElMessage.success(`✅ 温度恢复正常: 展位 ${message.data.boothName} - ${message.data.message}`)
        }
        break
    }
  }

  const sendMessage = (message) => {
    if (!ws || ws.readyState !== WebSocket.OPEN) {
      messageQueue.push(message)
      return false
    }

    try {
      ws.send(JSON.stringify(message))
      return true
    } catch (error) {
      console.error('发送WebSocket消息失败:', error)
      messageQueue.push(message)
      return false
    }
  }

  const processMessageQueue = () => {
    if (isProcessingQueue || messageQueue.length === 0) {
      return
    }

    isProcessingQueue = true
    
    while (messageQueue.length > 0 && ws && ws.readyState === WebSocket.OPEN) {
      const message = messageQueue.shift()
      try {
        ws.send(JSON.stringify(message))
      } catch (error) {
        console.error('发送队列消息失败:', error)
        messageQueue.unshift(message)
        break
      }
    }

    isProcessingQueue = false
  }

  const fetchBooths = async () => {
    try {
      const response = await axios.get('/api/booths', { timeout: 5000 })
      if (response.data && Array.isArray(response.data)) {
        response.data.forEach(booth => {
          if (booth && booth.boothId) {
            booths.value[booth.boothId] = booth
          }
        })
      }
    } catch (error) {
      console.error('获取展位列表失败:', error)
    }
  }

  const fetchVideos = async () => {
    try {
      const response = await axios.get('/api/videos', { timeout: 5000 })
      if (response.data && Array.isArray(response.data)) {
        videos.value = response.data
      }
    } catch (error) {
      console.error('获取视频列表失败:', error)
    }
  }

  let lastSwitchTime = 0
  const SWITCH_THROTTLE_MS = 500

  const switchVideo = (boothId, video) => {
    const now = Date.now()
    if (now - lastSwitchTime < SWITCH_THROTTLE_MS) {
      ElMessage.warning('操作太频繁，请稍候再试')
      return false
    }
    lastSwitchTime = now

    if (!wsConnected.value) {
      ElMessage.error('服务器未连接，请稍候再试')
      return false
    }

    if (!boothId || !video || !video.id) {
      ElMessage.error('参数错误')
      return false
    }

    const success = sendMessage({
      type: 'SWITCH_VIDEO',
      boothId: boothId,
      timestamp: Date.now(),
      data: {
        boothId: boothId,
        videoId: video.id,
        videoName: video.name,
        videoUrl: video.url
      }
    })

    return success
  }

  const getBoothList = () => {
    return Object.values(booths.value)
  }

  const disconnect = () => {
    stopHeartbeat()
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
    if (ws) {
      ws.close()
      ws = null
    }
    wsConnected.value = false
    wsConnecting.value = false
  }

  const getBoothAlert = (boothId) => {
    return temperatureAlerts.value[boothId] || null
  }

  const isBoothInThermalProtection = (boothId) => {
    const alert = temperatureAlerts.value[boothId]
    return alert && alert.inThermalProtection
  }

  return {
    booths,
    videos,
    wsConnected,
    wsConnecting,
    temperatureAlerts,
    connectWebSocket,
    fetchBooths,
    fetchVideos,
    switchVideo,
    getBoothList,
    getBoothAlert,
    isBoothInThermalProtection,
    disconnect
  }
})

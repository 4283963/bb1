<template>
  <div class="app-container">
    <header class="app-header">
      <div class="header-left">
        <el-icon class="logo-icon"><Monitor /></el-icon>
        <h1 class="app-title">多展位智能同步投屏控制系统</h1>
      </div>
      <div class="header-right">
        <el-tag :type="wsConnected ? 'success' : 'danger'" effect="dark">
          <el-icon class="status-icon"><Connection /></el-icon>
          {{ wsConnected ? '服务已连接' : '服务未连接' }}
        </el-tag>
        <el-button type="primary" @click="showAddBoothDialog">
          <el-icon><Plus /></el-icon>
          添加模拟展位
        </el-button>
      </div>
    </header>

    <main class="app-main">
      <div class="booth-grid">
        <BoothCard
          v-for="booth in boothList"
          :key="booth.boothId"
          :booth="booth"
          :videos="videos"
          @switch-video="handleSwitchVideo"
        />
        <div v-if="boothList.length === 0" class="empty-state">
          <el-empty description="暂无展位数据，请启动客户端并连接">
            <el-button type="primary" @click="refreshData">刷新</el-button>
          </el-empty>
        </div>
      </div>
    </main>

    <el-dialog
      v-model="addBoothDialogVisible"
      title="添加模拟展位"
      width="400px"
    >
      <el-form :model="newBoothForm" label-width="80px">
        <el-form-item label="展位ID">
          <el-input v-model="newBoothForm.boothId" placeholder="例如: booth_001" />
        </el-form-item>
        <el-form-item label="展位名称">
          <el-input v-model="newBoothForm.boothName" placeholder="例如: 主展区展位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addBoothDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="addSimulatedBooth">添加</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, computed, ref } from 'vue'
import { useBoothStore } from './stores/booth'
import BoothCard from './components/BoothCard.vue'
import { Monitor, Connection, Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'

const boothStore = useBoothStore()

const wsConnected = computed(() => boothStore.wsConnected)
const boothList = computed(() => boothStore.getBoothList())
const videos = computed(() => boothStore.videos)

const addBoothDialogVisible = ref(false)
const newBoothForm = ref({
  boothId: '',
  boothName: ''
})

onMounted(() => {
  boothStore.connectWebSocket()
  boothStore.fetchBooths()
  boothStore.fetchVideos()
})

const handleSwitchVideo = (boothId, video) => {
  const success = boothStore.switchVideo(boothId, video)
  if (success) {
    ElMessage.success(`已向展位发送切换指令: ${video.name}`)
  }
}

const refreshData = () => {
  boothStore.fetchBooths()
}

const showAddBoothDialog = () => {
  newBoothForm.value = {
    boothId: `booth_${String(boothList.value.length + 1).padStart(3, '0')}`,
    boothName: `展位${boothList.value.length + 1}`
  }
  addBoothDialogVisible.value = true
}

const addSimulatedBooth = () => {
  if (!newBoothForm.value.boothId || !newBoothForm.value.boothName) {
    ElMessage.warning('请填写完整的展位信息')
    return
  }
  
  ElMessage.info(`请在客户端启动新的展位实例: go run cmd/main.go -booth-id ${newBoothForm.value.boothId} -booth-name "${newBoothForm.value.boothName}"`)
  addBoothDialogVisible.value = false
}
</script>

<style scoped>
.app-container {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.app-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 32px;
  background: rgba(0, 0, 0, 0.3);
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo-icon {
  font-size: 32px;
  color: #3b82f6;
}

.app-title {
  font-size: 22px;
  font-weight: 600;
  background: linear-gradient(90deg, #3b82f6, #8b5cf6);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.status-icon {
  margin-right: 4px;
}

.app-main {
  flex: 1;
  padding: 32px;
  overflow-y: auto;
}

.booth-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 24px;
}

.empty-state {
  grid-column: 1 / -1;
  padding: 60px 0;
}
</style>

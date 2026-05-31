# 多展位智能同步投屏与控制系统

## 项目简介

本系统是一套完整的多展位智能同步投屏与控制解决方案，包含三个核心模块：

- **Java 主控服务** - 基于 Spring Boot 的 WebSocket 服务，负责管理所有展位连接和消息转发
- **Go 客户端** - 部署在各展位大屏电脑上，负责视频播放控制和系统状态上报
- **前端控制后台** - Vue 3 管理界面，供讲解员实时监控和控制各个展位

## 系统架构

```
┌─────────────────┐
│  前端控制后台   │  Vue 3 + Element Plus
└────────┬────────┘
         │ WebSocket
         ▼
┌─────────────────┐
│  Java 主控服务  │  Spring Boot + WebSocket
└────────┬────────┘
         │ WebSocket
    ┌────┴────┐
    ▼         ▼
┌───────┐ ┌───────┐
│Go客户端│ │Go客户端│  ... 多个展位
└───────┘ └───────┘
```

## 功能特性

### 实时控制
- ✅ 讲解员点击即可远程切换任意展位播放的视频
- ✅ 支持批量控制和单个展位控制
- ✅ 指令秒级到达，实时响应

### 状态监控
- ✅ 实时显示每个展位当前播放的视频
- ✅ 视频播放进度实时更新（秒级）
- ✅ GPU 温度监控，支持温度预警
- ✅ CPU 使用率实时监控
- ✅ 展位在线/离线状态实时显示

### 系统可靠性
- ✅ WebSocket 长连接，自动重连机制
- ✅ 心跳检测，确保连接健康
- ✅ 消息确认机制，保证指令送达

## 快速开始

### 1. 启动 Java 主控服务

```bash
cd backend
mvn clean package
java -jar target/control-center-1.0.0.jar
```

服务将在 `http://localhost:8080` 启动

### 2. 启动前端控制后台

```bash
cd frontend
npm install
npm run dev
```

前端将在 `http://localhost:3000` 启动

### 3. 启动 Go 客户端（展位端）

```bash
cd client
go mod tidy
go run cmd/main.go -booth-id booth_001 -booth-name "主展区展位"
```

可以启动多个客户端模拟多个展位：

```bash
# 启动第二个展位
go run cmd/main.go -booth-id booth_002 -booth-name "产品A展位"
```

## API 接口

### REST API

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/booths` | 获取所有展位列表 |
| GET | `/api/booths/{boothId}` | 获取单个展位状态 |
| POST | `/api/booths/{boothId}/switch-video` | 切换展位视频 |
| GET | `/api/videos` | 获取视频列表 |

### WebSocket 接口

**前端连接地址：** `ws://localhost:8080/ws/frontend`

**客户端连接地址：** `ws://localhost:8080/ws/booth/{boothId}`

### 消息格式

```json
{
  "type": "SWITCH_VIDEO",
  "boothId": "booth_001",
  "timestamp": 1699999999999,
  "data": {
    "videoId": "video_001",
    "videoName": "产品介绍A",
    "videoUrl": "https://example.com/video.mp4"
  }
}
```

### 消息类型

| 类型 | 说明 | 发送方 |
|------|------|--------|
| `HEARTBEAT` | 心跳包 | 双向 |
| `REGISTER` | 注册展位 | 客户端 |
| `SWITCH_VIDEO` | 切换视频指令 | 前端 -> 服务端 -> 客户端 |
| `VIDEO_STATUS` | 视频播放状态 | 客户端 -> 服务端 -> 前端 |
| `BOOTH_STATUS` | 展位系统状态 | 客户端 -> 服务端 -> 前端 |
| `ACK` | 确认消息 | 双向 |
| `ERROR` | 错误消息 | 双向 |

## 目录结构

```
bb1/
├── backend/                    # Java 主控服务
│   ├── src/main/java/
│   │   └── com/exhibition/control/
│   │       ├── ControlCenterApplication.java    # 启动类
│   │       ├── config/WebSocketConfig.java      # WebSocket 配置
│   │       ├── controller/                      # REST API 控制器
│   │       ├── model/                           # 数据模型
│   │       ├── service/BoothManager.java        # 展位管理器
│   │       └── websocket/                       # WebSocket 处理器
│   └── pom.xml
├── client/                     # Go 客户端
│   ├── cmd/main.go             # 主程序入口
│   ├── internal/
│   │   ├── types/              # 类型定义
│   │   ├── monitor/            # 系统监控
│   │   ├── player/             # 视频播放器
│   │   └── websocket/          # WebSocket 客户端
│   └── go.mod
└── frontend/                   # 前端控制后台
    ├── src/
    │   ├── App.vue             # 主应用
    │   ├── main.js             # 入口文件
    │   ├── components/         # 组件
    │   ├── stores/             # Pinia 状态管理
    │   └── styles/             # 样式文件
    ├── package.json
    └── vite.config.js
```

## 配置说明

### Java 服务配置

修改 `backend/src/main/resources/application.yml`：

```yaml
server:
  port: 8080

exhibition:
  websocket:
    client-timeout: 300000      # 客户端超时时间（毫秒）
    heartbeat-interval: 30000    # 心跳间隔（毫秒）
```

### Go 客户端参数

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `-booth-id` | 展位唯一标识 | booth_001 |
| `-booth-name` | 展位显示名称 | 展位1 |
| `-server` | 服务端地址 | localhost:8080 |

### 前端配置

修改 `frontend/vite.config.js` 中的代理配置：

```javascript
proxy: {
  '/api': {
    target: 'http://your-server:8080',
    changeOrigin: true
  },
  '/ws': {
    target: 'ws://your-server:8080',
    ws: true
  }
}
```

## 技术栈

### 后端
- **框架**: Spring Boot 2.7.x
- **WebSocket**: Java WebSocket API (JSR 356)
- **JSON**: FastJSON
- **构建**: Maven

### 客户端
- **语言**: Go 1.19+
- **WebSocket**: gorilla/websocket
- **系统监控**: gopsutil
- **构建**: Go Modules

### 前端
- **框架**: Vue 3 (Composition API)
- **UI 组件**: Element Plus
- **状态管理**: Pinia
- **构建工具**: Vite
- **HTTP 客户端**: Axios

## 部署建议

### 生产环境部署

1. **Java 服务**
   - 使用 Docker 容器化部署
   - 配置 Nginx 反向代理
   - 启用 HTTPS

2. **Go 客户端**
   - 编译为对应平台的可执行文件
   - 配置为系统服务自动启动
   - 配置日志轮转

3. **前端**
   - 执行 `npm run build` 构建静态文件
   - 部署到 Nginx 或 CDN

## 扩展功能建议

1. **视频管理** - 增加视频上传、转码、管理功能
2. **用户权限** - 增加讲解员登录和权限控制
3. **操作日志** - 记录所有控制操作，支持审计
4. **定时任务** - 支持定时自动切换视频
5. **分组控制** - 支持按展位组批量控制
6. **投屏预览** - 支持实时预览展位屏幕画面
7. **告警通知** - GPU 温度过高、客户端离线时告警

## 许可证

MIT License

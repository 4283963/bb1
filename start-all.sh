#!/bin/bash

echo "========================================"
echo "  多展位智能投屏系统 - 一键启动脚本"
echo "========================================"

echo ""
echo "正在启动 Java 主控服务..."
cd backend
mvn clean package -DskipTests > /dev/null 2>&1 &
BACKEND_PID=$!
sleep 5

echo ""
echo "正在启动前端控制后台..."
cd ../frontend
npm install > /dev/null 2>&1 &
FRONTEND_PID=$!

echo ""
echo "========================================"
echo "  启动中，请稍候..."
echo "========================================"
echo ""
echo "Java 服务: http://localhost:8080"
echo "前端后台: http://localhost:3000"
echo ""
echo "启动 Go 客户端示例:"
echo "  cd client && go run cmd/main.go -booth-id booth_001 -booth-name '展位1'"
echo ""
echo "按 Ctrl+C 停止所有服务"

trap "kill $BACKEND_PID $FRONTEND_PID 2>/dev/null; exit" INT TERM

wait

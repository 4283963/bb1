package main

import (
	"flag"
	"log"
	"os"
	"os/signal"
	"syscall"

	"exhibition-client/internal/websocket"
)

func main() {
	boothId := flag.String("booth-id", "booth_001", "展位ID")
	boothName := flag.String("booth-name", "展位1", "展位名称")
	serverAddr := flag.String("server", "localhost:8080", "服务器地址")
	flag.Parse()

	log.Println("========================================")
	log.Println("  多展位智能投屏系统 - 客户端")
	log.Println("========================================")
	log.Printf("展位ID: %s", *boothId)
	log.Printf("展位名称: %s", *boothName)
	log.Printf("服务器: %s", *serverAddr)
	log.Println("========================================")

	client := websocket.NewClient(*boothId, *boothName, *serverAddr)

	if err := client.Connect(); err != nil {
		log.Fatalf("连接服务器失败: %v", err)
	}

	sigChan := make(chan os.Signal, 1)
	signal.Notify(sigChan, syscall.SIGINT, syscall.SIGTERM)

	<-sigChan
	log.Println("正在关闭客户端...")
	client.Close()
	log.Println("客户端已退出")
}

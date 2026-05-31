package monitor

import (
	"math/rand"
	"time"

	"github.com/shirou/gopsutil/v3/cpu"
)

type SystemStats struct {
	CPUUsage       float64
	GPUTemperature float64
	MemoryUsage    float64
}

func GetSystemStats() (*SystemStats, error) {
	cpuPercent, err := cpu.Percent(time.Second, false)
	if err != nil {
		return nil, err
	}

	stats := &SystemStats{
		CPUUsage:       cpuPercent[0],
		GPUTemperature: getGPUTemperature(),
	}

	return stats, nil
}

func getGPUTemperature() float64 {
	return 45.0 + rand.Float64()*20.0
}

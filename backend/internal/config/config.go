package config

import (
	"os"
	"strconv"
	"time"
)

// Config holds runtime configuration for the backend server.
type Config struct {
	Addr             string
	DBPath           string
	JWTSecret        string
	JWTExpiry        time.Duration
	ResetTokenTTL    time.Duration
	ExposeResetToken bool
}

// Load reads configuration from environment variables with safe local defaults.
func Load() Config {
	return Config{
		Addr:             getEnv("SERVER_ADDR", ":8080"),
		DBPath:           getEnv("DB_PATH", "medkit.db"),
		JWTSecret:        getEnv("JWT_SECRET", "dev-insecure-secret-change-me"),
		JWTExpiry:        getDurationEnv("JWT_EXPIRY", 24*time.Hour),
		ResetTokenTTL:    getDurationEnv("RESET_TOKEN_TTL", 15*time.Minute),
		ExposeResetToken: getBoolEnv("EXPOSE_RESET_TOKEN", true),
	}
}

func getEnv(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}

func getDurationEnv(key string, fallback time.Duration) time.Duration {
	if v := os.Getenv(key); v != "" {
		if d, err := time.ParseDuration(v); err == nil {
			return d
		}
	}
	return fallback
}

func getBoolEnv(key string, fallback bool) bool {
	if v := os.Getenv(key); v != "" {
		if b, err := strconv.ParseBool(v); err == nil {
			return b
		}
	}
	return fallback
}

package auth_test

import (
	"bytes"
	"context"
	"encoding/json"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"

	"my_medkit/internal/auth"
	"my_medkit/internal/database"
)

func setupTestServer(t *testing.T) *httptest.Server {
	t.Helper()

	db, err := database.Open(context.Background(), ":memory:")
	if err != nil {
		t.Fatalf("open db: %v", err)
	}
	t.Cleanup(func() { _ = db.Close() })

	repo := database.NewUserRepository(db)
	tokens := auth.NewTokenManager("test-secret-key", time.Hour)
	logger := slog.New(slog.NewTextHandler(io.Discard, nil))
	svc := auth.NewService(repo, tokens, 15*time.Minute, true, logger)
	handler := auth.NewHandler(svc, tokens)

	mux := http.NewServeMux()
	mux.HandleFunc("GET /health", func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
		_, _ = w.Write([]byte(`{"status":"ok"}`))
	})
	handler.RegisterRoutes(mux)

	srv := httptest.NewServer(mux)
	t.Cleanup(srv.Close)
	return srv
}

func doJSONRequest(t *testing.T, method, url string, body any, bearer string) (*http.Response, map[string]any) {
	t.Helper()

	var reader io.Reader
	if body != nil {
		raw, err := json.Marshal(body)
		if err != nil {
			t.Fatalf("marshal body: %v", err)
		}
		reader = bytes.NewReader(raw)
	}

	req, err := http.NewRequest(method, url, reader)
	if err != nil {
		t.Fatalf("new request: %v", err)
	}
	if body != nil {
		req.Header.Set("Content-Type", "application/json")
	}
	if bearer != "" {
		req.Header.Set("Authorization", "Bearer "+bearer)
	}

	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatalf("do request: %v", err)
	}
	defer resp.Body.Close()

	var parsed map[string]any
	if err := json.NewDecoder(resp.Body).Decode(&parsed); err != nil {
		t.Fatalf("decode response JSON (status %d): %v", resp.StatusCode, err)
	}
	return resp, parsed
}

func TestAuthLifecycle(t *testing.T) {
	srv := setupTestServer(t)

	// 1. Health check
	resp, body := doJSONRequest(t, http.MethodGet, srv.URL+"/health", nil, "")
	if resp.StatusCode != http.StatusOK || body["status"] != "ok" {
		t.Fatalf("unexpected health response: %d %v", resp.StatusCode, body)
	}

	// 2. Register validation errors
	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/register", map[string]string{
		"email":    "bad-email",
		"password": "password123",
	}, "")
	if resp.StatusCode != http.StatusBadRequest {
		t.Fatalf("expected 400 for invalid email, got %d", resp.StatusCode)
	}

	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/register", map[string]string{
		"email":    "user@example.com",
		"password": "short",
	}, "")
	if resp.StatusCode != http.StatusBadRequest {
		t.Fatalf("expected 400 for short password, got %d", resp.StatusCode)
	}

	// 3. Successful registration
	resp, body = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/register", map[string]string{
		"email":    "User@Example.com",
		"password": "StrongPassword123",
	}, "")
	if resp.StatusCode != http.StatusCreated {
		t.Fatalf("expected 201 on register, got %d: %v", resp.StatusCode, body)
	}
	token, _ := body["token"].(string)
	if token == "" {
		t.Fatalf("expected non-empty JWT token on register")
	}
	userObj, _ := body["user"].(map[string]any)
	if userObj["email"] != "user@example.com" {
		t.Fatalf("expected normalized email user@example.com, got %v", userObj["email"])
	}
	if _, leaked := userObj["password_hash"]; leaked {
		t.Fatalf("password_hash must not be serialized in JSON response")
	}

	// 4. Duplicate registration returns 409 Conflict
	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/register", map[string]string{
		"email":    "user@example.com",
		"password": "StrongPassword123",
	}, "")
	if resp.StatusCode != http.StatusConflict {
		t.Fatalf("expected 409 for duplicate email, got %d", resp.StatusCode)
	}

	// 5. Protected /api/auth/me endpoint
	resp, _ = doJSONRequest(t, http.MethodGet, srv.URL+"/api/auth/me", nil, "")
	if resp.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 without token, got %d", resp.StatusCode)
	}

	resp, _ = doJSONRequest(t, http.MethodGet, srv.URL+"/api/auth/me", nil, "invalid.jwt.token")
	if resp.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 with invalid token, got %d", resp.StatusCode)
	}

	resp, body = doJSONRequest(t, http.MethodGet, srv.URL+"/api/auth/me", nil, token)
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("expected 200 on /me with valid token, got %d: %v", resp.StatusCode, body)
	}
	meUser, _ := body["user"].(map[string]any)
	if meUser["email"] != "user@example.com" {
		t.Fatalf("unexpected /me user: %v", meUser)
	}

	// 6. Login with wrong password fails, correct password succeeds
	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/login", map[string]string{
		"email":    "user@example.com",
		"password": "WrongPassword",
	}, "")
	if resp.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 for wrong password, got %d", resp.StatusCode)
	}

	resp, body = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/login", map[string]string{
		"email":    "user@example.com",
		"password": "StrongPassword123",
	}, "")
	if resp.StatusCode != http.StatusOK || body["token"] == "" {
		t.Fatalf("expected 200 on login, got %d: %v", resp.StatusCode, body)
	}

	// 7. Forgot password for unknown user returns 200 without reset_token
	resp, body = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/forgot-password", map[string]string{
		"email": "nobody@example.com",
	}, "")
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("expected 200 for unknown email on forgot-password, got %d", resp.StatusCode)
	}
	if _, hasToken := body["reset_token"]; hasToken {
		t.Fatalf("must not issue reset_token for non-existent user")
	}

	// 8. Forgot password -> Reset password -> Login with new password
	resp, body = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/forgot-password", map[string]string{
		"email": "user@example.com",
	}, "")
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("expected 200 on forgot-password, got %d: %v", resp.StatusCode, body)
	}
	resetToken, _ := body["reset_token"].(string)
	if resetToken == "" {
		t.Fatalf("expected reset_token in dev mode")
	}

	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/reset-password", map[string]string{
		"token":        resetToken,
		"new_password": "NewStrongPassword456",
	}, "")
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("expected 200 on reset-password, got %d", resp.StatusCode)
	}

	// Old password must fail
	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/login", map[string]string{
		"email":    "user@example.com",
		"password": "StrongPassword123",
	}, "")
	if resp.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected old password to fail after reset, got %d", resp.StatusCode)
	}

	// New password must succeed
	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/login", map[string]string{
		"email":    "user@example.com",
		"password": "NewStrongPassword456",
	}, "")
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("expected new password to succeed after reset, got %d", resp.StatusCode)
	}

	// Reusing reset token must fail
	resp, _ = doJSONRequest(t, http.MethodPost, srv.URL+"/api/auth/reset-password", map[string]string{
		"token":        resetToken,
		"new_password": "AnotherPassword789",
	}, "")
	if resp.StatusCode != http.StatusBadRequest {
		t.Fatalf("expected 400 when reusing reset token, got %d", resp.StatusCode)
	}
}

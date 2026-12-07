package auth

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"net/mail"
	"strings"
	"time"

	"my_medkit/internal/database"
)

var (
	ErrInvalidEmail       = errors.New("invalid email address")
	ErrInvalidCredentials = errors.New("invalid email or password")
	ErrMissingResetToken  = errors.New("reset token is required")
)

// AuthResult contains the authenticated user and an issued access token.
type AuthResult struct {
	User  database.User `json:"user"`
	Token string        `json:"token"`
}

// Service implements registration, login, password recovery, and profile lookup.
type Service struct {
	repo             *database.UserRepository
	tokens           *TokenManager
	resetTokenTTL    time.Duration
	exposeResetToken bool
	logger           *slog.Logger
}

// NewService constructs an auth Service.
func NewService(
	repo *database.UserRepository,
	tokens *TokenManager,
	resetTokenTTL time.Duration,
	exposeResetToken bool,
	logger *slog.Logger,
) *Service {
	if logger == nil {
		logger = slog.Default()
	}
	return &Service{
		repo:             repo,
		tokens:           tokens,
		resetTokenTTL:    resetTokenTTL,
		exposeResetToken: exposeResetToken,
		logger:           logger,
	}
}

// Register creates a new user account and returns a signed JWT.
func (s *Service) Register(ctx context.Context, rawEmail, password string) (AuthResult, error) {
	email, err := normalizeEmail(rawEmail)
	if err != nil {
		return AuthResult{}, err
	}

	hash, err := HashPassword(password)
	if err != nil {
		return AuthResult{}, err
	}

	user, err := s.repo.CreateUser(ctx, email, hash)
	if err != nil {
		return AuthResult{}, err
	}

	token, err := s.tokens.Generate(user.ID, user.Email)
	if err != nil {
		return AuthResult{}, fmt.Errorf("generate jwt: %w", err)
	}

	return AuthResult{User: user, Token: token}, nil
}

// Login authenticates an existing user by email and password.
func (s *Service) Login(ctx context.Context, rawEmail, password string) (AuthResult, error) {
	email, err := normalizeEmail(rawEmail)
	if err != nil {
		return AuthResult{}, ErrInvalidCredentials
	}

	user, err := s.repo.GetUserByEmail(ctx, email)
	if err != nil {
		if errors.Is(err, database.ErrUserNotFound) {
			return AuthResult{}, ErrInvalidCredentials
		}
		return AuthResult{}, err
	}

	if !CheckPassword(user.PasswordHash, password) {
		return AuthResult{}, ErrInvalidCredentials
	}

	token, err := s.tokens.Generate(user.ID, user.Email)
	if err != nil {
		return AuthResult{}, fmt.Errorf("generate jwt: %w", err)
	}

	return AuthResult{User: user, Token: token}, nil
}

// RequestPasswordReset issues a single-use password reset token if the user exists.
// When ExposeResetToken is enabled (for local development/study), the raw token is returned.
func (s *Service) RequestPasswordReset(ctx context.Context, rawEmail string) (string, error) {
	email, err := normalizeEmail(rawEmail)
	if err != nil {
		return "", err
	}

	user, err := s.repo.GetUserByEmail(ctx, email)
	if err != nil {
		if errors.Is(err, database.ErrUserNotFound) {
			// Do not disclose whether the email is registered.
			return "", nil
		}
		return "", err
	}

	rawToken, tokenHash, err := GenerateResetToken()
	if err != nil {
		return "", err
	}

	expiresAt := time.Now().UTC().Add(s.resetTokenTTL)
	if err := s.repo.CreatePasswordResetToken(ctx, user.ID, tokenHash, expiresAt); err != nil {
		return "", err
	}

	if s.exposeResetToken {
		s.logger.Info("password reset token issued", "user_id", user.ID, "email", user.Email, "reset_token", rawToken)
		return rawToken, nil
	}

	s.logger.Info("password reset token issued", "user_id", user.ID, "email", user.Email)
	return "", nil
}

// ResetPassword verifies a reset token and updates the user's password.
func (s *Service) ResetPassword(ctx context.Context, token, newPassword string) error {
	trimmedToken := strings.TrimSpace(token)
	if trimmedToken == "" {
		return ErrMissingResetToken
	}

	hash, err := HashPassword(newPassword)
	if err != nil {
		return err
	}

	tokenHash := HashResetToken(trimmedToken)
	return s.repo.ResetPasswordWithToken(ctx, tokenHash, hash)
}

// GetProfile returns the user record for an authenticated user ID.
func (s *Service) GetProfile(ctx context.Context, userID int64) (database.User, error) {
	return s.repo.GetUserByID(ctx, userID)
}

func normalizeEmail(raw string) (string, error) {
	trimmed := strings.ToLower(strings.TrimSpace(raw))
	if trimmed == "" || len(trimmed) > 254 {
		return "", ErrInvalidEmail
	}
	parsed, err := mail.ParseAddress(trimmed)
	if err != nil || parsed.Address != trimmed || !strings.Contains(parsed.Address, "@") {
		return "", ErrInvalidEmail
	}
	return trimmed, nil
}

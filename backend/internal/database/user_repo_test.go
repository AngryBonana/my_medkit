package database

import (
	"context"
	"database/sql"
	"errors"
	"testing"
	"time"
)

func openTestDB(t *testing.T) *sql.DB {
	t.Helper()
	ctx := context.Background()
	db, err := Open(ctx, ":memory:")
	if err != nil {
		t.Fatalf("open test db: %v", err)
	}
	t.Cleanup(func() {
		_ = db.Close()
	})
	return db
}

func TestSchemaContainsExpectedTables(t *testing.T) {
	db := openTestDB(t)
	rows, err := db.Query(`SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name`)
	if err != nil {
		t.Fatalf("query sqlite_master: %v", err)
	}
	defer rows.Close()

	var tables []string
	for rows.Next() {
		var name string
		if err := rows.Scan(&name); err != nil {
			t.Fatalf("scan table name: %v", err)
		}
		tables = append(tables, name)
	}
	if err := rows.Err(); err != nil {
		t.Fatalf("iterate tables: %v", err)
	}

	want := []string{"medicines", "password_reset_tokens", "users"}
	if len(tables) != len(want) {
		t.Fatalf("got tables %v, want %v", tables, want)
	}
	for i := range want {
		if tables[i] != want[i] {
			t.Fatalf("got tables %v, want %v", tables, want)
		}
	}
}

func TestMigrateExistingUserDatabase(t *testing.T) {
	ctx := context.Background()
	path := t.TempDir() + "/existing.db"
	legacy, err := sql.Open("sqlite", path)
	if err != nil {
		t.Fatal(err)
	}
	defer legacy.Close()
	if _, err := legacy.ExecContext(ctx, schemaSQL); err != nil {
		t.Fatal(err)
	}
	if _, err := NewUserRepository(legacy).CreateUser(ctx, "existing@example.com", "hash"); err != nil {
		t.Fatal(err)
	}
	if err := legacy.Close(); err != nil {
		t.Fatal(err)
	}

	for i := 0; i < 2; i++ {
		upgraded, err := Open(ctx, path)
		if err != nil {
			t.Fatal(err)
		}
		defer upgraded.Close()
		user, err := NewUserRepository(upgraded).GetUserByEmail(ctx, "existing@example.com")
		if err != nil || user.PasswordHash != "hash" {
			t.Fatalf("existing user did not survive the upgrade: %v", err)
		}
		if _, err := NewMedicineRepository(upgraded).Changes(ctx, user.ID, 0, 10); err != nil {
			t.Fatal(err)
		}
		if err := upgraded.Close(); err != nil {
			t.Fatal(err)
		}
	}
}

func TestUserCRUD(t *testing.T) {
	ctx := context.Background()
	db := openTestDB(t)
	repo := NewUserRepository(db)

	created, err := repo.CreateUser(ctx, "alice@example.com", "hashed-pw")
	if err != nil {
		t.Fatalf("CreateUser failed: %v", err)
	}
	if created.ID == 0 || created.Email != "alice@example.com" {
		t.Fatalf("unexpected user: %+v", created)
	}

	// Duplicate email should fail with ErrEmailAlreadyExists.
	if _, err := repo.CreateUser(ctx, "alice@example.com", "other-hash"); !errors.Is(err, ErrEmailAlreadyExists) {
		t.Fatalf("expected ErrEmailAlreadyExists, got %v", err)
	}

	byEmail, err := repo.GetUserByEmail(ctx, "alice@example.com")
	if err != nil {
		t.Fatalf("GetUserByEmail failed: %v", err)
	}
	if byEmail.ID != created.ID || byEmail.PasswordHash != "hashed-pw" {
		t.Fatalf("unexpected user from GetUserByEmail: %+v", byEmail)
	}

	byID, err := repo.GetUserByID(ctx, created.ID)
	if err != nil {
		t.Fatalf("GetUserByID failed: %v", err)
	}
	if byID.Email != created.Email {
		t.Fatalf("unexpected user from GetUserByID: %+v", byID)
	}

	if _, err := repo.GetUserByEmail(ctx, "missing@example.com"); !errors.Is(err, ErrUserNotFound) {
		t.Fatalf("expected ErrUserNotFound, got %v", err)
	}
}

func TestPasswordResetTokens(t *testing.T) {
	ctx := context.Background()
	db := openTestDB(t)
	repo := NewUserRepository(db)

	user, err := repo.CreateUser(ctx, "bob@example.com", "old-hash")
	if err != nil {
		t.Fatalf("CreateUser failed: %v", err)
	}

	// Issue first token, then supersede with a second token.
	if err := repo.CreatePasswordResetToken(ctx, user.ID, "token-hash-1", time.Now().UTC().Add(15*time.Minute)); err != nil {
		t.Fatalf("CreatePasswordResetToken 1 failed: %v", err)
	}
	if err := repo.CreatePasswordResetToken(ctx, user.ID, "token-hash-2", time.Now().UTC().Add(15*time.Minute)); err != nil {
		t.Fatalf("CreatePasswordResetToken 2 failed: %v", err)
	}

	// Superseded token must fail.
	if err := repo.ResetPasswordWithToken(ctx, "token-hash-1", "new-hash"); !errors.Is(err, ErrResetTokenInvalid) {
		t.Fatalf("expected ErrResetTokenInvalid for superseded token, got %v", err)
	}

	// Active token must succeed.
	if err := repo.ResetPasswordWithToken(ctx, "token-hash-2", "new-hash"); err != nil {
		t.Fatalf("ResetPasswordWithToken failed: %v", err)
	}

	updated, err := repo.GetUserByID(ctx, user.ID)
	if err != nil {
		t.Fatalf("GetUserByID failed: %v", err)
	}
	if updated.PasswordHash != "new-hash" {
		t.Fatalf("expected password hash to be updated, got %q", updated.PasswordHash)
	}

	// Reusing the same token must fail.
	if err := repo.ResetPasswordWithToken(ctx, "token-hash-2", "another-hash"); !errors.Is(err, ErrResetTokenInvalid) {
		t.Fatalf("expected ErrResetTokenInvalid on reuse, got %v", err)
	}

	// Expired token must fail.
	if err := repo.CreatePasswordResetToken(ctx, user.ID, "expired-hash", time.Now().UTC().Add(-1*time.Minute)); err != nil {
		t.Fatalf("CreatePasswordResetToken expired failed: %v", err)
	}
	if err := repo.ResetPasswordWithToken(ctx, "expired-hash", "another-hash"); !errors.Is(err, ErrResetTokenInvalid) {
		t.Fatalf("expected ErrResetTokenInvalid for expired token, got %v", err)
	}
}

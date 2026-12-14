package database

import (
	"context"
	"database/sql"
	"errors"
)

type Medicine struct {
	ID              string `json:"id"`
	Name            string `json:"name"`
	ManufactureDate string `json:"manufacture_date"`
	ExpiryDate      string `json:"expiry_date"`
	Photo           []byte `json:"photo,omitempty"`
	Deleted         bool   `json:"deleted"`
	Revision        int64  `json:"revision"`
	MutationID      string `json:"mutation_id"`
}

type MedicineRepository struct {
	db *sql.DB
}

func NewMedicineRepository(db *sql.DB) *MedicineRepository {
	return &MedicineRepository{db: db}
}

const medicineColumns = "id, name, manufacture_date, expiry_date, photo, deleted, revision, mutation_id"

func scanMedicine(row interface{ Scan(...any) error }) (Medicine, error) {
	var m Medicine
	err := row.Scan(&m.ID, &m.Name, &m.ManufactureDate, &m.ExpiryDate, &m.Photo, &m.Deleted, &m.Revision, &m.MutationID)
	return m, err
}

func (r *MedicineRepository) Changes(ctx context.Context, userID, after int64, limit int) ([]Medicine, error) {
	rows, err := r.db.QueryContext(ctx, `SELECT `+medicineColumns+`
		FROM medicines WHERE user_id = ? AND revision > ? ORDER BY revision LIMIT ?`, userID, after, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	items := make([]Medicine, 0)
	for rows.Next() {
		item, err := scanMedicine(rows)
		if err != nil {
			return nil, err
		}
		items = append(items, item)
	}
	return items, rows.Err()
}

// Put applies one mutation or returns the current authoritative record on a conflict.
// Retrying a mutation whose response was lost returns its existing revision.
func (r *MedicineRepository) Put(ctx context.Context, userID, baseRevision int64, next Medicine) (Medicine, bool, error) {
	tx, err := r.db.BeginTx(ctx, nil)
	if err != nil {
		return Medicine{}, false, err
	}
	defer tx.Rollback()

	var exists int
	err = tx.QueryRowContext(ctx, "SELECT 1 FROM users WHERE id = ?", userID).Scan(&exists)
	if errors.Is(err, sql.ErrNoRows) {
		return Medicine{}, false, ErrUserNotFound
	}
	if err != nil {
		return Medicine{}, false, err
	}

	current, err := scanMedicine(tx.QueryRowContext(ctx, `SELECT `+medicineColumns+`
		FROM medicines WHERE user_id = ? AND id = ?`, userID, next.ID))
	if err != nil && !errors.Is(err, sql.ErrNoRows) {
		return Medicine{}, false, err
	}
	if current.MutationID == next.MutationID && current.Revision > 0 {
		return current, true, nil
	}
	if current.Revision != baseRevision {
		if current.Revision == 0 {
			current.ID = next.ID
			current.Deleted = true
		}
		return current, false, nil
	}

	if err := tx.QueryRowContext(ctx, `SELECT COALESCE(MAX(revision), 0) + 1
		FROM medicines WHERE user_id = ?`, userID).Scan(&next.Revision); err != nil {
		return Medicine{}, false, err
	}
	_, err = tx.ExecContext(ctx, `
		INSERT INTO medicines (user_id, `+medicineColumns+`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
		ON CONFLICT(user_id, id) DO UPDATE SET name = excluded.name,
			manufacture_date = excluded.manufacture_date, expiry_date = excluded.expiry_date,
			photo = excluded.photo, deleted = excluded.deleted, revision = excluded.revision,
			mutation_id = excluded.mutation_id`,
		userID, next.ID, next.Name, next.ManufactureDate, next.ExpiryDate, next.Photo, next.Deleted,
		next.Revision, next.MutationID)
	if err != nil {
		return Medicine{}, false, err
	}
	if err := tx.Commit(); err != nil {
		return Medicine{}, false, err
	}
	return next, true, nil
}

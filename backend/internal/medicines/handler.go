package medicines

import (
	"bytes"
	"encoding/json"
	"errors"
	"image/jpeg"
	"io"
	"net/http"
	"regexp"
	"strconv"
	"strings"
	"time"
	"unicode/utf8"

	"my_medkit/internal/auth"
	"my_medkit/internal/database"
)

const pageSize = 10
const maxPhotoBytes = 512 << 10

var uuid = regexp.MustCompile(`^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$`)

type Handler struct {
	repo *database.MedicineRepository
}

func RegisterRoutes(mux *http.ServeMux, repo *database.MedicineRepository, tokens *auth.TokenManager) {
	h := &Handler{repo: repo}
	requireAuth := auth.RequireAuth(tokens)
	mux.Handle("GET /api/medicines", requireAuth(http.HandlerFunc(h.changes)))
	mux.Handle("PUT /api/medicines/{id}", requireAuth(http.HandlerFunc(h.put)))
}

func (h *Handler) changes(w http.ResponseWriter, r *http.Request) {
	userID, _ := auth.UserIDFromContext(r.Context())
	after := int64(0)
	if raw := r.URL.Query().Get("after"); raw != "" {
		var err error
		after, err = strconv.ParseInt(raw, 10, 64)
		if err != nil || after < 0 {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid revision cursor"})
			return
		}
	}

	items, err := h.repo.Changes(r.Context(), userID, after, pageSize+1)
	if err != nil {
		writeJSON(w, http.StatusInternalServerError, map[string]string{"error": "internal server error"})
		return
	}
	hasMore := len(items) > pageSize
	if hasMore {
		items = items[:pageSize]
	}
	writeJSON(w, http.StatusOK, struct {
		Items   []database.Medicine `json:"items"`
		HasMore bool                `json:"has_more"`
	}{items, hasMore})
}

type mutationRequest struct {
	BaseRevision    int64  `json:"base_revision"`
	MutationID      string `json:"mutation_id"`
	Name            string `json:"name"`
	ManufactureDate string `json:"manufacture_date"`
	ExpiryDate      string `json:"expiry_date"`
	Photo           []byte `json:"photo"`
	Deleted         bool   `json:"deleted"`
}

func (h *Handler) put(w http.ResponseWriter, r *http.Request) {
	userID, _ := auth.UserIDFromContext(r.Context())
	id := r.PathValue("id")
	var req mutationRequest
	dec := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20))
	dec.DisallowUnknownFields()
	if err := dec.Decode(&req); err != nil || !errors.Is(dec.Decode(new(any)), io.EOF) ||
		!uuid.MatchString(id) || !uuid.MatchString(req.MutationID) || req.BaseRevision < 0 {
		writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid medicine mutation"})
		return
	}

	item := database.Medicine{ID: id, MutationID: req.MutationID, Deleted: req.Deleted}
	if !req.Deleted {
		name := strings.TrimSpace(req.Name)
		made, madeErr := time.Parse(time.DateOnly, req.ManufactureDate)
		expiry, expiryErr := time.Parse(time.DateOnly, req.ExpiryDate)
		if name == "" || utf8.RuneCountInString(name) > 200 || madeErr != nil || expiryErr != nil ||
			made.Year() < 1 || !expiry.After(made) || !validPhoto(req.Photo) {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid medicine details"})
			return
		}
		item.Name, item.ManufactureDate, item.ExpiryDate, item.Photo = name, req.ManufactureDate, req.ExpiryDate, req.Photo
	}

	saved, accepted, err := h.repo.Put(r.Context(), userID, req.BaseRevision, item)
	if errors.Is(err, database.ErrUserNotFound) {
		writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "user not found"})
		return
	}
	if err != nil {
		writeJSON(w, http.StatusInternalServerError, map[string]string{"error": "internal server error"})
		return
	}
	if !accepted {
		writeJSON(w, http.StatusConflict, saved)
		return
	}
	writeJSON(w, http.StatusOK, saved)
}

func validPhoto(photo []byte) bool {
	if len(photo) == 0 {
		return true
	}
	if len(photo) > maxPhotoBytes {
		return false
	}
	cfg, err := jpeg.DecodeConfig(bytes.NewReader(photo))
	return err == nil && cfg.Width > 0 && cfg.Width <= 1024 && cfg.Height > 0 && cfg.Height <= 1024
}

func writeJSON(w http.ResponseWriter, status int, payload any) {
	w.Header().Set("Content-Type", "application/json")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(payload)
}

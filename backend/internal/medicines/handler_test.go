package medicines

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"image"
	"image/jpeg"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"

	"my_medkit/internal/auth"
	"my_medkit/internal/database"
)

func TestMedicineSync(t *testing.T) {
	ctx := context.Background()
	db, err := database.Open(ctx, ":memory:")
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = db.Close() })

	mux := http.NewServeMux()
	tokens := auth.NewTokenManager("test-secret", time.Hour)
	auth.NewHandler(auth.NewService(database.NewUserRepository(db), tokens, time.Hour, false, nil), tokens).RegisterRoutes(mux)
	RegisterRoutes(mux, database.NewMedicineRepository(db), tokens)

	request := func(method, path, token string, body any, wantStatus int, output any) {
		t.Helper()
		var payload bytes.Buffer
		if body != nil {
			if err := json.NewEncoder(&payload).Encode(body); err != nil {
				t.Fatal(err)
			}
		}
		req := httptest.NewRequest(method, path, &payload)
		if token != "" {
			req.Header.Set("Authorization", "Bearer "+token)
		}
		res := httptest.NewRecorder()
		mux.ServeHTTP(res, req)
		if res.Code != wantStatus {
			t.Fatalf("%s %s returned %d, want %d: %s", method, path, res.Code, wantStatus, res.Body)
		}
		if output != nil {
			if err := json.NewDecoder(res.Body).Decode(output); err != nil {
				t.Fatal(err)
			}
		}
	}

	var alice, bob auth.AuthResult
	request("POST", "/api/auth/register", "", map[string]string{
		"email": "alice@example.com", "password": "testpassword",
	}, http.StatusCreated, &alice)
	request("POST", "/api/auth/register", "", map[string]string{
		"email": "bob@example.com", "password": "testpassword",
	}, http.StatusCreated, &bob)

	const collection = "/api/medicines"
	const itemPath = collection + "/047cc1ca-f201-4cf5-823d-028e5e3a32aa"
	var photo bytes.Buffer
	if err := jpeg.Encode(&photo, image.NewGray(image.Rect(0, 0, 4, 4)), nil); err != nil {
		t.Fatal(err)
	}
	create := mutationRequest{
		MutationID: "f5412f1e-c226-4e8d-a54b-e86b3f6091ab",
		Name:       "  Тест  ", ManufactureDate: "2025-03-01", ExpiryDate: "2026-03-01", Photo: photo.Bytes(),
	}
	request("GET", collection, "", nil, http.StatusUnauthorized, nil)
	request("PUT", itemPath, "", create, http.StatusUnauthorized, nil)

	var created, repeated database.Medicine
	request("PUT", itemPath, alice.Token, create, http.StatusOK, &created)
	request("PUT", itemPath, alice.Token, create, http.StatusOK, &repeated)
	if created.Revision != 1 || created.Name != "Тест" || repeated.Revision != created.Revision ||
		!bytes.Equal(created.Photo, photo.Bytes()) {
		t.Fatalf("unexpected create/retry records: %+v, %+v", created, repeated)
	}

	type page struct {
		Items   []database.Medicine `json:"items"`
		HasMore bool                `json:"has_more"`
	}
	var other page
	request("GET", collection, bob.Token, nil, http.StatusOK, &other)
	if len(other.Items) != 0 {
		t.Fatal("account received another account's medicines")
	}
	create.Name = "Список Боба"
	request("PUT", itemPath, bob.Token, create, http.StatusOK, nil)

	var stale, deleted database.Medicine
	remove := mutationRequest{MutationID: "0ce71d05-5326-4f15-a258-15bd004d7b4c", Deleted: true}
	request("PUT", itemPath, alice.Token, remove, http.StatusConflict, &stale)
	if stale.Revision != created.Revision || stale.Name != created.Name {
		t.Fatalf("conflict did not return Alice's current record: %+v", stale)
	}
	remove.BaseRevision = created.Revision
	request("PUT", itemPath, alice.Token, remove, http.StatusOK, &deleted)
	if !deleted.Deleted || deleted.Revision <= created.Revision || deleted.Photo != nil || deleted.Name != "" {
		t.Fatalf("unexpected tombstone: %+v", deleted)
	}

	var delta page
	request("GET", fmt.Sprintf("%s?after=%d", collection, created.Revision), alice.Token, nil, http.StatusOK, &delta)
	if len(delta.Items) != 1 || !delta.Items[0].Deleted {
		t.Fatalf("deletion missing from delta: %+v", delta)
	}
	var unchanged page
	request("GET", collection, bob.Token, nil, http.StatusOK, &unchanged)
	if len(unchanged.Items) != 1 || unchanged.Items[0].Name != "Список Боба" {
		t.Fatalf("other account was modified: %+v", unchanged)
	}

	create.Photo = []byte("not a JPEG")
	request("PUT", itemPath, bob.Token, create, http.StatusBadRequest, nil)
	create.Photo = nil
	for i := 1; i <= pageSize; i++ {
		id := fmt.Sprintf("/00000000-0000-0000-0000-%012d", i)
		request("PUT", collection+id, bob.Token, create, http.StatusOK, nil)
	}
	var first, second page
	request("GET", collection, bob.Token, nil, http.StatusOK, &first)
	if !first.HasMore || len(first.Items) != pageSize {
		t.Fatalf("unexpected first page: %d items, has_more=%t", len(first.Items), first.HasMore)
	}
	request("GET", fmt.Sprintf("%s?after=%d", collection, first.Items[pageSize-1].Revision), bob.Token,
		nil, http.StatusOK, &second)
	if second.HasMore || len(second.Items) != 1 || second.Items[0].Revision != pageSize+1 {
		t.Fatalf("unexpected second page: %+v", second)
	}
}

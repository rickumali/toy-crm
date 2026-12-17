def test_health(client):
    assert client.get("/health").json() == {"status": "ok"}
    assert client.get("/ready").status_code == 200


def test_contact_crud_and_filters(client):
    r = client.post("/companies", json={"name": "Acme", "domain": "acme.com"})
    assert r.status_code == 201
    assert r.headers["location"] == f"/companies/{r.json()['id']}"
    company_id = r.json()["id"]

    r = client.post("/contacts", json={
        "first_name": "Ada", "last_name": "Lovelace",
        "email": "ada@acme.com", "company_id": company_id,
    })
    assert r.status_code == 201
    contact_id = r.json()["id"]

    # duplicate email -> 409
    r = client.post("/contacts", json={"first_name": "A", "last_name": "B", "email": "ada@acme.com"})
    assert r.status_code == 409

    # invalid email -> 422
    assert client.post("/contacts", json={"first_name": "A", "last_name": "B", "email": "nope"}).status_code == 422

    # unknown company -> 422
    r = client.post("/contacts", json={"first_name": "A", "last_name": "B", "email": "x@y.com", "company_id": 999})
    assert r.status_code == 422

    page = client.get("/contacts", params={"company_id": company_id}).json()
    assert page["total"] == 1 and page["items"][0]["email"] == "ada@acme.com"
    assert client.get("/contacts", params={"q": "love"}).json()["total"] == 1

    r = client.patch(f"/contacts/{contact_id}", json={"phone": "555-0100"})
    assert r.status_code == 200 and r.json()["phone"] == "555-0100"

    assert client.delete(f"/contacts/{contact_id}").status_code == 204
    assert client.get(f"/contacts/{contact_id}").status_code == 404

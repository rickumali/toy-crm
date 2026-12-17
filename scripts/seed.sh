#!/usr/bin/env bash
# Seed sample data.
#   Local:   ./scripts/seed.sh
#   k3s:     CONTACTS=http://<ec2-ip> ACTIVITIES=http://<ec2-ip> ./scripts/seed.sh
set -euo pipefail
CONTACTS=${CONTACTS:-http://localhost:8000}
ACTIVITIES=${ACTIVITIES:-http://localhost:8080}
json() { curl -sS -f -H 'Content-Type: application/json' "$@"; }
id_of() { python3 -c 'import sys,json; print(json.load(sys.stdin)["id"])'; }

ACME=$(json -X POST "$CONTACTS/companies" -d '{"name":"Acme Corp","domain":"acme.com"}' | id_of)
GLOBEX=$(json -X POST "$CONTACTS/companies" -d '{"name":"Globex","domain":"globex.com"}' | id_of)

ADA=$(json -X POST "$CONTACTS/contacts" -d "{\"first_name\":\"Ada\",\"last_name\":\"Lovelace\",\"email\":\"ada@acme.com\",\"company_id\":$ACME}" | id_of)
ALAN=$(json -X POST "$CONTACTS/contacts" -d "{\"first_name\":\"Alan\",\"last_name\":\"Turing\",\"email\":\"alan@globex.com\",\"company_id\":$GLOBEX}" | id_of)

json -X POST "$ACTIVITIES/activities" -d "{\"contactId\":$ADA,\"type\":\"CALL\",\"body\":\"Intro call\",\"metadata\":{\"durationSec\":900}}" >/dev/null
json -X POST "$ACTIVITIES/activities" -d "{\"contactId\":$ADA,\"type\":\"NOTE\",\"body\":\"Interested in the enterprise plan\"}" >/dev/null
json -X POST "$ACTIVITIES/activities" -d "{\"contactId\":$ALAN,\"type\":\"EMAIL\",\"body\":\"Sent pricing\",\"metadata\":{\"subject\":\"Pricing\"}}" >/dev/null

echo "Seeded. Try:"
echo "  curl $CONTACTS/contacts"
echo "  curl '$ACTIVITIES/activities?contactId=$ADA'"

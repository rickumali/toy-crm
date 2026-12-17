# intent-coral: a toy CRM for backend, microservices, and Kubernetes practice

Two small services, each with its own database:

```
client ──► contacts-api   (Python 3.12 · FastAPI · SQLAlchemy) ──► PostgreSQL  (companies, contacts)
   │
   └────► activities-api  (Java 17 · Spring Boot 3)            ──► MongoDB     (activity log)
                 │
                 └── REST: GET contacts-api /contacts/{id}  (checks the contact exists before writing)
```

| Service | Port | Docs / health |
|---|---|---|
| contacts-api | 8000 | `/docs` (Swagger UI), `/health`, `/ready` |
| activities-api | 8080 | `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` |

### API summary
- `POST/GET /companies`, `GET/DELETE /companies/{id}`
- `POST/GET /contacts` (`?company_id=`, `?q=`, `?limit=&offset=`), `GET/PATCH/DELETE /contacts/{id}`
- `POST /activities`, `GET /activities?contactId=&page=&size=`, `GET/DELETE /activities/{id}`

Status codes: 201 + `Location` on create, 404 when not found, 409 on a duplicate email or company name, 422 (FastAPI) or 400 (Spring) on a bad body. activities-api returns **503** if contacts-api is down.

---

## 1. Run locally (Mac, no Docker)

Install the databases once (see `scripts/local-setup.md`):
```bash
brew tap mongodb/brew
brew install postgresql@16 mongodb-community
brew services start postgresql@16 && brew services start mongodb-community
createdb crm
```

contacts-api (terminal 1):
```bash
cd contacts-api
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
export DATABASE_URL="postgresql+psycopg://$USER@localhost:5432/crm"
uvicorn app.main:app --reload --port 8000
```

activities-api (terminal 2):
```bash
cd activities-api
mvn spring-boot:run          # defaults: mongodb://localhost:27017/crm, contacts at http://localhost:8000
```

Seed data and try it (terminal 3):
```bash
./scripts/seed.sh
curl localhost:8000/contacts
curl 'localhost:8080/activities?contactId=1'
curl -i -X POST localhost:8080/activities -H 'Content-Type: application/json' \
     -d '{"contactId":999,"type":"NOTE","body":"x"}'          # -> 404 (contact not found)
```
Stop contacts-api and repeat the POST to see the **503** failure mode.

Tests (neither needs a database):
```bash
cd contacts-api && pytest -q        # FastAPI TestClient against SQLite
cd activities-api && mvn test       # MockMvc with mocked repository and client
```

---

## 2. AWS EC2: Docker

Use an Ubuntu 24.04 **t3.medium** (4 GB) or larger. In the security group, open 22 and 80 (and 8000/8080 for the compose test).

```bash
# on the EC2 instance
sudo apt-get update && sudo apt-get install -y docker.io docker-compose-v2 git
sudo usermod -aG docker $USER && newgrp docker
git clone https://github.com/<you>/intent-coral.git && cd intent-coral

docker compose up --build -d
docker compose ps
CONTACTS=http://localhost:8000 ACTIVITIES=http://localhost:8080 ./scripts/seed.sh
docker compose logs -f activities-api
docker compose down          # add -v to also delete the DB volumes
```

Things to practice: `docker images` (compare image sizes: multi-stage Java vs. slim Python), `docker history contacts-api:0.1.0` (layer caching), `docker exec -it <pg-container> psql -U crm`.

---

## 3. AWS EC2: k3s

```bash
curl -sfL https://get.k3s.io | sh -
sudo chmod 644 /etc/rancher/k3s/k3s.yaml
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
kubectl get nodes
```

k3s uses **containerd**, not Docker, so build the images with Docker and import them:
```bash
docker build -t contacts-api:0.1.0 ./contacts-api
docker build -t activities-api:0.1.0 ./activities-api
docker save contacts-api:0.1.0 activities-api:0.1.0 | sudo k3s ctr images import -
sudo k3s ctr images ls | grep -E 'contacts|activities'
```
(The more realistic option is to push to a registry such as ECR or Docker Hub and change `image:` in the manifests to the registry path. For ECR, run `aws ecr get-login-password | docker login ...`, then `docker tag` and `docker push`.)

Deploy:
```bash
kubectl apply -k k8s/
kubectl -n crm get pods -w           # wait until everything is Running/Ready
kubectl -n crm get svc,ingress,pvc
```

The Traefik ingress (bundled with k3s) serves port 80 on the node:
```bash
CONTACTS=http://localhost ACTIVITIES=http://localhost ./scripts/seed.sh
curl http://<EC2-public-IP>/contacts
```
Swagger UI isn't routed through the ingress. Use a port-forward:
`kubectl -n crm port-forward svc/contacts-api 8000:8000`, then open `http://localhost:8000/docs` on the box, or SSH-tunnel to it.

Tear down: `kubectl delete -k k8s/`.

### Kubernetes exercises
```bash
kubectl -n crm scale deploy/contacts-api --replicas=3
kubectl -n crm delete pod -l app=contacts-api --wait=false   # watch the ReplicaSet self-heal
kubectl -n crm logs -l app=activities-api --tail=50 -f
kubectl -n crm describe pod <pod>                            # probes, events, OOMKilled?
kubectl -n crm exec -it postgres-0 -- psql -U crm -c '\d contacts'
kubectl -n crm exec -it mongo-0 -- mongosh crm --eval 'db.activities.getIndexes()'

# Rolling update and rollback (build a :0.2.0 image and import it first)
kubectl -n crm set image deploy/contacts-api contacts-api=contacts-api:0.2.0
kubectl -n crm rollout status deploy/contacts-api
kubectl -n crm rollout undo deploy/contacts-api

# Autoscaling (k3s includes metrics-server)
kubectl -n crm autoscale deploy/contacts-api --cpu-percent=60 --min=2 --max=5
kubectl top pods -n crm

# Failure drill: scale contacts-api to 0, then POST an activity -> 503
kubectl -n crm scale deploy/contacts-api --replicas=0
```

---

## Interview talking points

**API design.** Resource-oriented URLs, the right status codes, and a `Location` header. Pagination: limit/offset here, plus cursor/keyset as the scalable alternative. Request schemas are separate from storage models. OpenAPI comes free from FastAPI. Versioning (`/v1`) and idempotency keys for POST are natural next steps.

**Microservices and integration.** Each service owns its database, and no service reads another's tables. activities-api calls contacts-api synchronously with short timeouts and maps failures to 503. Next steps: retries with backoff and jitter, a circuit breaker (Resilience4j), or an event-driven design (e.g. `ContactDeleted` events on Kafka/SQS) so activities doesn't need contacts to be up. Cross-service consistency then becomes eventual, which is the saga/outbox discussion.

**SQL modeling (Postgres).** `companies 1─N contacts`, a foreign key with `ON DELETE SET NULL`, unique `email`, and indexes on `company_id` and `last_name` that match the filters. Run `EXPLAIN ANALYZE SELECT * FROM contacts WHERE company_id = 1;` to see the index used. Note that `ILIKE '%x%'` can't use a b-tree index (fixes: `pg_trgm` GIN index or full-text search). Tables come from `create_all`; production would use **Alembic** migrations. Connection pooling uses SQLAlchemy's pool with `pool_pre_ping`, and PgBouncer at scale.

**NoSQL modeling (MongoDB).** Activities are append-heavy, flexible (`metadata` map), and always read by contact, newest first. The compound index `{contactId: 1, createdAt: -1}` serves that query directly. Check with `db.activities.find({contactId: 1}).sort({createdAt: -1}).explain("executionStats")` (look for IXSCAN, not COLLSCAN). Embedding vs. referencing: activities are kept separate from contacts because they grow without bound (16 MB doc limit).

**Same data in Cassandra (query-first modeling):**
```sql
CREATE TABLE activities_by_contact (
  contact_id bigint,
  created_at timeuuid,
  type text, body text, metadata map<text,text>,
  PRIMARY KEY ((contact_id), created_at)
) WITH CLUSTERING ORDER BY (created_at DESC);
```
The partition key spreads load across nodes, and the clustering key gives newest-first reads within a partition. One table per query pattern, and denormalization is expected. Watch for hot or oversized partitions (bucket by month if needed). Consistency is tunable (`QUORUM`), and writes are cheap thanks to the LSM tree.

**Containers.** Multi-stage Java build (JDK/Maven only in the build stage, JRE at runtime). Dependency layers come before source for cache hits. Containers run as non-root. `-XX:MaxRAMPercentage` makes the JVM respect cgroup limits. Includes `.dockerignore`.

**Kubernetes.** Deployments for stateless APIs, StatefulSets + PVCs for databases (in production, prefer managed RDS/DocumentDB/Atlas). Services give stable DNS, the Ingress handles L7 routing, and config comes from ConfigMap/Secret. Probes: startup (slow JVM), liveness (process alive), and readiness (DB reachable, so the pod is pulled from the Service when it fails). Requests/limits drive scheduling, OOMKill, and CPU throttling. HPA scales on CPU.

**Cloud next steps.** ECR for images, EKS instead of k3s, RDS Postgres, Secrets Manager plus External Secrets, an ALB ingress controller, CI that builds, tests, and pushes images (GitHub Actions), and observability (Prometheus/Grafana, structured logs, OpenTelemetry tracing across the two services).

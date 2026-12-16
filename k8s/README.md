# Kubernetes deployment with automatic updates

`textadventure.yaml` runs the same three game containers as the root `compose.yaml` on a single-node [k3s](https://k3s.io) cluster, plus a fourth container with the documentation website:

| Component | Image | Kubernetes objects |
|---|---|---|
| database | `postgres:17-alpine` (pinned) | StatefulSet `database` with a 2 GiB persistent volume, Service `database:5432` |
| backend | `ghcr.io/5dhif-syp/textadventure/backend:latest` | Deployment `backend`, Service `backend:8080` (cluster-internal only) |
| frontend | `ghcr.io/5dhif-syp/textadventure/frontend:latest` | Deployment `frontend`, LoadBalancer Service `frontend` on port **8367** |
| docs | `ghcr.io/5dhif-syp/textadventure/docs:latest` | Deployment `docs`, LoadBalancer Service `docs` on port **8368** |

`compose.yaml` uses the image `ghcr.io/5dhif-syp/textadventure/database`, which is `postgres:17-alpine` with `POSTGRES_DB=textadventure`. The manifest uses `postgres:17-alpine` directly and sets `POSTGRES_DB` itself. That way, a push to `main` never restarts the database: CI rebuilds the database image on every push, and Keel would roll it out each time.

The frontend's nginx serves the React app and forwards `/api/` to `http://backend:8080`. The docs container is a static nginx site and talks to no other container. Only ports 8367 (game) and 8368 (documentation) are reachable from outside. The backend's actuator endpoints and the database stay inside the cluster.

`.github/workflows/release.yml` publishes new `backend` and `frontend` images on every push to `main`; `.github/workflows/docs.yml` then publishes the `docs` image with the same version. [Keel](https://keel.sh) polls the registry every minute. When the `:latest` digest of one of these images changes, it triggers a rolling update of that deployment: the new pod starts first, and the old pod is stopped only once the new one passes its readiness probe (`maxSurge: 1`, `maxUnavailable: 0`). The backend's readiness includes the database connection. The cluster pulls from GitHub, so the server does not need to be reachable from the internet.

Player data lives in the database volume. It survives pod restarts, image updates, reboots and `kubectl delete -f k8s/textadventure.yaml`. Flyway applies new migrations when a new backend starts and never resets data. The world files (`world.yaml`, `rooms.yaml`) are baked into the backend image (`APP_WORLD_CONTENT_PATH=/app/content`), so story changes arrive with the next backend build.

This setup provides separate frontend/backend/database containers with persistent storage, secrets outside the repository and automatic restarts. That covers `E15-01`, `E15-03`, `E15-04` and `E15-05` for a single server. It does not by itself make the game playable: see the root README for what the backend and frontend implement so far.

## Setup (Linux server or WSL2 Ubuntu with systemd)

```bash
# 1. k3s (Traefik is disabled so ports 80/443 stay free)
curl -sfL https://get.k3s.io | sh -s - --disable traefik
mkdir -p ~/.kube && sudo cp /etc/rancher/k3s/k3s.yaml ~/.kube/config && sudo chown $USER ~/.kube/config
echo 'export KUBECONFIG=$HOME/.kube/config' >> ~/.bashrc && source ~/.bashrc
kubectl get nodes                      # -> Ready

# 2. Helm and Keel
curl -fsSL https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3 | bash
helm repo add keel https://charts.keel.sh
helm upgrade --install keel keel/keel -n keel --create-namespace

# 3. Pull secret, needed while the ghcr packages are private.
#    Use a classic GitHub token with only read:packages. Paste it at the prompt
#    so it never appears in the shell history.
read -s GHCR_TOKEN
kubectl create secret docker-registry ghcr --docker-server=ghcr.io \
  --docker-username=<github-user> --docker-password="$GHCR_TOKEN"
unset GHCR_TOKEN

# 4. Database credentials. Choose a new password; do not reuse the one from example.env.
#    The password is only read on the database's first start (empty volume).
read -s DB_PASSWORD
kubectl create secret generic textadventure-db \
  --from-literal=username=textadventure --from-literal=password="$DB_PASSWORD"
unset DB_PASSWORD

# 5. Deploy
kubectl apply -f k8s/textadventure.yaml
kubectl rollout status statefulset/database
kubectl rollout status deploy/backend      # first start runs the Flyway migrations
kubectl rollout status deploy/frontend
kubectl rollout status deploy/docs
curl http://localhost:8367/api/hello
curl -I http://localhost:8368/
```

If the packages are made public, skip step 3 and remove `imagePullSecrets` from the manifest.

### Secret API key (optional)

The backend container receives `AI_API_KEY` from the cluster secret `textadventure-ai` (key `api-key`). The manifest only references the secret by name. The key itself is never committed, built into an image or passed to GitHub Actions. The reference is `optional`, so the backend also starts without the secret. The backend does not read `AI_API_KEY` yet; it is prepared for the future AI interpreter (`E14-02`, `E14-03`).

```bash
# 6. Create or replace the API key. The prompt hides the input; the key is passed on stdin,
#    so it appears neither in the shell history nor in the process list.
read -rsp "API key: " AI_KEY; echo
printf '%s' "$AI_KEY" | kubectl create secret generic textadventure-ai \
  --from-file=api-key=/dev/stdin --dry-run=client -o yaml | kubectl apply -f -
unset AI_KEY
kubectl rollout restart deploy/backend    # environment variables are read only at pod start
```

The same command replaces an existing key. Check that the secret exists without printing it: `kubectl get secret textadventure-ai`. Never log the key or return it to the frontend. k3s stores secrets base64-encoded, not encrypted, in its own database, so anyone with root on the server can read them; k3s offers `--secrets-encryption` if that is not acceptable.

For local Docker Compose runs, put the key into the ignored `.env` file, never into `.env.example`.

Configuration that `compose.yaml` takes from the environment is set directly in the backend's `env` section (`GAME_CLOCK_REAL_DAY_DURATION`, `GAME_CLOCK_START_DATE_TIME`, `GAME_CLOCK_SCALE_VERSION`). A changed day duration also needs a higher `GAME_CLOCK_SCALE_VERSION`; see the backend README.

### School sign-in (optional)

Set the `server`, `domain` and `base-dn` keys of the `textadventure-ldap` Secret
to the school's `LDAP_SERVER`, `LDAP_DOMAIN` and `BASE_DN` values. Restart the
backend deployment after updating them. For LDAPS, the pod needs access to the
directory and a JVM truststore that trusts its certificate. To use encrypted
Kerberos LDAP, also set the `kerberos-realm` key and use the directory server's
fully qualified DNS hostname for `server`. The pod needs KDC and LDAP network
access and the JVM must be able to locate the KDC. Plan the V8
upgrade with the backend/frontend rollout because it retires the old name-only
saves.
[LDAP setup and smoke test](../Backend/README.md#player-identity-and-sessions)

The frontend Service on port 8367 serves HTTP. When players open it through a
remote HTTP address, the browser blocks school sign-in before the LDAP request.
For shared access, configure the school's HTTPS proxy or an ingress controller
to forward the game hostname to the frontend, including `/api/`. Use a browser-
trusted certificate for that hostname. An in-cluster ingress routes to Service
`frontend` on port `8367`. The installation above disables Traefik, so an ingress
resource requires an active ingress controller.

To test from a workstation with access to the school cluster, run
`kubectl port-forward --address 127.0.0.1 svc/frontend 8367:8367` on that
workstation and open `http://localhost:8367` in its browser. The frontend permits
loopback for local testing.

## Smoke test

`smoke-test.sh` checks a running deployment from the repository root. It needs only `kubectl` and `curl`, and it writes nothing to the database:

```bash
bash k8s/smoke-test.sh              # cluster, Keel and HTTP checks
bash k8s/smoke-test.sh --rollout    # also restarts backend and frontend and checks for zero downtime
BASE_URL=http://<host>:8367 DOCS_URL=http://<host>:8368 bash k8s/smoke-test.sh
```

It verifies the following:
- the secret `textadventure-db` exists, the database is ready and its volume is bound
- backend, frontend and docs are rolled out, all pods are ready, and there are no image pull errors or crash loops
- Keel polls all three images without authentication errors
- backend health, readiness (including the database) and liveness are `UP`, checked from the frontend pod through the Service name `backend`
- the frontend page and its JS/CSS assets load, and unknown paths fall back to `index.html`
- `/api/hello` answers through nginx, `/api/sessions/current` without a token returns 401, and unknown API paths return 404
- actuator endpoints are not reachable through port 8367
- the documentation on port 8368 serves its start page, scripts, search index and a subpage, and unknown paths return 404

With `--rollout`, it restarts the backend, the frontend and then the docs. During each restart it sends a request every 200 ms and fails if any request does not return 200. That check is why both deployments have a 10-second `preStop` sleep. Without it, a few requests failed while the old pod was being removed from the service. The script exits non-zero if any check fails.

## Verify and operate

| Purpose | Command |
|---|---|
| Overview | `kubectl get pods,svc,pvc` |
| Watch an automatic update after a push to `main` | `kubectl get pods -w` |
| See what Keel is doing | `kubectl logs -n keel deploy/keel` |
| App logs | `kubectl logs deploy/backend`, `kubectl logs deploy/frontend`, `kubectl logs deploy/docs`, `kubectl logs statefulset/database` |
| Roll back to the previous version | `kubectl rollout undo deploy/backend` |
| Force a fresh pull of `:latest` | `kubectl rollout restart deploy/backend deploy/frontend deploy/docs` |
| Back up the database | `kubectl exec statefulset/database -- sh -c 'pg_dump -U "$POSTGRES_USER" textadventure' > backup.sql` |
| Open a database shell | `kubectl exec -it statefulset/database -- sh -c 'psql -U "$POSTGRES_USER" textadventure'` |

A rollback with `rollout undo` does not undo database migrations. Flyway refuses to start an older backend against a newer schema, so check the backend logs after a rollback.

Deleting the volume (`kubectl delete pvc data-database-0`) permanently deletes all player data.

## Notes for WSL2

- Inside WSL, `http://localhost:8367` works. From Windows, use the address under `EXTERNAL-IP` in `kubectl get svc frontend`. It can change after a WSL restart. Alternatively, run `kubectl port-forward svc/frontend 8367:8367`, or set `networkingMode=mirrored` in `%UserProfile%\.wslconfig`.
- To open the app in the Windows browser from a WSL shell, run `explorer.exe "http://$(kubectl get svc frontend -o jsonpath='{.status.loadBalancer.ingress[0].ip}'):8367"`.
- WSL starts bash as a login shell, which reads `~/.profile`, not `~/.bashrc`. If `kubectl` complains that it cannot read `/etc/rancher/k3s/k3s.yaml`, make sure `~/.profile` sources `~/.bashrc`, then open a new window.
- WSL shuts down when no WSL window is open, which also stops the app.

## Migrating from the former single-container setup

Earlier versions of this manifest ran one combined image as Deployment and Service `textadventure`. Remove them before applying the new manifest, because the old Service also uses port 8367:

```bash
kubectl delete deploy/textadventure svc/textadventure
```

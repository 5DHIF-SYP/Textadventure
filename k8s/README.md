# Kubernetes deployment with automatic updates

`textadventure.yaml` runs the combined release image `ghcr.io/5dhif-syp/textadventure:latest` (frontend and backend in one container, built by `.github/workflows/release.yml` on every push to `main`) on a single-node [k3s](https://k3s.io) cluster.

[Keel](https://keel.sh) polls the registry every minute. When the `:latest` digest changes, it triggers a rolling update: the new pod starts first, and the old pod is stopped only once the new one passes its readiness probe (`maxSurge: 1`, `maxUnavailable: 0`). The cluster pulls from GitHub, so the server does not need to be reachable from the internet.

This is a stopgap. It hosts the current single-container build only and does not satisfy the separate frontend/backend/database containers required by `E15-01`. There is no database yet.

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

# 3. Pull secret, needed while the ghcr package is private.
#    Use a classic GitHub token with only read:packages. Paste it at the prompt
#    so it never appears in the shell history.
read -s GHCR_TOKEN
kubectl create secret docker-registry ghcr --docker-server=ghcr.io \
  --docker-username=<github-user> --docker-password="$GHCR_TOKEN"
unset GHCR_TOKEN

# 4. Deploy
kubectl apply -f k8s/textadventure.yaml
kubectl rollout status deploy/textadventure
curl http://localhost:8367/api/hello
```

If the package is made public, skip step 3 and remove `imagePullSecrets` from the manifest.

## Smoke test

`smoke-test.sh` checks a running deployment from the repository root. It needs only `kubectl` and `curl`:

```bash
bash k8s/smoke-test.sh              # cluster, Keel and HTTP checks
bash k8s/smoke-test.sh --rollout    # also restarts the deployment and checks for zero downtime
BASE_URL=http://<host>:8367 bash k8s/smoke-test.sh
```

It verifies the following:
- the deployment is rolled out and all pods are ready
- there are no image pull errors
- Keel is polling the image without authentication errors
- the frontend page and its JS/CSS assets load
- `/api/hello` returns a message
- health, readiness and liveness are `UP`
- unknown API paths and `/actuator/env` return 404

With `--rollout`, it also sends a request every 200 ms during `kubectl rollout restart` and fails if any request does not return 200. That check is why the manifest has a 10-second `preStop` sleep. Without it, a few requests failed while the old pod was being removed from the service. The script exits non-zero if any check fails.

## Verify and operate

| Purpose | Command |
|---|---|
| Watch an automatic update after a push to `main` | `kubectl get pods -w` |
| See what Keel is doing | `kubectl logs -n keel deploy/keel` |
| App logs | `kubectl logs deploy/textadventure` |
| Roll back to the previous version | `kubectl rollout undo deploy/textadventure` |
| Force a fresh pull of `:latest` | `kubectl rollout restart deploy/textadventure` |

The service listens on port **8367**, the same port as `compose.yaml`.

## Notes for WSL2

- Inside WSL, `http://localhost:8367` works. From Windows, use the address under `EXTERNAL-IP` in `kubectl get svc textadventure`. It can change after a WSL restart. Alternatively, run `kubectl port-forward svc/textadventure 8367:8367`, or set `networkingMode=mirrored` in `%UserProfile%\.wslconfig`.
- To open the app in the Windows browser from a WSL shell, run `explorer.exe "http://$(kubectl get svc textadventure -o jsonpath='{.status.loadBalancer.ingress[0].ip}'):8367"`.
- WSL starts bash as a login shell, which reads `~/.profile`, not `~/.bashrc`. If `kubectl` complains that it cannot read `/etc/rancher/k3s/k3s.yaml`, make sure `~/.profile` sources `~/.bashrc`, then open a new window.
- WSL shuts down when no WSL window is open, which also stops the app.

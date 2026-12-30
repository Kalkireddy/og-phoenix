# What runs in the cluster

This is the GitOps half of **[OG Phoenix](../README.md)**, an EKS platform that is destroyed every night and
rebuilt from code. Start there for the architecture and the decisions behind it.

Argo CD keeps the cluster equal to this folder, which is a repo of its own in the working setup. Nobody runs `helm install` or
`kubectl apply`: a deployment is a commit, and a rollback is a `git revert`.

## How it's organised

| Folder | What's in it |
| --- | --- |
| `root/` | One Argo CD `Application` per file. The root app watches this folder and creates them all |
| `apps/og/` | One Helm chart for the web page, the API, the worker and everything around them |
| `platform/` | Cluster settings that need a tool installed first, such as the secret store |

## What gets installed, and in which order

After a rebuild the cluster is empty, so the order matters. Each wave waits until the one before it is healthy.

| Wave | Applications | Why now |
| --- | --- | --- |
| 0 | External Secrets, cert-manager, external-dns, metrics-server | The rest depends on them |
| 1 | Secret store, load balancer controller, Prometheus and Grafana | They need the types and certificates from wave 0 |
| 2 | The app | It needs its password, its load balancer and its metrics |

Inside the app there's an order too: settings and secrets, then the database migration, then the pods, then the Ingress and the HPA. If
the migration fails, the new version isn't deployed.

## How a new version gets here

CI in [Project-OG](../Project-OG/.github/workflows/ci.yml) builds and scans the images, then commits the new tag to
`apps/og/values-dev.yaml`. Argo CD deploys it. CI has a write key for this repo and no access to the cluster.

There are no secrets in here. An `ExternalSecret` holds only the name of a password in AWS Secrets Manager, never its value.

## Check a change before pushing

```bash
helm template og apps/og -f apps/og/values-dev.yaml | kubeconform -strict -summary -ignore-missing-schemas
```

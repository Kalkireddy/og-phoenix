# The platform and the app

This is the platform half of **[OG Phoenix](../README.md)**, an EKS platform that is destroyed every night and rebuilt from code. Start
there for the architecture, the measured times and the decisions behind it. What runs inside the cluster is in
**[Project-OG-gitops](../Project-OG-gitops)**.

| Folder | What's in it |
| --- | --- |
| [`.github/workflows/`](.github/workflows) | [`terraform.yml`](.github/workflows/terraform.yml) for the infrastructure, [`ci.yml`](.github/workflows/ci.yml) for the app |
| [`infra/bootstrap/`](infra/bootstrap) | The permanent part: Terraform state, DNS zone, certificate, ECR, CI roles |
| [`infra/modules/`](infra/modules) | `vpc`, `eks`, `rds`, `runner` and `pod-identity` |
| [`infra/envs/dev/`](infra/envs/dev) | The environment that is destroyed every night, 63 resources |
| [`infra/envs/dev-platform/`](infra/envs/dev-platform) | Argo CD and its root application, 3 resources. Its own state, because it needs a running cluster |
| [`app/`](app) | The sample order app: web page, API and worker |

## Check a change before pushing

```bash
terraform -chdir=infra/envs/dev init -backend=false
terraform -chdir=infra/envs/dev validate
```

The app's tests start their own Postgres and Redis, so Docker must be running:

```bash
cd app && ./mvnw -B clean verify
```

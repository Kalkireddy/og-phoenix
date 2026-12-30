<div align="center">

# 🔥 OG Phoenix

**An EKS platform that is destroyed every night and rebuilt from code.**

![Terraform](https://img.shields.io/badge/Terraform-844FBA?style=for-the-badge&logo=terraform&logoColor=white)
![Amazon EKS](https://img.shields.io/badge/Amazon_EKS-FF9900?style=for-the-badge&logo=kubernetes&logoColor=white)
![Argo CD](https://img.shields.io/badge/Argo_CD-EF7B4D?style=for-the-badge&logo=argo&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-2088FF?style=for-the-badge&logo=githubactions&logoColor=white)
![Helm](https://img.shields.io/badge/Helm-0F1689?style=for-the-badge&logo=helm&logoColor=white)
![Prometheus](https://img.shields.io/badge/Prometheus-E6522C?style=for-the-badge&logo=prometheus&logoColor=white)
![Grafana](https://img.shields.io/badge/Grafana-F46800?style=for-the-badge&logo=grafana&logoColor=white)

</div>

![Architecture of OG Phoenix](docs/OG-PHOENIX.png)

This cluster isn't kept alive. It's deleted every night, and one pipeline run brings everything back: network, Kubernetes, database,
GitOps, DNS, HTTPS and monitoring. If any of it existed only because I once clicked it by hand, the next rebuild would fail.

| | |
| --- | --- |
| **18m 57s** | to build everything, from the VPC to the running app, in one pipeline run |
| **9m 19s** | to remove it again, including the load balancer Kubernetes created |
| **66** | resources that Terraform creates in every rebuild |
| **9** | Argo CD applications, installed from Git in the right order |
| **0** | AWS keys stored in GitHub |

## Start here

| | |
| --- | --- |
| **[terraform.yml](Project-OG/.github/workflows/terraform.yml)** | The infrastructure pipeline: plan on a pull request, apply and destroy only from `main` |
| **[ci.yml](Project-OG/.github/workflows/ci.yml)** | The app pipeline: test, build, scan, push, then write the new tag to Git |
| **[infra/](Project-OG/infra)** | Terraform: the modules, the permanent part and the part that is deleted every night |
| **[root/](Project-OG-gitops/root)** | Everything Argo CD installs, one file per application |
| **[apps/og/](Project-OG-gitops/apps/og)** | The app's Helm chart, with its autoscaler, alert and dashboard |

> [!NOTE]
> This is a snapshot of two private working repos, without their history. The pipelines run there, not here. The AWS account ID and the
> database address are placeholders.

## Proof

All pictures are from one night, 30 to 31 December 2026. More of them are in [docs/screenshots.md](docs/screenshots.md).

### Build and destroy

One button starts the pipeline. `apply` builds the AWS part first, then installs Argo CD and waits until every application is healthy.

![GitHub Actions run of terraform.yml with the action apply: status Success, total duration 18 minutes 57 seconds](docs/screenshots/17-apply-green.png)

*The build: 11m 20s for AWS, 6m 24s for Argo CD and all applications.*

`destroy` runs in the opposite order: the applications first, then AWS.

![GitHub Actions run of terraform.yml with the action destroy: status Success, total duration 9 minutes 19 seconds](docs/screenshots/18-destroy-green.png)

*The destroy: 1m 19s to remove what runs in the cluster, 7m 18s for AWS.*

A leftover server or load balancer would keep costing money, so I check with a small script afterwards.

![Terminal output of the check script: ten resource types, all none, ending with SAFE TO STOP](docs/screenshots/21-nothing-left-running.png)

*After the destroy: no cluster, server, NAT gateway, load balancer, disk or database is left.*

### GitOps

Argo CD installs everything in the cluster from Git, including the monitoring and the app.

![Argo CD application overview with nine applications, all Healthy and Synced](docs/screenshots/01-argocd-apps.png)

*All 9 applications are healthy and match Git.*

One Helm chart describes the whole app.

![Argo CD resource tree of the application og: services, deployments, pods, autoscaler, migration job and ingress](docs/screenshots/02-argocd-app-tree.png)

*The app in Argo CD: the migration job has completed, all pods are running.*

### Deploy

A merge to `main` starts the app pipeline. It tests, builds, scans and pushes the images, then writes the new tag to the GitOps repo.
About 7.5 minutes from merge to customers (one run, timed by hand).

![GitHub Actions run of ci.yml for pull request 13: build and deploy are green, total duration 4 minutes 34 seconds](docs/screenshots/20-ci-green.png)

*The pipeline after a merge: 4m 34s for the build and the tag.*

![Commit by github-actions bot that replaces the image tag in values-dev.yaml](docs/screenshots/05-bot-commit.png)

*The deployment is one changed line in Git, committed by the pipeline. Argo CD does the rest.*

### Running app

The API saves an order and puts it in a queue. The worker processes it and sets it to `PAID`.

![The OG Orders web page at og.shivdevops.cloud with three orders in the status PAID](docs/screenshots/07-site-order-paid.png)

*Three orders on the live site, each paid at the first attempt.*

### Scaling

The API runs with 2 to 4 pods. The autoscaler adds pods when the CPU goes above 70% of what the pods request.

![Output of kubectl get hpa: CPU rises from 18 to 490 percent, replicas go from 2 to 4 and later back to 2](docs/screenshots/11-hpa-up-and-down.png)

*Under load the CPU reaches 490% and the API gets 4 pods. About 5 minutes after the load ends, it's back at 2.*

### Incident

The app has a built-in switch for faults. I used it to add a delay of 3 seconds, so order requests were slow. The alert `OgOrdersSlow`
fires when more than 5% of order requests have taken longer than 500 ms for 2 minutes.

![Prometheus alert page: OgOrdersSlow is firing with a value of 3.2 seconds](docs/screenshots/12-alert-firing.png)

*The alert is firing: 95% of the requests finish within 3.2 seconds, the limit is 0.5.*

The alert fired about 2.5 minutes after I added the delay.

![Alertmanager with the alert OgOrdersSlow, severity warning, started at 19:17:06 UTC](docs/screenshots/13-alertmanager.png)

*Alertmanager shows UTC: the alert started at 19:17:06 UTC, which is 00:47:06 in India.*

![Grafana dashboard: the response time rises to 3 seconds, stays there for about 12 minutes and falls back to almost zero](docs/screenshots/15-grafana-recovered.png)

*The whole incident in Grafana, in Indian time: order requests were slow from 00:45 until about 00:57. No server errors, and the memory stayed flat. The client errors after 00:56 came from a typo in my test script, not from the app.*

### Self-healing

I scaled the web page to 5 pods by hand. Git says 2, so Argo CD changed it back.

![Terminal output: og-web goes from 2 to 5 pods after kubectl scale, then back to 2](docs/screenshots/16-drift-corrected.png)

*From 2 to 5 pods and back to 2, all within the same minute.*

## What happens after a merge

1. **Merge** a pull request that changes the app.
2. **GitHub Actions** runs the tests, builds three ARM images and scans them with Trivy. A serious vulnerability with an available
   fix stops the run. Five Spring findings are accepted in .trivyignore, each with a reason and an expiry date.
3. The images go to **ECR**. Their tag is the commit ID, and tags can't be overwritten.
4. CI commits the new tag to the **GitOps repo**. It has no access to the cluster.
5. **Argo CD** sees the commit, runs the database migration, then replaces the pods.

Git always shows which version is running, and a rollback is a `git revert`.

## What one `apply` does

1. Terraform builds the VPC, EKS, RDS and one IAM role for each cluster tool that needs AWS.
2. A temporary **CodeBuild runner** starts inside the VPC, because GitHub's own runners can't reach the cluster API. It installs
   Argo CD.
3. Argo CD installs the rest from Git, in waves: secrets and certificates first, then the load balancer controller and
   monitoring, then the app.
4. The run turns green only when every application is `Synced` and `Healthy`.

`destroy` goes the other way: the app first, then it waits until the load balancer and the DNS record are gone, then Argo CD, then the
network. Kubernetes created that load balancer, so Terraform doesn't know about it. Left behind, it would block the VPC from being
deleted and keep costing money.

## Decisions, and why

| Decision | Why |
| --- | --- |
| Two Terraform lifecycles: `bootstrap` stays, `dev` is deleted | Images, DNS zone, certificate and state survive the night. Everything expensive doesn't |
| Two repos, one for the platform and app, one for the cluster | CI's write key can change what is deployed, but not the infrastructure |
| Argo CD pulls, CI never pushes to the cluster | The app pipeline needs no credentials for the cluster |
| The Deployment leaves out `replicas` where an autoscaler is used | Otherwise Argo CD and the autoscaler would keep overwriting each other |
| Liveness checks never touch the database | A short database problem should pause traffic, not restart every pod |
| Alert on slow orders, not on CPU | It fires when customers notice something: more than 5% of order requests over 500 ms |

## Security

- **No stored AWS keys.** GitHub logs in with OIDC. Pull requests get a read-only role, and only `main` can apply. In AWS, the app
  pipeline can only push images.
- **Passwords never reach Git or Terraform state.** They're generated during the apply with ephemeral values and write-only
  arguments, kept in Secrets Manager, and copied into the cluster by External Secrets.
- **One IAM role per tool** through EKS Pod Identity, limited to what that tool needs. external-dns can change exactly one DNS zone.
- **Locked-down app pods:** non-root, read-only file system, no Linux capabilities. The namespace enforces the Kubernetes 'restricted'
  level, so a pod that runs as root or keeps extra capabilities is refused.
- **Pinned supply chain:** GitHub Actions by commit SHA, base images by digest.

## The bug I learned most from

Argo CD couldn't create the Ingress: `x509: certificate signed by unknown authority`.

The error named a webhook, so I compared the certificate authority in the controller's Secret with the one in its webhook. They were
different. The controller's Helm chart generates a new certificate every time it's rendered, and a partial sync had replaced only
half of the pair.

One full sync repaired it. For a permanent fix I moved the certificate to cert-manager, then rendered the chart twice to prove it.
Before, the output was different every time. Now it's identical, and the next rebuild was green without any repair.

## What is dev-sized, and what production would change

This is one dev environment, built to production standards in a small size. I haven't run it in production.

| Here | In production |
| --- | --- |
| One NAT gateway | One per zone |
| Single-zone database, deleted without a snapshot | Multi-AZ, deletion protection, tested backups |
| Redis in a pod, without a disk | ElastiCache, or a volume |
| Metrics are lost on every rebuild | A volume, or managed Prometheus |
| The apply role is an AWS admin | Limited to what the project needs |
| CI commits the new tag straight to `main` | A pull request that a second person approves |
| One AWS account | Separate accounts for tools, dev and production |

## Repository layout

```
Project-OG/                    the platform and the app
  .github/workflows/           ci.yml for the app, terraform.yml for the infrastructure
  infra/bootstrap/             permanent: state, DNS zone, certificate, ECR, CI roles
  infra/modules/               vpc, eks, rds, runner, pod-identity
  infra/envs/dev/              destroyed every night
  infra/envs/dev-platform/     Argo CD and the root application
  app/                         sample order app: web page, API, worker

Project-OG-gitops/             what runs in the cluster
  root/                        one Argo CD application per file
  apps/og/                     the app's Helm chart
  platform/                    settings that need a tool installed first

docs/                          diagram and screenshots
```

## About the app

OG Orders is a small order service in Java and Spring Boot, with a web page, an API, a queue and a worker. It's a sample, written with
an AI assistant, so the platform has something real to run. The platform is the project.

The site, `https://og.shivdevops.cloud`, is online only while the environment is up. If it doesn't open, the phoenix is asleep.

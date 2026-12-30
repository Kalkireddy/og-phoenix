# More screenshots

These are the pictures that aren't in the [main README](../README.md), in the same order of topics. All of them are from the night of
30 to 31 December 2026.

In the Grafana pictures, the axis of "Failed requests" goes up to 10000%, because the panel had no maximum. The dashboard in this repo now
stops at 100%.

## Build and destroy

![AWS resource map of the VPC og-dev with four subnets, four route tables and three network connections](screenshots/22-aws-vpc-map.png)

*The network: public and private subnets in two zones, one NAT gateway and an S3 endpoint.*

![Pull request 11 with five checks: plan and GitGuardian passed, the other three were skipped](screenshots/19-pr-checks.png)

*A pull request only runs the plan. The jobs that change something are skipped.*

## GitOps

![Terminal output of kubectl: nine applications Synced and Healthy, three nodes Ready, autoscaler at 15 percent](screenshots/03-kubectl-healthy.png)

*The same state in the terminal: 9 healthy applications, 3 ready nodes, 1 autoscaler.*

## Deploy

![List of 13 merged pull requests in the platform repo](screenshots/24-merged-pull-requests.png)

*The 13 pull requests of the platform repo.*

![The web page with a Chaos card that shows an error 404](screenshots/04-deploy-before.png)

*Before pull request 13: the page shows the fault switches, although they aren't reachable from the internet.*

![The same web page without the Chaos card](screenshots/06-deploy-after.png)

*After it: the card is hidden.*

## Running app

![AWS resource map of the load balancer: two listeners, four rules, two target groups and four healthy targets](screenshots/23-aws-load-balancer-map.png)

*The load balancer: `/orders` goes to the API, everything else to the web page. All 4 pods are healthy.*

![Prometheus target page: both og-api pods are up](screenshots/09-prometheus-targets-api.png)

*Prometheus collects metrics from both API pods.*

![Prometheus target page: the og-worker pod is up](screenshots/10-prometheus-targets-worker.png)

*And from the worker.*

![Grafana dashboard with about 30 orders per minute and a response time below 500 milliseconds](screenshots/08-grafana-normal.png)

*The dashboard under steady test traffic: about 30 orders per minute, created and paid at the same rate.*

## Incident

![Grafana dashboard: p95 and p50 jump to 3 seconds, failed requests stay at zero](screenshots/14-grafana-slow.png)

*During the fault: order requests were slow, but none failed with a server error.*

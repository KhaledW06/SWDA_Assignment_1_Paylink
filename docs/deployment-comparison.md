# Deployment comparison (one page)

PayLink runs as six containers: API, SQL Server, RabbitMQ, mock billers, mock SMS, and a one-shot
database init job. We compare our local deployment with two cloud options for the same stack.
Prices are list-price estimates for a small production-like setup (2 vCPU / 8 GB for the app
side), rounded, and only meant to show the order of magnitude.

| | **A. Local: docker compose (what we run)** | **B. Cloud VM running the same compose file** | **C. Managed containers + managed services** |
|---|---|---|---|
| Example | Team laptop or self-hosted CI runner | One VM (e.g. Azure B2ms / AWS t3.large) | Azure Container Apps or AWS ECS Fargate + Azure SQL / RDS SQL Server + managed RabbitMQ (Amazon MQ) or a hosted broker |
| What we change | Nothing | Install Docker on the VM, copy `.env`, open port 443 | Push images to a registry, one service per container, connection strings for the managed DB and broker |
| Monthly cost (est.) | ~0 (hardware we already have) | ~60–80 USD (VM + disk + backups) | ~250–450 USD (DB is most of it; SQL Server licences cost more than Postgres) |
| Scaling | None: one machine; load test limited by the laptop | Vertical only (bigger VM, restart = downtime); horizontal needs a load balancer and more VMs by hand | Horizontal autoscaling of the API on CPU/requests; DB scales by tier; broker managed |
| Availability | Laptop off = system off; no backups | Single VM = single point of failure; we patch the OS and Docker ourselves | Multi-zone options, automatic DB backups and point-in-time restore, health-based restarts |
| Deploy / rollback | `docker compose up`; rollback = previous image tag (`scripts/rollback.sh`) | Same scripts over SSH or a self-hosted runner on the VM | Revisions / task definitions: traffic shifted back to the previous revision in one step |
| Security | Fine for development; secrets in a local `.env` | We own firewall, TLS, OS updates; secrets on the VM disk | Managed identities, key vault / secrets manager, private networking between services |
| Main risk | Not reachable by real users; "works on my machine" differences | Forgotten patches, disk full, no failover | Cost surprises, vendor lock-in, more moving parts to configure correctly |

## Recommendation

- **Phase 2 (this course):** A. It satisfies the brief (everything starts with one command, the
  pipeline deploys and health-checks it) at no cost, and it is what the demo uses.
- **A first pilot with real users:** B. Same compose file and scripts, so almost no new work, at a
  small fixed cost, with the single point of failure accepted and documented.
- **Production at PayLink's scale (millions of payments a month):** C. Money data needs managed
  backups and failover; the API is stateless enough to autoscale once the in-memory parts
  (wallet, payments, retries, ADR 0001) move to the database, which is the precondition for C.

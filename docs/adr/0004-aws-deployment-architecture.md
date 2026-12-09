# 0004: CloudFront + ALB + ECS Fargate + RDS, without a NAT gateway

**Status:** Accepted

## Context
The system needs a public HTTPS URL for a demo, managed infrastructure (no servers to patch), secure defaults, and a monthly cost a single developer can afford. Everything must be reproducible from code.

## Decision
- **Terraform** defines everything (`infra/terraform`).
- **CloudFront** is the single HTTPS entry point. It serves the React build from a private S3 bucket (Origin Access Control) and forwards `/api/*` to the ALB with caching disabled. Because the browser sees one origin, no CORS is needed in production.
- **The ALB accepts traffic only from CloudFront:** the security group uses the AWS-managed CloudFront origin-facing prefix list, and a listener rule requires a secret `X-Origin-Verify` header that only our distribution adds.
- **ECS Fargate** runs the API and the monitor as containers, with no EC2 instances to manage. Deployments are rolling, with the circuit breaker's automatic rollback.
- **RDS PostgreSQL** sits in private subnets with no route to the internet.
- **No NAT gateway.** Tasks run in public subnets with public IPs so they can reach ECR, Secrets Manager and CloudWatch. Their security groups accept inbound traffic only from the ALB (and the API also from the monitor).
- **GitHub Actions deploys through OIDC** with a role limited to the two repositories' `main` branches. No AWS keys are stored in GitHub.

## Consequences
- **Cost:** skipping the NAT gateway saves about $32/month per AZ, which is roughly half the cost of this stack.
- **Trade-off:** tasks have public IPs. Their security groups block all unsolicited inbound traffic, but a stricter setup (often required by compliance) is private subnets with a NAT gateway or VPC endpoints for ECR, S3, Secrets Manager and CloudWatch Logs. That's a contained change to `network.tf` and the service `network_configuration`.
- **Trade-off:** single-AZ RDS and one API task. Production would use Multi-AZ RDS and at least two tasks across AZs.
- **TLS terminates at CloudFront.** For end-to-end TLS, add an ACM certificate to the ALB and switch the origin to HTTPS.

## Alternatives considered
- **Elastic Beanstalk / App Runner:** simpler, but they hide the networking and IAM design this project is meant to show.
- **EKS:** far more operational overhead than two services justify.
- **Lambda + API Gateway:** a poor fit for a Spring Boot app with a connection pool (cold starts, RDS connection limits).

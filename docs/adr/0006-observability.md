# 0006: Metrics in Prometheus, logs in the incident monitor

**Status:** Accepted

## Context
Production support needs to answer two questions fast: *is something wrong?* and *what exactly happened?* Metrics answer the first cheaply; logs answer the second.

## Decision
- **Metrics:** Spring Boot Actuator + Micrometer expose `/actuator/prometheus`:
  - HTTP request counts and latency histograms (for p95), JVM, HikariCP connection pool and CPU metrics.
  - Business metrics: `claims_submitted_total{type}`, `claims_status_transitions_total{from,to}`, `claims_documents_uploaded_total`, `auth_login_total{result}`.
- **Dashboards and alerts:** Prometheus scrapes the API and the monitor. Grafana loads a provisioned "Claims Platform Overview" dashboard (golden signals, business KPIs, resources, incidents). Alert rules live in `observability/prometheus/alerts.yml` and are validated by `promtool` in CI.
- **Logs:** a stable `key=value` access-log and error-log format (`requestId`, `status`, `durationMs`, `errorCode`, ...) is treated as a contract with the incident monitor, which turns log patterns into prioritized incidents with evidence, runbooks and MTTR tracking.
- **Correlation:** each response carries `X-Request-Id`, which matches its log line.

## Consequences
- **Good:** the two systems catch failures independently. Prometheus alerts on metric thresholds, while the monitor explains them with log evidence and tracks the human response.
- **Trade-off:** the log format can't change freely. Changes must be coordinated with the monitor's parser tests.
- **Next steps:** distributed tracing (OpenTelemetry) once there's more than one service in the request path, and Alertmanager routing to Slack/PagerDuty.

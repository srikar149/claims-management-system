# Secrets are injected into containers by ECS at start-up (never baked into images or task env vars).

resource "random_password" "jwt" {
  length  = 64
  special = false
}

resource "aws_secretsmanager_secret" "db_password" {
  name                    = "${local.name}/db-password"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "db_password" {
  secret_id     = aws_secretsmanager_secret.db_password.id
  secret_string = random_password.db.result
}

resource "aws_secretsmanager_secret" "jwt" {
  name                    = "${local.name}/jwt-secret"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "jwt" {
  secret_id     = aws_secretsmanager_secret.jwt.id
  secret_string = random_password.jwt.result
}

resource "aws_secretsmanager_secret" "monitor_db_url" {
  count                   = var.enable_monitor ? 1 : 0
  name                    = "${local.name}/monitor-database-url"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "monitor_db_url" {
  count         = var.enable_monitor ? 1 : 0
  secret_id     = aws_secretsmanager_secret.monitor_db_url[0].id
  secret_string = "postgresql+psycopg://${aws_db_instance.main.username}:${random_password.db.result}@${aws_db_instance.main.address}:${aws_db_instance.main.port}/${aws_db_instance.main.db_name}"
}

resource "aws_secretsmanager_secret" "slack" {
  # nonsensitive(): only the yes/no decision is used for count, never the webhook value itself.
  count                   = var.enable_monitor && nonsensitive(var.slack_webhook_url != "") ? 1 : 0
  name                    = "${local.name}/slack-webhook"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "slack" {
  count         = length(aws_secretsmanager_secret.slack)
  secret_id     = aws_secretsmanager_secret.slack[0].id
  secret_string = var.slack_webhook_url
}

locals {
  secret_arns = compact(concat(
    [aws_secretsmanager_secret.db_password.arn, aws_secretsmanager_secret.jwt.arn],
    aws_secretsmanager_secret.monitor_db_url[*].arn,
    aws_secretsmanager_secret.slack[*].arn,
  ))
}

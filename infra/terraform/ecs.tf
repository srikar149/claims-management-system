resource "aws_ecs_cluster" "main" {
  name = local.name

  setting {
    name  = "containerInsights"
    value = "disabled" # enable for per-task CPU/memory dashboards (extra CloudWatch cost)
  }
}

resource "aws_cloudwatch_log_group" "api" {
  name              = local.api_log_group
  retention_in_days = var.log_retention_days
}

resource "aws_cloudwatch_log_group" "monitor" {
  count             = var.enable_monitor ? 1 : 0
  name              = local.monitor_log_group
  retention_in_days = var.log_retention_days
}

# Private DNS so the monitor reaches the API inside the VPC at api.<project>.internal:8080
resource "aws_service_discovery_private_dns_namespace" "internal" {
  name = "${var.project}.internal"
  vpc  = aws_vpc.main.id
}

resource "aws_service_discovery_service" "api" {
  name = "api"

  dns_config {
    namespace_id   = aws_service_discovery_private_dns_namespace.internal.id
    routing_policy = "MULTIVALUE"
    dns_records {
      type = "A"
      ttl  = 10
    }
  }

  health_check_custom_config {
    failure_threshold = 1
  }
}

# ---------------------------------------------------------------- IAM

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

# Execution role: used by ECS itself to pull images, write logs and read secrets at start-up.
resource "aws_iam_role" "execution" {
  name               = "${local.name}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_iam_role_policy" "execution_secrets" {
  name   = "read-app-secrets"
  role   = aws_iam_role.execution.id
  policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["secretsmanager:GetSecretValue"]
      Resource = local.secret_arns
    }]
  })
}

# Task role for the API: least privilege on the documents bucket only.
resource "aws_iam_role" "api_task" {
  name               = "${local.name}-api-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy" "api_documents" {
  name   = "claim-documents"
  role   = aws_iam_role.api_task.id
  policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"]
      Resource = "${aws_s3_bucket.documents.arn}/claims/*"
    }]
  })
}

# Task role for the monitor: read the API's log group only.
resource "aws_iam_role" "monitor_task" {
  count              = var.enable_monitor ? 1 : 0
  name               = "${local.name}-monitor-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy" "monitor_logs" {
  count  = var.enable_monitor ? 1 : 0
  name   = "read-api-logs"
  role   = aws_iam_role.monitor_task[0].id
  policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["logs:FilterLogEvents"]
      Resource = "${aws_cloudwatch_log_group.api.arn}:*"
    }]
  })
}

# ---------------------------------------------------------------- API service

resource "aws_ecs_task_definition" "api" {
  family                   = "${local.name}-api"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.api_cpu
  memory                   = var.api_memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.api_task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name         = "api"
    image        = "${aws_ecr_repository.api.repository_url}:${var.image_tag}"
    essential    = true
    portMappings = [{ containerPort = 8080, protocol = "tcp" }]
    environment  = [
      { name = "SPRING_PROFILES_ACTIVE", value = "postgres" },
      { name = "DB_HOST", value = aws_db_instance.main.address },
      { name = "DB_PORT", value = tostring(aws_db_instance.main.port) },
      { name = "DB_NAME", value = aws_db_instance.main.db_name },
      { name = "DB_USER", value = aws_db_instance.main.username },
      { name = "STORAGE_TYPE", value = "s3" },
      { name = "S3_BUCKET", value = aws_s3_bucket.documents.bucket },
      { name = "SEED_DEMO_USERS", value = tostring(var.seed_demo_users) },
      { name = "JAVA_TOOL_OPTIONS", value = "-XX:MaxRAMPercentage=75" },
    ]
    secrets = [
      { name = "DB_PASSWORD", valueFrom = aws_secretsmanager_secret.db_password.arn },
      { name = "JWT_SECRET", valueFrom = aws_secretsmanager_secret.jwt.arn },
    ]
    # awslogs-multiline-pattern keeps a Java stack trace in one CloudWatch event:
    # a new event starts only at lines that begin with a timestamp.
    logConfiguration = {
      logDriver = "awslogs"
      options   = {
        awslogs-group             = aws_cloudwatch_log_group.api.name
        awslogs-region            = var.aws_region
        awslogs-stream-prefix     = "api"
        awslogs-multiline-pattern = "^\\d{4}-\\d{2}-\\d{2}T"
      }
    }
  }])
}

resource "aws_ecs_service" "api" {
  name            = "${local.name}-api"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.api.arn
  desired_count   = var.api_desired_count
  launch_type     = "FARGATE"

  health_check_grace_period_seconds = 90

  network_configuration {
    subnets          = aws_subnet.public[*].id
    security_groups  = [aws_security_group.api.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.api.arn
    container_name   = "api"
    container_port   = 8080
  }

  service_registries {
    registry_arn = aws_service_discovery_service.api.arn
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200

  depends_on = [aws_lb_listener.http]
}

# ---------------------------------------------------------------- monitor service

resource "aws_ecs_task_definition" "monitor" {
  count                    = var.enable_monitor ? 1 : 0
  family                   = "${local.name}-monitor"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.monitor_cpu
  memory                   = var.monitor_memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.monitor_task[0].arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name         = "monitor"
    image        = "${aws_ecr_repository.monitor[0].repository_url}:${var.image_tag}"
    essential    = true
    portMappings = [{ containerPort = 8000, protocol = "tcp" }]
    environment  = [
      { name = "AWS_REGION", value = var.aws_region },
      { name = "MONITOR_CLOUDWATCH_LOG_GROUP", value = aws_cloudwatch_log_group.api.name },
      { name = "MONITOR_HEALTH_URL", value = "http://${local.api_internal_host}:8080/actuator/health" },
      { name = "MONITOR_METRICS_URL", value = "http://${local.api_internal_host}:8080/actuator/prometheus" },
      { name = "MONITOR_SCAN_INTERVAL_SECONDS", value = "30" },
    ]
    secrets = concat(
      [{ name = "MONITOR_DATABASE_URL", valueFrom = aws_secretsmanager_secret.monitor_db_url[0].arn }],
      [for s in aws_secretsmanager_secret.slack : { name = "SLACK_WEBHOOK_URL", valueFrom = s.arn }],
    )
    logConfiguration = {
      logDriver = "awslogs"
      options   = {
        awslogs-group         = aws_cloudwatch_log_group.monitor[0].name
        awslogs-region        = var.aws_region
        awslogs-stream-prefix = "monitor"
      }
    }
  }])
}

resource "aws_ecs_service" "monitor" {
  count           = var.enable_monitor ? 1 : 0
  name            = "${local.name}-monitor"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.monitor[0].arn
  desired_count   = 1 # single writer: the monitor keeps scan checkpoints and in-memory health counters
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.public[*].id
    security_groups  = [aws_security_group.monitor.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.monitor[0].arn
    container_name   = "monitor"
    container_port   = 8000
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  deployment_minimum_healthy_percent = 0 # one instance at a time (avoid two writers)
  deployment_maximum_percent         = 100

  depends_on = [aws_lb_listener.monitor]
}

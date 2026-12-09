locals {
  name = "${var.project}-${var.environment}"
  azs  = slice(data.aws_availability_zones.available.names, 0, 2)

  api_log_group     = "/ecs/${local.name}-api"
  monitor_log_group = "/ecs/${local.name}-monitor"
  api_internal_host = "api.${var.project}.internal"
}

data "aws_availability_zones" "available" {
  state = "available"
}

data "aws_caller_identity" "current" {}

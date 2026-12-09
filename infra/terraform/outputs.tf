output "app_url" {
  description = "Claims portal (React app + /api) over HTTPS."
  value       = "https://${aws_cloudfront_distribution.main.domain_name}"
}

output "monitor_dashboard_url" {
  description = "Incident monitor dashboard, reachable only from admin_cidr."
  value       = var.enable_monitor ? "http://${aws_lb.main.dns_name}:8000" : null
}

output "github_actions_variables" {
  description = "Set these as GitHub repository variables (Settings > Secrets and variables > Actions > Variables)."
  value       = {
    AWS_REGION                 = var.aws_region
    AWS_DEPLOY_ROLE_ARN        = aws_iam_role.github_deploy.arn
    ECR_API_REPOSITORY         = aws_ecr_repository.api.name
    ECR_MONITOR_REPOSITORY     = try(aws_ecr_repository.monitor[0].name, "")
    ECS_CLUSTER                = aws_ecs_cluster.main.name
    ECS_API_SERVICE            = aws_ecs_service.api.name
    ECS_MONITOR_SERVICE        = try(aws_ecs_service.monitor[0].name, "")
    FRONTEND_BUCKET            = aws_s3_bucket.frontend.bucket
    CLOUDFRONT_DISTRIBUTION_ID = aws_cloudfront_distribution.main.id
  }
}

output "documents_bucket" {
  value = aws_s3_bucket.documents.bucket
}

output "database_endpoint" {
  value = aws_db_instance.main.address
}

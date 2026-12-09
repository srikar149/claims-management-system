variable "project" {
  description = "Short name used as a prefix for every resource."
  type        = string
  default     = "claims"
}

variable "environment" {
  description = "Environment name (dev, staging, prod)."
  type        = string
  default     = "dev"
}

variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "vpc_cidr" {
  type    = string
  default = "10.20.0.0/16"
}

variable "admin_cidr" {
  description = "Your public IP in CIDR form (e.g. 203.0.113.10/32). Only this range can open the monitor dashboard."
  type        = string

  validation {
    condition     = can(cidrhost(var.admin_cidr, 0)) && var.admin_cidr != "0.0.0.0/0"
    error_message = "admin_cidr must be a valid CIDR and must not be 0.0.0.0/0 (the monitor dashboard has no login)."
  }
}

variable "github_repository_claims" {
  description = "GitHub repo allowed to deploy the API and frontend, as owner/name."
  type        = string
}

variable "github_repository_monitor" {
  description = "GitHub repo allowed to deploy the incident monitor, as owner/name."
  type        = string
}

variable "create_github_oidc_provider" {
  description = "Set false if the AWS account already has the token.actions.githubusercontent.com OIDC provider."
  type        = bool
  default     = true
}

variable "enable_monitor" {
  description = "Deploy the incident monitor as a second ECS service."
  type        = bool
  default     = true
}

variable "image_tag" {
  description = "Image tag the ECS task definitions run. CI pushes :latest and forces a new deployment."
  type        = string
  default     = "latest"
}

variable "api_cpu" {
  type    = number
  default = 512
}

variable "api_memory" {
  type    = number
  default = 1024
}

variable "monitor_cpu" {
  type    = number
  default = 256
}

variable "monitor_memory" {
  type    = number
  default = 512
}

variable "api_desired_count" {
  type    = number
  default = 1
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_deletion_protection" {
  description = "Keep true for anything other than a throwaway demo."
  type        = bool
  default     = false
}

variable "seed_demo_users" {
  description = "Create the demo accounts (admin, adjuster1, ...) on startup. Turn off for real data."
  type        = bool
  default     = true
}

variable "slack_webhook_url" {
  description = "Optional Slack incoming webhook for P1/P2 alerts from the monitor."
  type        = string
  default     = ""
  sensitive   = true
}

variable "log_retention_days" {
  type    = number
  default = 14
}

variable "region" {
  type    = string
  default = "eu-central-1"
}

variable "project_name" {
  type    = string
  default = "euroflow"

  validation {
    condition     = can(regex("^[a-z][a-z0-9]{2,15}$", var.project_name))
    error_message = "Use 3 to 16 lowercase alphanumeric characters."
  }
}

variable "environment" {
  type    = string
  default = "dev"

  validation {
    condition     = contains(["dev", "test", "prod"], var.environment)
    error_message = "Environment must be dev, test or prod."
  }
}

variable "node_instance_type" {
  type    = string
  default = "t3.medium"
}

variable "node_count" {
  type    = number
  default = 2

  validation {
    condition     = var.node_count >= 1 && var.node_count <= 5 && floor(var.node_count) == var.node_count
    error_message = "Node count must be an integer between 1 and 5."
  }
}

variable "postgres_admin_username" {
  type    = string
  default = "euroflowadmin"
}

variable "postgres_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "authorized_ip_ranges" {
  description = "Trusted public CIDRs permitted to access the EKS API."
  type        = list(string)

  validation {
    condition = length(var.authorized_ip_ranges) > 0 && alltrue([
      for cidr in var.authorized_ip_ranges :
      can(cidrnetmask(cidr)) && !endswith(cidr, "/0")
    ])
    error_message = "Provide trusted IPv4 CIDRs; unrestricted access is prohibited."
  }
}

variable "postgres_deletion_protection" {
  description = "Protect PostgreSQL from accidental deletion."
  type        = bool
  default     = true
}

variable "postgres_skip_final_snapshot" {
  description = "Skip the final database snapshot only for disposable environments."
  type        = bool
  default     = false
}

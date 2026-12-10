variable "subscription_id" {
  description = "Azure subscription identifier."
  type        = string
}

variable "project_name" {
  description = "Lowercase project identifier."
  type        = string
  default     = "euroflow"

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

variable "location" {
  type    = string
  default = "germanywestcentral"
}

variable "name_suffix" {
  description = "Globally unique lowercase resource suffix."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9]{4,8}$", var.name_suffix))
    error_message = "Suffix must contain 4 to 8 lowercase alphanumeric characters."
  }
}

variable "node_vm_size" {
  type    = string
  default = "Standard_D2s_v5"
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

variable "postgres_admin_password" {
  type      = string
  sensitive = true

  validation {
    condition     = length(var.postgres_admin_password) >= 16
    error_message = "Database password must contain at least 16 characters."
  }
}

variable "authorized_ip_ranges" {
  description = "Trusted public CIDRs permitted to access the AKS API."
  type        = list(string)

  validation {
    condition = length(var.authorized_ip_ranges) > 0 && alltrue([
      for cidr in var.authorized_ip_ranges :
      can(cidrnetmask(cidr)) && !endswith(cidr, "/0")
    ])
    error_message = "Provide trusted IPv4 CIDRs; unrestricted access is prohibited."
  }
}

variable "tenant_id" {
  description = "Microsoft Entra tenant identifier for AKS authentication."
  type        = string

  validation {
    condition     = can(regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", var.tenant_id))
    error_message = "Tenant ID must be a valid UUID."
  }
}

variable "node_max_count" {
  description = "Maximum number of AKS system pool nodes."
  type        = number
  default     = 5

  validation {
    condition     = var.node_max_count >= 1 && var.node_max_count <= 5 && floor(var.node_max_count) == var.node_max_count
    error_message = "Maximum node count must be an integer between 1 and 5."
  }
}

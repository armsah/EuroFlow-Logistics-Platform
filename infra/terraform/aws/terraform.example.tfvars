region                  = "eu-central-1"
project_name            = "euroflow"
environment             = "dev"
node_instance_type      = "t3.medium"
node_count              = 2
postgres_admin_username = "euroflowadmin"
postgres_instance_class = "db.t4g.micro"

authorized_ip_ranges = [
  "192.0.2.10/32"
]

# Replace the documentation CIDR before deployment.
# RDS manages the master password in AWS Secrets Manager.

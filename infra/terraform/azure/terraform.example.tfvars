subscription_id         = "00000000-0000-0000-0000-000000000000"
project_name            = "euroflow"
environment             = "dev"
location                = "germanywestcentral"
name_suffix             = "demo01"
node_vm_size            = "Standard_D2s_v5"
node_count              = 2
postgres_admin_username = "euroflowadmin"

authorized_ip_ranges = [
  "192.0.2.10/32"
]

# Supply the password through TF_VAR_postgres_admin_password.
# Replace all placeholder identifiers before deployment.

tenant_id = "00000000-0000-0000-0000-000000000000"

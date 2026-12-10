output "resource_group_name" {
  value = azurerm_resource_group.main.name
}

output "aks_cluster_name" {
  value = azurerm_kubernetes_cluster.main.name
}

output "aks_oidc_issuer_url" {
  value = azurerm_kubernetes_cluster.main.oidc_issuer_url
}

output "container_registry_name" {
  value = azurerm_container_registry.main.name
}

output "container_registry_login_server" {
  value = azurerm_container_registry.main.login_server
}

output "postgres_host" {
  value = azurerm_postgresql_flexible_server.main.fqdn
}

output "postgres_port" {
  value = 5432
}

output "database_names" {
  value = sort(tolist(local.databases))
}

output "kubernetes_credentials_command" {
  value = "az aks get-credentials --resource-group ${azurerm_resource_group.main.name} --name ${azurerm_kubernetes_cluster.main.name}"
}

output "helm_values" {
  value = {
    global = {
      environment   = "azure"
      imageRegistry = azurerm_container_registry.main.login_server
    }

    backend = {
      config = {
        POSTGRES_HOST = azurerm_postgresql_flexible_server.main.fqdn
      }
    }
  }
}

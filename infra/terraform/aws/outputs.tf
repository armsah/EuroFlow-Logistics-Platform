output "vpc_id" {
  value = aws_vpc.main.id
}

output "eks_cluster_name" {
  value = aws_eks_cluster.main.name
}

output "eks_cluster_endpoint" {
  value = aws_eks_cluster.main.endpoint
}

output "ecr_repository_urls" {
  value = {
    for name, repository in aws_ecr_repository.application :
    name => repository.repository_url
  }
}

output "container_registry" {
  value = split("/", aws_ecr_repository.application["order-service"].repository_url)[0]
}

output "postgres_host" {
  value = aws_db_instance.main.address
}

output "postgres_port" {
  value = aws_db_instance.main.port
}

output "postgres_master_secret_arn" {
  value = aws_db_instance.main.master_user_secret[0].secret_arn
}

output "required_databases" {
  value = [
    "euroflow_orders",
    "euroflow_inventory",
    "euroflow_shipments"
  ]
}

output "kubernetes_credentials_command" {
  value = "aws eks update-kubeconfig --region ${var.region} --name ${aws_eks_cluster.main.name}"
}

output "helm_values" {
  value = {
    global = {
      environment     = "aws"
      imageRepository = var.project_name
      imageRegistry   = split("/", aws_ecr_repository.application["order-service"].repository_url)[0]
    }

    backend = {
      config = {
        POSTGRES_HOST = aws_db_instance.main.address
      }
    }
  }
}

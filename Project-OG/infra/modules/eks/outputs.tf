output "cluster_security_group_id" {
  description = "Security group EKS creates for the control plane and nodes"
  value       = aws_eks_cluster.this.vpc_config[0].cluster_security_group_id
}

output "cluster_name" {
  description = "Name of the cluster"
  value       = aws_eks_cluster.this.name

}
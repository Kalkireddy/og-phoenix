locals {
  addons = {
    vpc-cni                = "v1.23.3-eksbuild.2"
    kube-proxy             = "v1.36.0-eksbuild.71" # same minor version as the cluster
    coredns                = "v1.14.7-eksbuild.42"
    eks-pod-identity-agent = "v1.4.1-eksbuild.3"
  }
}

resource "aws_eks_addon" "this" {
  for_each = local.addons

  cluster_name  = aws_eks_cluster.this.name
  addon_name    = each.key
  addon_version = each.value

  resolve_conflicts_on_create = "OVERWRITE" # EKS already installed basic copies. Without this, apply can fail with a conflict

  depends_on = [aws_eks_node_group.default] # CoreDNS needs running nodes
}
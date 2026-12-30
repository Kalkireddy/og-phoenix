# If EKS creates this group itself, logs are kept forever and destroy leaves them behind
resource "aws_cloudwatch_log_group" "cluster" {
  name              = "/aws/eks/${var.name}/cluster" # EKS uses exactly this name
  retention_in_days = 7


}

resource "aws_eks_cluster" "this" {
  name     = var.name
  version  = var.kubernetes_version
  role_arn = aws_iam_role.cluster.arn

  vpc_config {
    subnet_ids              = var.private_subnet_ids
    endpoint_private_access = true            # nodes reach the API server from inside the VPC
    endpoint_public_access  = true            # for kubectl from outside the VPC
    public_access_cidrs     = var.admin_cidrs # only the admin's own IP
  }

  access_config { # access entries only, the creator gets no automatic admin
    authentication_mode                         = "API"
    bootstrap_cluster_creator_admin_permissions = false
  }


  upgrade_policy {
    support_type = "STANDARD" # never move to paid extended support
  }
  enabled_cluster_log_types = ["api", "audit", "authenticator", "controllerManager", "scheduler"] # audit: who did what. authenticator: helps debug Unauthorized errors


  depends_on = [ # on destroy, the cluster goes first, while its role can still clean up
    aws_iam_role_policy_attachment.cluster,
    aws_cloudwatch_log_group.cluster,
  ]
}

resource "aws_eks_node_group" "default" {
  cluster_name    = aws_eks_cluster.this.name
  node_group_name = "${var.name}-default"
  node_role_arn   = aws_iam_role.node.arn
  subnet_ids      = var.private_subnet_ids

  ami_type       = "AL2023_ARM_64_STANDARD"
  instance_types = ["t4g.medium"]

  scaling_config {
    desired_size = 3
    min_size     = 2
    max_size     = 3
  }


  update_config {
    max_unavailable = 1 # replace one node at a time
  }

  depends_on = [aws_iam_role_policy_attachment.node]
}
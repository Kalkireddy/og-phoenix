resource "aws_secretsmanager_secret" "gitops_deploy_key" {
  name        = "${var.project}/argocd/gitops-deploy-key"
  description = "Read-only SSH key for Project-OG-gitops, value added by hand"

  lifecycle {
    prevent_destroy = true
  }
}
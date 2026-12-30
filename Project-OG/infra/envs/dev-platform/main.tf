resource "helm_release" "argocd" {
  name             = "argocd"
  repository       = "https://argoproj.github.io/argo-helm"
  chart            = "argo-cd"
  version          = "10.20.14" # Argo CD 3.6.7
  namespace        = "argocd"
  create_namespace = true
  timeout          = 600

  values = [file("${path.module}/values/argocd.yaml")]
}

ephemeral "aws_secretsmanager_secret_version" "gitops_key" {
  secret_id = "og/argocd/gitops-deploy-key"
}

resource "kubernetes_secret_v1" "gitops_repo" {
  metadata {
    name      = "gitops-repo"
    namespace = helm_release.argocd.namespace

    labels = {
      "argocd.argoproj.io/secret-type" = "repository"
    }
  }

  data_wo = {
    type          = "git"
    url           = "git@github.com:Kalkireddy/Project-OG-gitops.git"
    sshPrivateKey = ephemeral.aws_secretsmanager_secret_version.gitops_key.secret_string
  }
  data_wo_revision = 1 # raise after changing the key
}

resource "helm_release" "root_app" {
  name       = "root-app"
  repository = "https://argoproj.github.io/argo-helm"
  chart      = "argocd-apps"
  version    = "2.0.10"
  namespace  = helm_release.argocd.namespace

  values = [file("${path.module}/values/root-app.yaml")]

  depends_on = [kubernetes_secret_v1.gitops_repo]
}
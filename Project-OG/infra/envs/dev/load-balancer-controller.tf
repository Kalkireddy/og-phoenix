# IAM role for the AWS Load Balancer Controller (version 3.7.1, installed by Argo CD)
module "load_balancer_controller" {
  source = "../../modules/pod-identity"

  name            = "og-dev-load-balancer-controller"
  cluster_name    = module.eks.cluster_name
  namespace       = "kube-system"
  service_account = "aws-load-balancer-controller"

  # Official policy for this exact version. New controller version = download it again
  policy_json = file("${path.module}/policies/load-balancer-controller-v3.7.1.json")
}
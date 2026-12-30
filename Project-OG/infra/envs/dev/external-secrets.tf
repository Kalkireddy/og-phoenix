data "aws_caller_identity" "current" {}


data "aws_iam_policy_document" "external_secrets" {
  statement {
    actions   = ["secretsmanager:GetSecretValue", "secretsmanager:DescribeSecret"]
    resources = ["arn:aws:secretsmanager:ap-south-1:${data.aws_caller_identity.current.account_id}:secret:og/dev/*"]
  }
}

module "external_secrets" {
  source = "../../modules/pod-identity"

  name            = "og-dev-external-secrets"
  cluster_name    = module.eks.cluster_name
  namespace       = "external-secrets"
  service_account = "external-secrets"
  policy_json     = data.aws_iam_policy_document.external_secrets.json
}
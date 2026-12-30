# IAM role for external-dns: it can change only the records in our own zone
data "aws_route53_zone" "og" {
  name = "og.shivdevops.cloud" # created in bootstrap
}

data "aws_iam_policy_document" "external_dns" {
  statement {
    actions = [
      "route53:ChangeResourceRecordSets",
      "route53:ListResourceRecordSets",
      "route53:ListTagsForResources",
    ]
    resources = [data.aws_route53_zone.og.arn]
  }

  statement {
    actions   = ["route53:ListHostedZones"] # AWS can't limit this one to a single zone
    resources = ["*"]
  }
}

module "external_dns" {
  source = "../../modules/pod-identity"

  name            = "og-dev-external-dns"
  cluster_name    = module.eks.cluster_name
  namespace       = "external-dns"
  service_account = "external-dns"
  policy_json     = data.aws_iam_policy_document.external_dns.json
}
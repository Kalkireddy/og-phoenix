data "aws_codestarconnections_connection" "github" {
  name = "og-github" # created in bootstrap

}

module "runner" {
  source = "../../modules/runner"

  name                      = "og-dev"
  vpc_id                    = module.vpc.vpc_id
  private_subnet_ids        = module.vpc.private_subnet_ids
  cluster_security_group_id = module.eks.cluster_security_group_id
  connection_arn            = data.aws_codestarconnections_connection.github.arn
  repository_url            = "https://github.com/Kalkireddy/Project-OG.git"

}
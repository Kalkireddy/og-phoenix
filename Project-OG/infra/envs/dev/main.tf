module "vpc" {
  source = "../../modules/vpc"

  name               = "og-dev"
  azs                = ["ap-south-1a", "ap-south-1b"]
  single_nat_gateway = true # one NAT saves money

}

data "aws_iam_role" "admin" {
  name = "og-terraform" # created in bootstrap
}

data "aws_iam_role" "pipeline" {
  name = "og-terraform-ci" # created in bootstrap

}

module "eks" {
  source = "../../modules/eks"

  name               = "og-dev"
  private_subnet_ids = module.vpc.private_subnet_ids
  admin_cidrs        = [var.admin_cidr]

  admin_role_arns = {
    laptop   = data.aws_iam_role.admin.arn
    pipeline = data.aws_iam_role.pipeline.arn
  }
}

module "rds" {
  source = "../../modules/rds"

  name                      = "og-dev"
  vpc_id                    = module.vpc.vpc_id
  subnet_ids                = module.vpc.private_subnet_ids
  allowed_security_group_id = module.eks.cluster_security_group_id


  multi_az            = false # dev: one server
  deletion_protection = false # dev: destroyed every night
  skip_final_snapshot = true  # dev: no data worth keeping


  secret_name          = "og/dev/db-password"
  secret_recovery_days = 0 # delete at once, so the name is free tomorrow

}
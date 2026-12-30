provider "aws" {
  region = "ap-south-1"

}

data "aws_eks_cluster" "this" {
  name = "og-dev" # created in envs/dev

}


locals {
  cluster_ca = base64decode(data.aws_eks_cluster.this.certificate_authority[0].data)
  token_args = ["eks", "get-token", "--cluster-name", data.aws_eks_cluster.this.name]
}

provider "helm" {
  kubernetes = {
    host                   = data.aws_eks_cluster.this.endpoint
    cluster_ca_certificate = local.cluster_ca

    exec = {
      api_version = "client.authentication.k8s.io/v1beta1"
      command     = "aws"
      args        = local.token_args
    }
  }

}

provider "kubernetes" {
  host                   = data.aws_eks_cluster.this.endpoint
  cluster_ca_certificate = local.cluster_ca

  exec {
    api_version = "client.authentication.k8s.io/v1beta1"
    command     = "aws"
    args        = local.token_args
  }

}
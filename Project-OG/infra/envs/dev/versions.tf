terraform {
  required_version = ">= 1.11, < 2.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.66"
    }

    random = {
      source  = "hashicorp/random"
      version = "~>3.7" # ephemeral passwords need 3.7
    }
  }

  backend "s3" {
    bucket       = "og-state-123456789012"
    key          = "dev/terraform.tfstate" # dev's own state file
    region       = "ap-south-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project     = var.project
      Environment = "shared" # bootstrap is shared, serves every env
      Owner       = var.owner
      ManagedBy   = "terraform"
    }
  }
}
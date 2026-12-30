provider "aws" {
  region = "ap-south-1"

  default_tags {
    tags = {
      Project     = "og"
      Environment = "dev"
      Owner       = "shiv"
      ManagedBy   = "terraform"
    }
  }
}
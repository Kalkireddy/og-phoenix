terraform {
  backend "s3" {
    bucket       = "og-state-123456789012"       # a backend block can't use variables, so the name is written out
    key          = "bootstrap/terraform.tfstate" # one key per stack, all in the same bucket
    region       = "ap-south-1"
    encrypt      = true
    use_lockfile = true # S3 native locking, no DynamoDB table needed
  }
}
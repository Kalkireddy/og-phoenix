output "state_bucket" {
  description = "S3 bucket that holds the tf state for every stack"
  value       = aws_s3_bucket.state.bucket
}

output "account_id" {
  description = "AWS account"
  value       = data.aws_caller_identity.current.account_id
}

output "name_servers" {
  description = "add these as NS records for og at the parent domain's DNS"
  value       = aws_route53_zone.og.name_servers
}

output "certificate_arn" {
  description = "ACM certificate for og.shivdevops.cloud and *.og.shivdevops.cloud"
  value       = aws_acm_certificate_validation.og.certificate_arn

}

output "ecr_repository_urls" {
  description = "Push and pull addresses of the three image repositories"
  value       = { for name, repo in aws_ecr_repository.app : name => repo.repository_url }
}
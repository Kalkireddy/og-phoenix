variable "name" {
  description = "Prefix for the runner's resources, e.g. og-dev"
  type        = string

}

variable "vpc_id" {
  description = "VPC the runner starts in"
  type        = string

}

variable "private_subnet_ids" {
  description = "Private subnets for the runner's network interfaces"
  type        = list(string)

}

variable "cluster_security_group_id" {
  description = "Cluster security group that must accept the runner on port 443"
  type        = string
}

variable "connection_arn" {
  description = "GitHub connection created in bootstrap"
  type        = string
}

variable "repository_url" {
  description = "GitHub repository whose jobs the runner accepts"
  type        = string
}
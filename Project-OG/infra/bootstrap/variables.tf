variable "region" {
  type        = string
  description = "AWS region for every resource"
  default     = "ap-south-1"
}

variable "project" {
  type        = string
  description = "short project name, used in resource names and tags"
  default     = "og"

  validation {
    condition     = can(regex("^[a-z0-9-]{2,10}$", var.project))
    error_message = "use 2-10 lowercase letters, digits or hyphens. it goes into s3 bucket names"
  }
}

variable "owner" {
  type        = string
  description = "Who to contact about these resources"
  default     = "shiv"
}
variable "alert_email" {
  type        = string
  description = "Email that receives alerts"
}

variable "domain" {
  type        = string
  description = "Subdomain this project owns, delegated from the parent domain"
  default     = "og.shivdevops.cloud"
}
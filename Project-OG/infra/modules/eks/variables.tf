variable "name" {
  description = "Name of the cluster and prefix for its resources, e.g. og-dev"
  type        = string

}

variable "kubernetes_version" {
  description = "Kubernetes version of the control plane"
  type        = string
  default     = "1.36"

}


variable "private_subnet_ids" {
  description = "Private subnets for the control plane network interfaces and the nodes"
  type        = list(string)

}

variable "admin_cidrs" {
  description = "IP ranges allowed to reach the public API endpoint"
  type        = list(string)

}

variable "admin_role_arns" {
  description = "IAM roles that get cluster admin, as name = ARN"
  type        = map(string)
}
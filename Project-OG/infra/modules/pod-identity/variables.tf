variable "name" {
  description = "Name of the IAM role, e.g. og-dev-external-secrets"
  type        = string

}

variable "cluster_name" {
  description = "EKS cluster the pod runs in"
  type        = string

}

variable "namespace" {
  description = "Kubernetes namespace of the pod"
  type        = string

}

variable "service_account" {
  description = "Kubernetes service account the pod uses"
  type        = string

}

variable "policy_json" {
  description = "IAM policy: what the pod may do in AWS"
  type        = string

}
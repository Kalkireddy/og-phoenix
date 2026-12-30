variable "name" {
  description = "Prefix for the database resources, e.g. og-dev"
  type        = string

}

variable "vpc_id" {
  description = "VPC where the database security group is created"
  type        = string
}

variable "subnet_ids" {
  description = "Private subnets for the database, in at least two zones"
  type        = list(string)

}

variable "allowed_security_group_id" {
  description = "Security group allowed to connect on port 5432"
  type        = string

}

variable "instance_class" {
  description = "Size of the database server"
  type        = string
  default     = "db.t4g.micro" # ARM, 2 CPUs, 1 GB memory
}

variable "multi_az" {
  description = "Keep a standby copy in a second zone"
  type        = bool

}

variable "deletion_protection" {
  description = "Block deletion of the database"
  type        = bool

}

variable "skip_final_snapshot" {
  description = "Delete the database without a last backup"
  type        = bool

}

variable "secret_name" {
  description = "Secrets Manager name for the password, e.g. og/dev/db-password"
  type        = string

}

variable "secret_recovery_days" {
  description = "Days a deleted secret can be restored: 0, or 7 to 30"
  type        = number
}
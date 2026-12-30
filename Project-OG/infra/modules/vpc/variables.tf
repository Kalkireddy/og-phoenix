variable "name" {
  description = "Name prefix for every resource, e.g. og-dev"
  type        = string

}

variable "cidr" {
  description = "IP range of the VPC"
  type        = string
  default     = "10.0.0.0/16" # 65,536 addresses  
}

variable "azs" {
  description = "The two availability zones to build in"
  type        = list(string)


  validation {
    condition     = length(var.azs) == 2
    error_message = "Pass exactly 2 availability zones"
  }
}

variable "single_nat_gateway" {
  description = "true = one shared NAT (cheap, dev), false = one per zone (prod)"
  type        = bool
  default     = true
}
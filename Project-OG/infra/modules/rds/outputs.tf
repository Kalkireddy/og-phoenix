output "db_address" {
  description = "Host name of the database, without the port"
  value       = aws_db_instance.this.address
}
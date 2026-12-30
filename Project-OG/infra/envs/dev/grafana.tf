# Grafana's admin password: random, stored only in Secrets Manager, never in Git or state
ephemeral "random_password" "grafana" {
  length  = 32
  special = false
}

resource "aws_secretsmanager_secret" "grafana" {
  name                    = "og/dev/grafana-admin-password" # External Secrets may read og/dev/*
  recovery_window_in_days = 0                               # delete at once, so the name is free tomorrow
}

resource "aws_secretsmanager_secret_version" "grafana" {
  secret_id                = aws_secretsmanager_secret.grafana.id
  secret_string_wo         = ephemeral.random_password.grafana.result
  secret_string_wo_version = 1 # raise to change the password
}
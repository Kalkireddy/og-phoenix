ephemeral "random_password" "db" { # exists only while Terraform runs, never in state or the plan file

  length  = 32
  special = false # RDS refuses some symbols

}

resource "aws_secretsmanager_secret" "db" {
  name                    = var.secret_name
  recovery_window_in_days = var.secret_recovery_days

}

resource "aws_secretsmanager_secret_version" "db" {
  secret_id                = aws_secretsmanager_secret.db.id
  secret_string_wo         = ephemeral.random_password.db.result # write-only: a normal secret_string would be plain text in the state
  secret_string_wo_version = 1                                   # raise to change the password, Terraform can't compare a value it never saved

}

ephemeral "aws_secretsmanager_secret_version" "db" { # read back from Secrets Manager, after the password is saved there
  secret_id = aws_secretsmanager_secret_version.db.secret_id

}


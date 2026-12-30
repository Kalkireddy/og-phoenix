resource "aws_cloudwatch_log_group" "runner" {
  name              = "/aws/codebuild/${var.name}-runner"
  retention_in_days = 7

}

resource "aws_security_group" "runner" {
  name        = "${var.name}-runner"
  description = "GitHub Actions runner, no inbound traffic"
  vpc_id      = var.vpc_id

}

resource "aws_vpc_security_group_egress_rule" "https" {
  security_group_id = aws_security_group.runner.id
  cidr_ipv4         = "0.0.0.0/0" # GitHub, AWS APIs, Helm charts
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443

}

resource "aws_vpc_security_group_ingress_rule" "cluster_api" {
  security_group_id            = var.cluster_security_group_id
  referenced_security_group_id = aws_security_group.runner.id
  ip_protocol                  = "tcp"
  from_port                    = 443
  to_port                      = 443

}

# New IAM policies need a few seconds to work everywhere in AWS
resource "time_sleep" "iam" {
  create_duration = "20s"


  depends_on = [
    aws_iam_role_policy.logs_and_github,
    aws_iam_role_policy.network,
  ]

}


resource "aws_codebuild_project" "runner" {
  name           = "${var.name}-runner"
  description    = "GitHub Actions runner inside the VPC"
  service_role   = aws_iam_role.runner.arn
  build_timeout  = 60 # minutes
  queued_timeout = 30 # minutes

  source {
    type     = "GITHUB"
    location = var.repository_url

    auth {
      type     = "CODECONNECTIONS"
      resource = var.connection_arn
    }
  }

  environment {
    type         = "ARM_CONTAINER"
    compute_type = "BUILD_GENERAL1_SMALL"
    image        = "aws/codebuild/amazonlinux-aarch64-standard:4.0"
  }

  vpc_config {
    vpc_id             = var.vpc_id
    subnets            = var.private_subnet_ids
    security_group_ids = [aws_security_group.runner.id]
  }

  artifacts {
    type = "NO_ARTIFACTS"
  }

  logs_config {
    cloudwatch_logs {
      group_name = aws_cloudwatch_log_group.runner.name
    }
  }

  depends_on = [time_sleep.iam] # wait for the 20 seconds
}

resource "aws_codebuild_webhook" "runner" {
  project_name = aws_codebuild_project.runner.name
  build_type   = "BUILD"

  filter_group {
    filter {
      type    = "EVENT"
      pattern = "WORKFLOW_JOB_QUEUED"
    }

    filter {
      type    = "WORKFLOW_NAME"
      pattern = "^terraform$" # must match name: in terraform.yml
    }
  }
}
resource "aws_codeconnections_connection" "github" {
  name          = "${var.project}-github"
  provider_type = "GitHub"

  lifecycle {
    prevent_destroy = true # a new one needs manual approval again
  }

}
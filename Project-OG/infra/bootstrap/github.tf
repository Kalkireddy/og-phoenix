# Gives no access by itself: the trust policies below decide which repository gets in
resource "aws_iam_openid_connect_provider" "github" {
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"] # who the token is meant for
}


locals {
  github_sub = "repo:Kalkireddy@175736558/Project-OG@1389617299" # the IDs stop someone who later takes over the repo name
}

data "aws_iam_policy_document" "ci_trust" {
  statement {
    sid     = "ProjectOgRepoOnly"
    effect  = "Allow"
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud" # the token must be made for AWS
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub" # without this check, any GitHub repository could use the role
      values = [
        "${local.github_sub}:ref:refs/heads/main", # plan, apply and destroy from main
      ]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:workflow"
      values   = ["terraform"] # must match name: in terraform.yml
    }
  }
}

resource "aws_iam_role" "terraform_ci" {
  name               = "${var.project}-terraform-ci"
  assume_role_policy = data.aws_iam_policy_document.ci_trust.json

}

resource "aws_iam_role_policy_attachment" "terraform_ci_admin" {
  role       = aws_iam_role.terraform_ci.name
  policy_arn = "arn:aws:iam::aws:policy/AdministratorAccess" # lab only

}

data "aws_iam_policy_document" "github_ci_trust" {
  statement {
    sid     = "MainBranchOnly"
    effect  = "Allow"
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["${local.github_sub}:ref:refs/heads/main"] # no pull requests
    }
  }
}

resource "aws_iam_role" "github_ci" {
  name               = "${var.project}-github-ci"
  assume_role_policy = data.aws_iam_policy_document.github_ci_trust.json
}

data "aws_iam_policy_document" "ecr_push" {
  statement {
    sid       = "EcrLogin"
    effect    = "Allow"
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"] # AWS allows only * for this action
  }

  statement {
    sid    = "PushImages"
    effect = "Allow"
    actions = [
      "ecr:BatchCheckLayerAvailability", # so only new layers are uploaded
      "ecr:InitiateLayerUpload",
      "ecr:UploadLayerPart",
      "ecr:CompleteLayerUpload",
      "ecr:PutImage",
      "ecr:BatchGetImage",
    ]
    resources = [for repo in aws_ecr_repository.app : repo.arn]
  }
}

resource "aws_iam_role_policy" "github_ci_ecr" {
  name   = "ecr-push"
  role   = aws_iam_role.github_ci.id
  policy = data.aws_iam_policy_document.ecr_push.json
}


data "aws_iam_policy_document" "plan_trust" {
  statement {
    sid     = "PullRequestsOnly"
    effect  = "Allow"
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["${local.github_sub}:pull_request"] # any PR in this repo
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:workflow"
      values   = ["terraform"] # must match name: in terraform.yml
    }
  }
}

resource "aws_iam_role" "terraform_plan" {
  name               = "${var.project}-terraform-plan"
  assume_role_policy = data.aws_iam_policy_document.plan_trust.json

}

resource "aws_iam_role_policy_attachment" "terraform_plan_readonly" {
  role       = aws_iam_role.terraform_plan.name
  policy_arn = "arn:aws:iam::aws:policy/ReadOnlyAccess"

}

data "aws_iam_policy_document" "plan_db_password" {
  statement {
    sid       = "ReadDevDbPassword"
    effect    = "Allow"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = ["arn:aws:secretsmanager:${var.region}:${data.aws_caller_identity.current.account_id}:secret:og/dev/db-password-??????"]
  }

}

resource "aws_iam_role_policy" "terraform_plan_db_password" {
  name   = "read-dev-db-password" # dev only, never prod
  role   = aws_iam_role.terraform_plan.id
  policy = data.aws_iam_policy_document.plan_db_password.json
}
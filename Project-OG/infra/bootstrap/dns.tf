resource "aws_route53_zone" "og" {
  name = var.domain

  lifecycle {
    prevent_destroy = true # a new zone gets new name servers
  }
}

resource "aws_acm_certificate" "og" {
  domain_name               = var.domain
  subject_alternative_names = ["*.${var.domain}"] # the wildcard covers future subdomains
  validation_method         = "DNS"

  lifecycle {
    create_before_destroy = true # otherwise the load balancer would briefly have no certificate
  }
}

resource "aws_route53_record" "cert_validation" {
  for_each = {
    for o in aws_acm_certificate.og.domain_validation_options : o.domain_name => o
  }

  zone_id         = aws_route53_zone.og.zone_id
  name            = each.value.resource_record_name
  type            = each.value.resource_record_type
  records         = [each.value.resource_record_value]
  ttl             = 60
  allow_overwrite = true # the name and its wildcard need the same record

}

# Creates nothing: waits until ACM has issued the certificate
resource "aws_acm_certificate_validation" "og" {
  certificate_arn         = aws_acm_certificate.og.arn
  validation_record_fqdns = [for r in aws_route53_record.cert_validation : r.fqdn]
}
terraform {
  required_version = ">= 1.6.0"
  required_providers {
    aws = { source = "hashicorp/aws", version = "~> 5.0" } # Provisiona infra AWS (não gerencia pods do K8s).
  }
}

provider "aws" {
  region = var.aws_region
}

variable "aws_region" { default = "us-east-1" }
variable "env" { default = "dev" }

resource "aws_elasticache_replication_group" "catalog_redis" {
  replication_group_id = "lab02-catalog-${var.env}" # Isola cache por ambiente.
  description          = "Redis anti-stampede cache"
  node_type            = "cache.t4g.micro"
  num_cache_clusters   = 1
  automatic_failover_enabled = false
  at_rest_encryption_enabled = true
  transit_encryption_enabled = true
}

resource "aws_sqs_queue" "catalog_dlq" {
  name = "lab02-catalog-dlq-${var.env}" # Captura falhas de reconciliação/invalidação.
}

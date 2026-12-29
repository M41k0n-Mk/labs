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

resource "aws_sqs_queue" "outbox_dlq" {
  name = "lab03-outbox-dlq-${var.env}" # Isola eventos que falharem repetidamente no consumo.
}

resource "aws_sqs_queue" "outbox_events" {
  name                       = "lab03-outbox-events-${var.env}" # Fila de saída alimentada pelo relay do outbox.
  visibility_timeout_seconds = 30
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.outbox_dlq.arn
    maxReceiveCount     = 5
  })
}

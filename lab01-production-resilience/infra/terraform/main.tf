terraform {
  required_version = ">= 1.6.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

variable "aws_region" {
  type    = string
  default = "us-east-1"
}

resource "aws_sqs_queue" "payment_fallback_dlq" {
  name                      = "lab01-payment-fallback-dlq"
  message_retention_seconds = 1209600
}

resource "aws_sqs_queue" "payment_fallback_queue" {
  name                       = "lab01-payment-fallback-queue"
  visibility_timeout_seconds = 30
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.payment_fallback_dlq.arn
    maxReceiveCount     = 5
  })
}

resource "aws_cloudwatch_log_group" "payment_service_logs" {
  name              = "/ecs/lab01-payment-resilience"
  retention_in_days = 14
}

output "fallback_queue_url" {
  value = aws_sqs_queue.payment_fallback_queue.url
}

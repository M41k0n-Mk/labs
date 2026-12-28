# Lab 01 - Production Resilience (Spring Boot + Resilience4j + Terraform AWS)

## Portugues
- `/api/v1/payments/bad`: retries cegos sem idempotencia e sem disjuntor.
- `/api/v1/payments/good`: `Idempotency-Key`, Resilience4j Retry + CircuitBreaker e fila SQS/DLQ em `infra/terraform/main.tf`.

## English
- `/api/v1/payments/bad`: blind retries without idempotency or circuit breaker.
- `/api/v1/payments/good`: `Idempotency-Key`, Resilience4j Retry + CircuitBreaker, and SQS/DLQ fallback in `infra/terraform/main.tf`.

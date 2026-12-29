# Lab 03 - Transactional Outbox & Dual-Write (Production / Hexagonal + Spring Boot 3)

## Portugues
- **Analogia:** em vez de atualizar o cadastro e tentar avisar o cache em duas chamadas soltas, o sistema grava o preço novo e o evento de outbox na mesma transação do PostgreSQL.
- **Arquitetura:** domínio puro (`ProductPriceUpdate`, `OutboxStorePort`), caso de uso (`UpdateProductPriceUseCase`) e adapter JDBC com optimistic locking (`version`).
- **Pitch de 30s:** eliminamos o dual-write combinando transação ACID no PostgreSQL, `@Version` para conflitos concorrentes e fila SQS com DLQ para entrega *at-least-once* idempotente.

## English
- **Analogy:** instead of updating the DB and calling the cache separately, the service commits the new price and outbox record in a single PostgreSQL transaction.
- **Architecture:** framework-free domain (`ProductPriceUpdate`, `OutboxStorePort`), use case (`UpdateProductPriceUseCase`), and JDBC adapter with optimistic locking (`version`).
- **30s Pitch:** ACID outbox writes, optimistic locking, and SQS/DLQ prevent dual-write drift under at-least-once delivery.

# Lab 02 - Cache Stampede (Production / Hexagonal + Spring Boot 3 + Redis)

## Portugues
- **Analogia:** em vez de 500 clientes invadirem a cozinha quando o cardápio vence, um único funcionário busca a receita nova enquanto os outros leem a cópia temporária (`stale-while-revalidate`).
- **Arquitetura:** domínio puro (`ProductCatalogItem`, `CatalogCachePort`), caso de uso (`GetProductCatalogUseCase`) e adapter Redis com TTL + jitter + single-flight.
- **Pitch de 30s:** combinamos validação na borda, TTL com jitter, coalescing por chave e `stale-while-revalidate` para absorver picos de flash sale sem saturar o PostgreSQL.

## English
- **Analogy:** instead of 500 clients hitting the kitchen on TTL expiry, one worker refreshes the entry while others can serve stale data (`stale-while-revalidate`).
- **Architecture:** framework-free domain (`ProductCatalogItem`, `CatalogCachePort`), use case (`GetProductCatalogUseCase`), and Redis adapter with jittered TTL + single-flight.
- **30s Pitch:** edge validation, jittered TTL, per-key coalescing, and stale-while-revalidate protect PostgreSQL during flash-sale spikes.

# Lab 01 — Retry Storm & Cascading Failure (Tempestade de Retries e Falha em Cascata)

> 🇧🇷 **Versão em Português** abaixo | 🇺🇸 **English version** right after.

---

## 🇧🇷 Português

### O Problema (com uma analogia simples)
Imagine que você liga para um restaurante movimentado para fazer um pedido e a linha está ocupada ou ninguém atende.
* **No código ruim (`chargeBad`):** Você não espera nem 1 segundo, não tem limite de paciência e **liga de novo imediatamente** — 3, 4, 5 vezes seguidas. Agora imagine **1.000 clientes** fazendo a mesma coisa no mesmo segundo. O restaurante que já estava lento para atender acaba travando de vez só com o telefone tocando.
* Isso é uma **Retry Storm (Tempestade de Retries)** gerando uma **Cascading Failure (Falha em Cascata)**: uma pequena lentidão em um serviço lá na frente vira uma avalanche de requisições repetidas que derruba o serviço inteiro.

### Conceitos essenciais (sem precisar pesquisar fora)
* **Timeout (Tempo limite):** É o máximo que você aceita esperar por uma resposta antes de desistir. Sem timeout, sua aplicação fica presa segurando memória e threads até morrer.
* **Retry (Tentativa novamente):** Tentar refazer uma chamada que falhou. Ajuda em falhas rápidas e aleatórias de rede, mas **piora tudo** se o serviço estiver fora do ar ou saturado.
* **Exponential Backoff (Espera exponencial):** Em vez de tentar de novo imediatamente, você aumenta o tempo de espera a cada falha (ex.: espera 100ms, depois 200ms, depois 400ms), dando fôlego para o serviço se recuperar.
* **Jitter (Atraso aleatório):** Um pequeno tempo aleatório somado ao *backoff* (ex.: +20ms a +80ms). Sem jitter, todos os clientes que falharam no mesmo segundo tentam de novo **no mesmo segundo**, criando ondas de pico (*thundering herd*).
* **Fallback (Plano B / Degradação graciosa):** O que fazer quando a chamada falha mesmo após as tentativas seguras. Em vez de travar ou explodir um erro na cara do usuário, você devolve uma resposta controlada (ex.: colocar o pedido numa fila para processar depois).

### O que muda no código
| Aspecto | `chargeBad` (Vulnerável) | `chargeGood` (Solução Sênior) |
| :--- | :--- | :--- |
| **Timeout** | Não tem (espera indefinidamente) | Tem limite curto (`timeoutMs`) |
| **Retries** | Imediatos e cegos | Limitados com **backoff + jitter** |
| **Falha final** | Estoura exceção e multiplica carga | Retorna **fallback** (`FALLBACK_QUEUED`) |
| **Efeito no sistema** | Esgota threads e derruba vizinhos | Mantém latência controlada e se recupera rápido |

### Como rodar e testar
```bash
cd lab01-retry-storm
mvn test

# Lab 01 — Retry Storm & Cascading Failure

## The Problem (Simple Analogy)
Imagine calling a busy restaurant to place an order, and the line is slow or nobody picks up.
- **In the bad code (`chargeBad`):** You have no patience and **immediately redial** 3, 4, 5 times in a row. Now picture **1,000 customers** doing the exact same thing at the exact same second. The restaurant that was merely slow now collapses under non-stop ringing phones.
- That is a **Retry Storm** causing a **Cascading Failure**: a small downstream slowdown turns into an avalanche of repeated requests that knocks out the whole system.

## Core Concepts (No Googling Needed)
- **Timeout:** The maximum time you are willing to wait before giving up. Without a timeout, threads and memory stay pinned until the service crashes.
- **Retry:** Re-sending a failed request. Helpful for brief network glitches, but **destructive** when the downstream dependency is overloaded or down.
- **Exponential Backoff:** Waiting longer after each failed attempt (e.g., 100ms, 200ms, 400ms) so the struggling service gets breathing room.
- **Jitter:** Adding a small random delay to the backoff (e.g., +20ms to +80ms) so clients do not retry in lockstep spikes.
- **Fallback (Graceful Degradation):** A controlled response when retries still fail (e.g., queueing the charge for later processing instead of cascading errors).

## Code Comparison
| Aspect | `chargeBad` (Vulnerable) | `chargeGood` (Senior Fix) |
| :--- | :--- | :--- |
| Timeout | None | Bounded (`timeoutMs`) |
| Retries | Immediate and blind | Capped with backoff + jitter |
| Final Failure | Throws and multiplies load | Returns fallback (`FALLBACK_QUEUED`) |
| Impact | Exhausts threads, cascades upstream | Keeps latency bounded and recovers faster |

## How to Run
```bash
cd /workspaces/labs/lab01-retry-storm && mvn test

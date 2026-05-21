# Multi-API-Key Load Balancing for AI Providers

## Overview

Add round-robin load balancing with automatic 429 failover for all AI providers (OpenAI, Azure OpenAI, OpenRouter) in `be-legal-case`. API keys are stored in PostgreSQL with AES-256 encryption, managed via REST API, and cached in memory for fast access.

## Branch

`feature/aiprovider-lb` (created from `feature/realm-isolation`)

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                     ChatClientFactory                            │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │  if (loadBalancer.isEnabled())                          │    │
│  │      return loadBalancer.getClient(provider)            │    │
│  │  else                                                   │    │
│  │      return existingSingleKeyClient                     │    │
│  └─────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                 MultiKeyLoadBalancerService                      │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │  Map<AIProvider, ProviderKeyPool> pools                 │    │
│  │  - getClient(provider) → delegates to pool + factory    │    │
│  │  - reportRateLimited(keyId, cooldown)                   │    │
│  │  - refreshKeys() → reloads from DB every 5 min          │    │
│  └─────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────┘
                              │
              ┌───────────────┼───────────────┐
              ▼               ▼               ▼
┌──────────────────┐ ┌──────────────────┐ ┌──────────────────┐
│ ProviderKeyPool  │ │ ProviderKeyPool  │ │ ProviderKeyPool  │
│ (OPENAI)         │ │ (AZURE_OPENAI)   │ │ (OPENROUTER)     │
│ ┌──────────────┐ │ │ ┌──────────────┐ │ │ ┌──────────────┐ │
│ │ ApiKeyState  │ │ │ │ ApiKeyState  │ │ │ │ ApiKeyState  │ │
│ │ - keyConfig  │ │ │ │ - keyConfig  │ │ │ │ - keyConfig  │ │
│ │ - cooldown   │ │ │ │ - cooldown   │ │ │ │ - cooldown   │ │
│ │ - stats      │ │ │ │ - stats      │ │ │ │ - stats      │ │
│ └──────────────┘ │ │ └──────────────┘ │ │ └──────────────┘ │
│ │ ApiKeyState  │ │ │                  │ │                  │
│ └──────────────┘ │ │                  │ │                  │
│ Round-robin idx  │ │ Round-robin idx  │ │ Round-robin idx  │
└──────────────────┘ └──────────────────┘ └──────────────────┘
              │               │               │
              └───────────────┼───────────────┘
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                      ChatModelFactory                            │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │  ConcurrentHashMap<String, ChatClient> clientCache      │    │
│  │  - getOrCreateClient(AiProviderKey) → lazy create       │    │
│  │  - evictClient(keyId) → remove on key update/delete     │    │
│  └─────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                        PostgreSQL                                │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │  ai_provider_keys table                                 │    │
│  │  - id, provider, label, api_key_enc (AES-256)          │    │
│  │  - base_url, endpoint, deployment_name                  │    │
│  │  - enabled, priority                                    │    │
│  │  - runtime stats (requests, tokens, errors)             │    │
│  └─────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────┘
```

---

## Part 1: Database Layer

### 1.1 Flyway Migration

**File**: `be-legal-case/src/main/resources/db/migration/V7_25__Create_AI_Provider_Keys.sql`

```sql
CREATE TABLE ai_provider_keys (
    id            VARCHAR(36)  PRIMARY KEY,
    provider      VARCHAR(20)  NOT NULL,  -- OPENAI, AZURE_OPENAI, OPENROUTER
    label         VARCHAR(100) NOT NULL,
    api_key_enc   TEXT         NOT NULL,  -- AES-256 encrypted
    base_url      VARCHAR(500),           -- for OPENAI/OPENROUTER
    endpoint      VARCHAR(500),           -- for AZURE_OPENAI
    deployment_name VARCHAR(100),         -- for AZURE_OPENAI
    enabled       BOOLEAN      NOT NULL DEFAULT true,
    priority      INT          NOT NULL DEFAULT 0,  -- lower = higher priority

    -- Runtime stats (updated by app, not by user)
    total_requests    BIGINT   NOT NULL DEFAULT 0,
    total_tokens      BIGINT   NOT NULL DEFAULT 0,
    total_errors      BIGINT   NOT NULL DEFAULT 0,
    last_used_at      TIMESTAMP,
    last_error_at     TIMESTAMP,
    last_error_message TEXT,

    -- Audit
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    created_by    VARCHAR(255),
    updated_by    VARCHAR(255),

    CONSTRAINT uq_provider_label UNIQUE (provider, label)
);

CREATE INDEX idx_ai_provider_keys_provider_enabled
    ON ai_provider_keys(provider, enabled);
```

### 1.2 Entity

**File**: `be-legal-case/src/main/java/com/cosxai/legalcase/domain/ai/AiProviderKey.java`

- Extends `BaseAuditableEntity`
- `@Table(name = "ai_provider_keys")`
- `apiKeyEnc` field uses `@Convert(converter = AesEncryptionConverter.class)`
- `provider` field uses `@Enumerated(EnumType.STRING)` with existing `AIProvider` enum

### 1.3 JPA Converter

**File**: `be-legal-case/src/main/java/com/cosxai/legalcase/util/AesEncryptionConverter.java`

- Implements `AttributeConverter<String, String>`
- AES-256-GCM encryption/decryption
- Key from `${app.ai.encryption-key}` environment variable
- `convertToDatabaseColumn()`: plaintext → encrypted
- `convertToEntityAttribute()`: encrypted → plaintext

### 1.4 Repository

**File**: `be-legal-case/src/main/java/com/cosxai/legalcase/repository/AiProviderKeyRepository.java`

```java
public interface AiProviderKeyRepository extends JpaRepository<AiProviderKey, String> {
    List<AiProviderKey> findByProviderAndEnabledTrueOrderByPriorityAsc(AIProvider provider);
    List<AiProviderKey> findByEnabledTrueOrderByProviderAscPriorityAsc();
    Optional<AiProviderKey> findByProviderAndLabel(AIProvider provider, String label);
}
```

---

## Part 2: Load Balancer Core

**Package**: `com.cosxai.legalcase.service.ai.loadbalancer`

### 2.1 ApiKeyState.java (~60 lines)

Thread-safe per-key runtime state (in-memory only):

```java
public class ApiKeyState {
    private final AiProviderKey keyConfig;
    private final AtomicReference<Instant> rateLimitedUntil = new AtomicReference<>();
    private final AtomicLong requestCount = new AtomicLong(0);
    private final AtomicLong failureCount = new AtomicLong(0);

    public boolean isAvailable() { /* checks cooldown expiry */ }
    public void markRateLimited(Duration cooldown) { /* sets cooldown */ }
}
```

### 2.2 ProviderKeyPool.java (~120 lines)

Manages keys for ONE provider:

```java
public class ProviderKeyPool {
    private final List<ApiKeyState> keys;  // immutable, ordered by priority
    private final AtomicInteger roundRobinIndex = new AtomicInteger(0);

    public ApiKeyState selectKey() { /* round-robin scan, skip rate-limited */ }
    public void markKeyRateLimited(String keyId, Duration cooldown) { /* ... */ }
    public void refreshKeys(List<AiProviderKey> newKeys) { /* ... */ }
}
```

### 2.3 LoadBalancedClient.java (~10 lines)

```java
public record LoadBalancedClient(ChatClient client, String keyId, AIProvider provider) {}
```

### 2.4 AllKeysRateLimitedException.java (~20 lines)

Custom exception with `earliestAvailable` timestamp and `provider`.

### 2.5 ChatModelFactory.java (~150 lines)

```java
@Component
public class ChatModelFactory {
    private final ConcurrentHashMap<String, ChatClient> clientCache = new ConcurrentHashMap<>();

    public ChatClient getOrCreateClient(AiProviderKey entry) { /* lazy creates */ }
    public void evictClient(String keyId) { /* removes from cache */ }
}
```

### 2.6 MultiKeyLoadBalancerService.java (~130 lines)

Orchestrator:

```java
@Service
public class MultiKeyLoadBalancerService {
    private final Map<AIProvider, ProviderKeyPool> pools;

    @PostConstruct
    public void init() { /* loads keys from DB, builds pools */ }

    public LoadBalancedClient getClient(AIProvider provider) { /* delegates */ }
    public void reportRateLimited(String keyId, AIProvider provider, Duration cooldown) { /* ... */ }

    @Scheduled(fixedRate = 300_000)
    public void refreshKeys() { /* reloads from DB every 5 min */ }

    public boolean isEnabled() { /* checks config */ }
}
```

---

## Part 3: REST API

**Package**: `com.cosxai.legalcase.controller.ai`

### 3.1 AiProviderKeyController.java

Under `/api/legalcase/ai-keys`, secured with `@PreAuthorize("hasRole('ADMIN')")`:

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/` | List all keys (api_key masked to last 4 chars) |
| `GET` | `/{id}` | Get key detail (masked) |
| `POST` | `/` | Create new key |
| `PUT` | `/{id}` | Update key (re-encrypt if key changed) |
| `DELETE` | `/{id}` | Delete key (evict from cache) |
| `POST` | `/refresh` | Force cache refresh |
| `GET` | `/status` | Pool status per provider (available/cooldown/total keys) |

### 3.2 DTOs

**AiProviderKeyRequest.java**:
```java
public record AiProviderKeyRequest(
    @NotNull AIProvider provider,
    @NotBlank String label,
    @NotBlank String apiKey,
    String baseUrl,
    String endpoint,
    String deploymentName,
    int priority
) {}
```

**AiProviderKeyResponse.java**:
- API key masked: `sk-...xxxx`
- Includes runtime stats

### 3.3 AiProviderKeyService.java

CRUD operations + cache coordination with `MultiKeyLoadBalancerService.refreshKeys()`.

---

## Part 4: Integration with Existing Code

### 4.1 ChatClientFactory.java (Modify)

```java
public ChatClient getClient(AIModel model) {
    if (loadBalancer != null && loadBalancer.isEnabled()) {
        return loadBalancer.getClient(model.getProvider()).client();
    }
    // existing single-key fallback unchanged
    return switch (model.getProvider()) { ... };
}

// NEW method for key tracking
public LoadBalancedClient getLoadBalancedClient(AIModel model) {
    if (loadBalancer != null && loadBalancer.isEnabled()) {
        return loadBalancer.getClient(model.getProvider());
    }
    return null;
}
```

### 4.2 UnifiedAIExecutor.java (Modify)

Add 429 detection + retry:
1. Capture `LoadBalancedClient` in execution context
2. In catch block: detect 429 error → `loadBalancer.reportRateLimited()` → retry with next key
3. Single retry attempt (no recursion)

### 4.3 application.yaml (Add config)

```yaml
app:
  ai:
    encryption-key: ${AI_ENCRYPTION_KEY:default-dev-key-change-in-prod}
    multi-key:
      enabled: ${AI_MULTI_KEY_ENABLED:false}
      default-cooldown-seconds: ${AI_MULTI_KEY_COOLDOWN:60}
```

---

## Implementation Order

| # | File | Type | ~Lines |
|---|------|------|--------|
| 1 | `V7_25__Create_AI_Provider_Keys.sql` | Migration | 35 |
| 2 | `AesEncryptionConverter.java` | Converter | 80 |
| 3 | `AiProviderKey.java` | Entity | 100 |
| 4 | `AiProviderKeyRepository.java` | Repository | 15 |
| 5 | `ApiKeyState.java` | Domain | 60 |
| 6 | `ProviderKeyPool.java` | Domain | 120 |
| 7 | `LoadBalancedClient.java` | Record | 10 |
| 8 | `AllKeysRateLimitedException.java` | Exception | 20 |
| 9 | `ChatModelFactory.java` | Service | 150 |
| 10 | `MultiKeyLoadBalancerService.java` | Service | 130 |
| 11 | `AiProviderKeyRequest.java` | DTO | 15 |
| 12 | `AiProviderKeyResponse.java` | DTO | 40 |
| 13 | `AiProviderKeyService.java` | Service | 100 |
| 14 | `AiProviderKeyController.java` | Controller | 80 |
| 15 | `ChatClientFactory.java` | Modify | +30 |
| 16 | `UnifiedAIExecutor.java` | Modify | +50 |
| 17 | `application.yaml` | Config | +10 |
| 18 | Unit tests | Test | 200+ |

**Total**: ~1,200 lines of new code

---

## Files to Create

```
be-legal-case/src/main/
├── java/com/cosxai/legalcase/
│   ├── domain/ai/
│   │   └── AiProviderKey.java
│   ├── repository/
│   │   └── AiProviderKeyRepository.java
│   ├── service/ai/loadbalancer/
│   │   ├── ApiKeyState.java
│   │   ├── ProviderKeyPool.java
│   │   ├── LoadBalancedClient.java
│   │   ├── AllKeysRateLimitedException.java
│   │   ├── ChatModelFactory.java
│   │   └── MultiKeyLoadBalancerService.java
│   ├── dto/ai/
│   │   ├── AiProviderKeyRequest.java
│   │   └── AiProviderKeyResponse.java
│   ├── controller/ai/
│   │   └── AiProviderKeyController.java
│   └── util/
│       └── AesEncryptionConverter.java
└── resources/db/migration/
    └── V7_25__Create_AI_Provider_Keys.sql
```

---

## Files to Modify

| File | Changes |
|------|---------|
| `ChatClientFactory.java` | Add loadBalancer integration |
| `UnifiedAIExecutor.java` | Add 429 detection + retry |
| `application.yaml` | Add multi-key config section |

---

## Verification Checklist

- [ ] `mvn clean compile -pl be-legal-case -am` — build passes
- [ ] `mvn test -pl be-legal-case` — all tests pass
- [ ] Insert 2 OpenAI keys via REST API → verify round-robin in logs
- [ ] Insert 1 invalid key + 1 valid key → verify failover on 429
- [ ] `app.ai.multi-key.enabled=false` → zero behavior change
- [ ] `DELETE /api/legalcase/ai-keys/{id}` → verify eviction from cache
- [ ] `GET /api/legalcase/ai-keys/status` → shows pool health

---

## Security Considerations

1. **Encryption Key**: Must be 32 bytes for AES-256. Use strong random key in production.
2. **API Key Masking**: Never return full API key in responses.
3. **Admin Only**: All endpoints require ADMIN role.
4. **Audit Trail**: All changes tracked via `BaseAuditableEntity`.

---

## Rollback Plan

1. Set `app.ai.multi-key.enabled=false` — immediate fallback to single-key mode
2. No schema changes to existing tables
3. New table can be dropped if needed: `DROP TABLE ai_provider_keys;`

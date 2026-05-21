# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Legal case management service for UK immigration lawyers with AI-native document processing. Part of the COSX AI multi-service platform (`be-dev-workspace/`). Uses "prompt-oriented programming" where business logic is configured through manageable prompt templates. Dual-licensed (AGPL-3.0 + Commercial).

## Technology Stack

- **Java 23** with Spring Boot 3.4.1, virtual threads enabled
- **PostgreSQL** with Flyway migrations (schema: `legalcase`)
- **Redis** for caching and distributed locking (Redisson)
- **Spring AI 1.0.0** with OpenAI/Azure OpenAI support, AI Gateway (LiteLLM) optional
- **OpenTelemetry** with Langfuse for AI observability
- **MCP Server** for agent orchestrator integration (V2 architecture)
- **Spring Cloud**: OpenFeign clients, Resilience4j circuit breakers, Consul discovery
- **Formatting**: Spring Java Format 0.0.42 (enforced via maven plugin)

## Development Commands

```bash
# Build
mvn clean compile
mvn clean install

# Run (requires infrastructure: PostgreSQL, Redis, OAuth2 server)
mvn spring-boot:run

# Build with dependencies from parent workspace
cd .. && mvn clean install -pl be-legal-case -am

# Start infrastructure (from parent workspace)
cd .. && make infra-start

# Run all tests
mvn test

# Run single test class
mvn test -Dtest=ProfileServiceImplTest

# Run single test method
mvn test -Dtest=ProfileServiceImplTest#shouldCreateUser_WhenValidRequest

# Format check (Spring Java Format - runs during verify phase)
mvn spring-javaformat:validate

# Auto-format code
mvn spring-javaformat:apply

# Run tests with coverage report
mvn test jacoco:report
```

## Architecture

### Document Processing Pipeline

Node-based workflow orchestrated by `DocumentProcessingWorkflow`. Each node implements `ProcessingNode` interface with `getOrder()` for pipeline ordering:

```
Order 1: PreprocessingNode            → PDF to images, text extraction, chunking
Order 2: SchemaMatchingNode           → Route pages to visa schemas via x-docTypes
Order 3: TypedOcrProcessingNode       → Schema-guided OCR extraction (parallel, quality-assessed)
Order 4: ValidationNode               → Legal rule validation (CRITICAL_ONLY mode)
Order 5: ProfileConsolidationNode     → Merge extracted data into profile
Order 6: PostConsolidationCleanupNode → Deactivate old docs (AFTER consolidation success)
```

Key design: Deduplication happens AFTER successful consolidation for data safety.

**Workflow node pattern**: All nodes extend `AbstractWorkflowNode` which provides a template method `processWithCompleteManagement()` that handles status transitions, error management, and metadata utilities. Nodes override `doProcess()` for their specific logic. Status configuration uses a fluent `ProcessingConfiguration.Builder`.

### AI Service Architecture

AI calls flow through a layered architecture:

```
SpringAIService.newRequest()  →  AIRequestBuilder (fluent builder)
  → .forModel() / .systemMessage() / .userPrompt() / .attachments() / .structuredOutput()
  → .build()  →  AIRequest
  → AIExecutionService  →  ChatClientResolver (OpenAI/Azure)
                         →  Rate limiting (RPS/RPM/TPM)
                         →  Multi-key load balancing (AES-256 encrypted)
```

- Structured output: Native OpenAI mode + prompt injection fallback
- TOON encoding for large schemas (>32KB threshold)
- AI Gateway (LiteLLM) support via `app.ai.gateway.enabled`

### Schema System

Visa form schemas in `src/main/resources/schemas/`:
- `visaForms/` - Complete visa application schemas (SkilledWorker, Naturalisation, Visitor, PartnerInUK, PartnerOutsideUK)
- `molecules/` - Reusable schema components (Address, Employment, Finance, Biometrics, etc.)
- `common/` - Shared definitions

Key classes: `VisaProfileSchemaRegistry` loads/caches schemas, `SchemaDocTypeResolver` maps document types to schema sections via `x-docTypes` annotations, `JsonSchemaValidator` validates against schemas. Section-based strategy enabled by default.

### Event-Driven Processing

Dual-event architecture for SSE real-time updates:
- **SseNotifiableEvent**: Status notifications (simple Map format)
- **ConversationEvent**: Rich content delivery (`ConversationMessageResponse`)

SSE progress stages: `ocrProcessingCompleted` (33%) → `validationCompleted` (66%) → `profileConsolidationCompleted` (100%)

Stream handlers implement `ConversationStreamHandler` interface, auto-wired by `ConversationMessageType` (strategy pattern).

### V2 Agent Architecture

MCP Server exposes Java services as tools for the Python-based agent orchestrator:
- `DocumentTools`, `ProfileTools`, `SchemaTools`, `ValidationTools`, `PromptTools`, `MrzTools`
- Configuration: `spring.ai.mcp.server.enabled=true`

### Multi-Tenant Model

- `BaseMultiTenantEntity` extends `BaseAuditableEntity` + workspaceId
- `WorkspaceContextInterceptor` validates workspace context on every request (via `X-Workspace-Id` header)
- `WorkspaceAwareRepository` base repository pattern auto-filters by workspace

### Key Domain Entities

```
LegalCase (root aggregate)
  ├─ Profile (1:1) - Consolidated visa data, completion %, quality score
  ├─ CaseDocument (1:N) - Status: UPLOADED → OCR_PROCESSING → OCR_COMPLETED → VALIDATION_COMPLETED
  ├─ DocumentGroup (1:N) - Groups documents for batch processing
  │   └─ DocumentPage (1:N) - Individual pages with classification metadata
  ├─ ConversationMessage (1:N) - SSE updates
  ├─ LegalValidationResult (1:N)
  └─ CaseActivity (1:N) - Audit trail
```

`DocumentContext` uses `TransmittableThreadLocal` for thread-isolated processing state (extractedData, metadata, errors) with shared batch coordination via atomic operations.

## Code Patterns

- **Interface-based services**: `ProfileService` → `ProfileServiceImpl`
- **Records for DTOs**: Request/response DTOs as Java records with `@Valid` annotations
- **Distributed locking**: `@DistributedLock` annotation (Redisson) for group processing
- **Prompt-oriented programming**: `PromptTemplate` entities (UNIFIED vs SPLIT structure) with dynamic parameter substitution
- **Parallel processing**: `ParallelExecutor` uses virtual threads with rate limiting
- **JSON storage**: `@Type(JsonType.class)` via Hypersistence Utils for JSONB columns

## Database

- Flyway migrations in `src/main/resources/db/migration/V*.sql` (currently at V7_34)
- Migration naming: `V{major}_{minor}__{description}.sql`
- All entities extend `BaseAuditableEntity` (createdAt, updatedAt, createdBy, updatedBy)
- Soft delete via `BaseLogicalDeleteEntity` (isDeleted flag)
- H2 used for tests (no Testcontainers)

## Configuration

### Required Environment Variables

```bash
POSTGRES_HOST, POSTGRES_PORT, POSTGRES_DB, POSTGRES_USER, POSTGRES_PASSWORD
REDIS_HOST, REDIS_PORT, REDIS_PASSWORD
OPENAI_API_KEY  # or AZURE_OPENAI_API_KEY + AZURE_OPENAI_ENDPOINT
AUTH_SERVER     # OAuth2 issuer URI
```

### Optional Configuration

```bash
AI_GATEWAY_ENABLED=true              # LiteLLM proxy
AI_GATEWAY_URL, AI_GATEWAY_API_KEY
AI_ENCRYPTION_KEY                    # AES key for local API key storage
AGENT_ORCHESTRATOR_URL=http://localhost:8090
AGENT_ORCHESTRATOR_ENABLED=true
MCP_SERVER_ENABLED=true
OTEL_SDK_DISABLED=false              # OpenTelemetry/Langfuse
LANGFUSE_PUBLIC_KEY, LANGFUSE_SECRET_KEY, LANGFUSE_AUTH_HEADER
```

## API Endpoints

- **Health**: `GET /health`
- **Swagger UI**: `/api/legalcase/swagger-ui.html`
- **Prompt Management UI**: `/prompt-management.html`
- **Legal Case Manager**: `/legal-case-manager.html`

## Language Requirements

**STRICT ENGLISH-ONLY POLICY**: All code comments, documentation, configs, commit messages, logs, and variable names must be in English. No Chinese characters in technical contexts.
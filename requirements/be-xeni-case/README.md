<p align="center">
  <strong>be-legal-case</strong>
</p>

<p align="center">
  AI-Native Legal Case Management Service
</p>

<p align="center">
  <a href="#"><img src="https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white" alt="Java 25"></a>
  <a href="#"><img src="https://img.shields.io/badge/Spring%20Boot-3.5.7-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot 3.5.7"></a>
  <a href="#"><img src="https://img.shields.io/badge/Spring%20AI-1.1.2-6DB33F?logo=spring&logoColor=white" alt="Spring AI 1.1.2"></a>
  <a href="#"><img src="https://img.shields.io/badge/PostgreSQL-16+-336791?logo=postgresql&logoColor=white" alt="PostgreSQL"></a>
  <a href="#"><img src="https://img.shields.io/badge/Redis-7+-DC382D?logo=redis&logoColor=white" alt="Redis"></a>
  <a href="#"><img src="https://img.shields.io/badge/License-AGPL--3.0%20%2F%20Commercial-blue" alt="License"></a>
  <a href="#"><img src="https://img.shields.io/badge/Version-1.0.7-informational" alt="Version"></a>
</p>

---

## Overview

**be-legal-case** is the core business module of the [COSX AI](https://cosxai.com) platform — an AI-native legal case management service purpose-built for UK immigration law firms. It combines structured document processing, hybrid AI workflow orchestration, and schema-driven profile management to automate the end-to-end lifecycle of immigration cases.

The service leverages **prompt-oriented programming** principles: business logic is expressed through configurable prompt templates, JSON schemas define data contracts, and AI models handle extraction, classification, validation, and consolidation — all orchestrated through a composable workflow engine.

## Key Features

### 📋 Case Management
- Full lifecycle management for immigration cases (creation → document upload → processing → review → submission)
- Multi-tenant workspace isolation with row-level security (RLS)
- Role-based access control with OAuth2/JWT resource server
- Case activity tracking, timeline, and audit logging
- Admin dashboard with cross-workspace case statistics

### 🤖 AI-Powered Document Processing
- **Vision-based OCR**: PDF pages converted to images for AI vision model extraction (GPT-4o / Azure OpenAI)
- **Typed OCR with JSON Schema**: Structured data extraction guided by document-type-specific schemas
- **Page-level classification**: Automatic identification of document types across multi-page uploads (passport, bank statement, utility bill, etc.)
- **MRZ correction**: Machine-Readable Zone parsing and error correction for passports
- **Multi-format support**: PDF, Word (DOCX/DOC), Excel (XLSX/XLS), TIFF, JPEG2000, WebP, and email (MIME/EML)
- **Text chunking**: Intelligent splitting of large electronic documents for LLM processing

### 🔄 Hybrid Workflow Engine
- Composable node-based workflow architecture (`DocumentWorkflow` → `ProcessingNode` chain)
- Built-in workflows: `DocumentProcessingWorkflow`, `GroupProcessingWorkflow`, `PassportDirectWorkflow`, `CaseNoteDirectWorkflow`, `IssueResolutionWorkflow`
- Workflow nodes: `PreprocessingNode` → `OcrProcessingNode` → `SchemaMatchingNode` → `ValidationNode` → `ProfileConsolidationNode` → `PostConsolidationCleanupNode`
- Parallel group processing with configurable concurrency and rate limiting
- Pre-classification pipeline with chunked batch processing for high-volume uploads (200+ files)

### 📄 Schema-Driven Profile System
- **Visa Profile Schema Registry**: Composable JSON schemas for UK visa types (Visitor, Skilled Worker, Partner, Naturalisation)
- **Molecule architecture**: Reusable schema components (Employment, Travel History, Biometrics, Convictions, etc.)
- **AI-driven profile consolidation**: Multi-document data merged into a unified applicant profile
- **Conditional field processing**: Dynamic schema evaluation with expression handlers (arithmetic, date calculation, template substitution)
- **Schema expression evaluator**: Computed fields via `x-compute` annotations

### ✅ Legal Validation Engine
- Configurable legal rules with category-based organization
- Cross-document validation (e.g., passport dates vs. travel history)
- AI-powered validation with context engineering for UK immigration rules
- Validation issue management (severity levels, ignore/deactivate, resolution tracking)
- Comprehensive / Fast / Critical-only validation modes

### 💬 Real-Time Streaming & Conversations
- SSE (Server-Sent Events) for real-time processing status updates
- Conversational AI interface per case (streaming responses)
- Multiple conversation types: file processing, email drafts, document summaries, auto-fill, pre-classification, confirm-and-process
- Stream connection management with per-type timeout configuration

### 📧 Communication & Templates
- Email draft generation via AI with thread context
- Handlebars template rendering for structured outputs
- Email MIME parsing for document extraction from attachments
- Thymeleaf templates for server-rendered views

### 🔌 Platform Integration
- **Spring Cloud Consul** service discovery
- **OpenFeign** clients for microservice communication (Storage, Messaging, Workspace, Intelligence, Extension Management)
- **Resilience4j** circuit breaker for fault tolerance
- **Redis MQ** (Redisson) for async event processing
- **Distributed locking** via Redis for concurrent processing safety
- **WebSocket** support for bi-directional communication

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        API Layer (REST)                         │
│  CaseController │ ProfileController │ DocumentGroupController   │
│  ConversationStreamController │ AdminCasesController │ ...      │
├─────────────────────────────────────────────────────────────────┤
│                    Stream Handlers (SSE)                         │
│  PreClassify │ ConfirmProcess │ AutoFill │ EmailDraft │ ...     │
├─────────────────────────────────────────────────────────────────┤
│                   Workflow Engine (Hybrid)                       │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────────┐   │
│  │Preprocess│→ │  OCR /   │→ │ Schema   │→ │ Validation / │   │
│  │  Node    │  │Vision AI │  │ Matching │  │Consolidation │   │
│  └──────────┘  └──────────┘  └──────────┘  └──────────────┘   │
├─────────────────────────────────────────────────────────────────┤
│                    AI Execution Layer                            │
│  UnifiedAIExecutor │ ChatClientResolver │ WorkspaceAiPolicy     │
│  Structured Outputs │ TOON Compression │ Token Usage Tracking   │
├─────────────────────────────────────────────────────────────────┤
│                     Domain & Persistence                        │
│  LegalCase │ Profile │ DocumentGroup │ DocumentPage │ LegalRule │
│  PostgreSQL (Flyway) │ Redis │ JPA/Hibernate │ Hypersistence   │
├─────────────────────────────────────────────────────────────────┤
│                   Infrastructure & Security                     │
│  OAuth2 Resource Server │ Consul Discovery │ Resilience4j       │
│  Distributed Locks │ Redis MQ │ Virtual Threads (JDK 25)       │
└─────────────────────────────────────────────────────────────────┘
```

## Tech Stack

| Category | Technology |
|---|---|
| **Language** | Java 25 (Virtual Threads enabled) |
| **Framework** | Spring Boot 3.5.7, Spring Cloud |
| **AI Integration** | Spring AI 1.1.2 (OpenAI, Azure OpenAI) |
| **Database** | PostgreSQL 16+ with Flyway migrations (101 migrations) |
| **Caching / MQ** | Redis 7+ (Lettuce + Redisson) |
| **Document Processing** | Apache PDFBox, Apache POI 5.3, Apache Tika, docx4j 11.5, TwelveMonkeys ImageIO |
| **Schema Validation** | json-schema-validator 1.5.9, TOON compression |
| **Template Engine** | Handlebars (prompts), Thymeleaf (views) |
| **Service Discovery** | HashiCorp Consul |
| **API Docs** | SpringDoc OpenAPI (Swagger UI) |
| **Security** | OAuth2 Resource Server, JWT, LDAP, AES-256 encryption |
| **Resilience** | Resilience4j Circuit Breaker, distributed locks |
| **Build** | Maven 3.9+, Spring Java Format |
| **Container** | Multi-stage Docker (Eclipse Temurin 25 JRE Alpine) |
| **CI/CD** | GitHub Actions (development, testing, staging) |
| **Internationalization** | ICU4J for Unicode transliteration |

## Project Structure

```
be-legal-case/
├── src/main/java/com/cosxai/legalcase/
│   ├── annotation/          # Custom annotations (@RequireCaseRls, @WorkspaceFilter)
│   ├── aspect/              # AOP security aspects
│   ├── client/              # Feign clients (Storage, Messaging, Workspace, Intelligence)
│   ├── config/              # Configuration (AI, Redis, Security, JPA, MQ, Streaming)
│   ├── controller/          # REST controllers (15 controllers)
│   ├── domain/              # JPA entities (LegalCase, Profile, DocumentGroup, etc.)
│   ├── dto/                 # Request/Response DTOs
│   ├── enums/               # Business enumerations (VisaType, CaseStatus, etc.)
│   ├── exception/           # Custom exceptions
│   ├── interceptor/         # Security & workspace interceptors
│   ├── lock/                # Distributed lock (Redis-backed)
│   ├── repository/          # Spring Data JPA repositories
│   ├── schema/              # Visa profile schema registry & matching
│   ├── service/             # Business services
│   │   ├── ai/              # AI execution (UnifiedAIExecutor, ChatClientResolver, policies)
│   │   ├── event/           # Event listeners (email, storage, workspace events)
│   │   ├── grouping/        # Document grouping rules (passport, bank statement, etc.)
│   │   ├── legal/           # Legal validation engine & knowledge retrieval
│   │   ├── prompt/          # Prompt template management & execution
│   │   ├── stream/          # SSE stream handlers (PreClassify, ConfirmProcess, etc.)
│   │   ├── workflow/        # Hybrid workflow engine
│   │   │   ├── impl/        # Workflow implementations
│   │   │   └── node/        # Processing nodes (OCR, classification, consolidation)
│   │   └── ...              # Case, document, profile services
│   ├── specification/       # JPA Specifications for dynamic queries
│   └── util/                # Utilities (MRZ, PDF, Email, Schema, Expression evaluators)
├── src/main/resources/
│   ├── application.yaml     # Application configuration
│   ├── db/migration/        # Flyway SQL migrations (101 files)
│   └── schemas/             # JSON schemas (46 files)
│       ├── visaForms/       # Visa-type schemas (Visitor, SkilledWorker, Partner, Naturalisation)
│       ├── molecules/       # Reusable schema components
│       └── common/          # Shared schema definitions
├── src/test/                # Test suite (106 test classes)
├── docs/                    # Architecture documentation
├── Dockerfile               # Multi-stage Docker build
├── pom.xml                  # Maven build configuration
└── VERSION                  # Current version (1.0.7)
```

**Codebase size**: ~470 source files, ~106 test classes

## API Endpoints

### Case Management
| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/cases` | Create a new legal case |
| `GET` | `/cases` | List cases for current user |
| `GET` | `/cases/{caseId}` | Get case details |
| `PUT` | `/cases/{caseId}` | Update case |
| `DELETE` | `/cases/{caseId}` | Delete case |

### Documents & Groups
| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/cases/{caseId}/documents` | Upload documents |
| `GET` | `/cases/{caseId}/documents` | List case documents |
| `GET` | `/cases/{caseId}/document-groups` | List document groups |
| `POST` | `/cases/{caseId}/document-groups/combine` | Combine document groups |

### Profile
| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/cases/{caseId}/profile` | Get applicant profile |
| `GET` | `/cases/{caseId}/profile/schema` | Get profile JSON schema |
| `PUT` | `/cases/{caseId}/profile/fields/{fieldPath}` | Update specific field |
| `POST` | `/cases/{caseId}/profile/data` | Bulk update profile data |

### Conversation & Streaming
| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/cases/{caseId}/conversation` | Start SSE conversation stream |
| `GET` | `/cases/{caseId}/activities` | Get case activity timeline |

### Validation
| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/cases/{caseId}/validation-issues` | List validation issues |
| `POST` | `/cases/{caseId}/validation-issues/deactivate` | Deactivate issues |

### Admin & Internal
| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/admin/cases` | Admin case listing |
| `GET` | `/admin/cases/dashboard-metrics` | Dashboard statistics |
| `GET` | `/internal/cases` | Internal service API |

### Legal Rules & Prompts
| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/legal-rules` | List legal rules |
| `GET` | `/prompts/templates` | List prompt templates |
| `POST` | `/prompts/executions` | Execute a prompt |

### API Documentation
- Swagger UI: `/api/legalcase/swagger-ui.html`
- OpenAPI JSON: `/api/legalcase/v3/api-docs`

## AI Integration

### Supported Providers

The service supports multiple AI providers through Spring AI:

- **OpenAI** (GPT-4o, GPT-4, GPT-4o-mini) — primary provider
- **Azure OpenAI** — enterprise deployment support
- **AI Gateway (LiteLLM)** — centralized routing, load balancing, and key management

### Structured Outputs

Two modes for ensuring JSON schema compliance from LLM responses:

1. **Native Mode** (`AI_STRUCTURED_OUTPUTS_NATIVE=true`): Uses OpenAI's native `response_format` with strict schema validation for 100% compliance
2. **Prompt Injection Mode**: Schema injected into prompt text with TOON compression for large schemas (saves 30-40% tokens)

Both modes include automatic JSON repair, retry logic, and response validation against the target schema.

### Rate Limiting & Load Balancing

- Triple rate limiting: RPS + RPM + TPM (requests per second/minute + tokens per minute)
- Request queuing with configurable max wait time
- Multi-key load balancing with automatic cooldown on 429 errors
- Per-workspace AI policy enforcement

### Token Usage Tracking

All AI executions are tracked with:
- Prompt/completion token counts
- Cost estimation per model
- Execution metadata (model, latency, schema hash)
- Workspace-level usage aggregation

## Getting Started

### Prerequisites

- **JDK 25+** (Virtual Threads support required)
- **Maven 3.9+**
- **PostgreSQL 16+**
- **Redis 7+**
- **HashiCorp Consul** (service discovery)

### Local Development

1. **Clone the repository**
   ```bash
   git clone git@github.com:cosxai/be-legal-case.git
   cd be-legal-case
   ```

2. **Configure environment** — create a `.env` file:
   ```bash
   cp .env.example .env
   # Edit with your local settings
   ```

3. **Build**
   ```bash
   mvn clean package -DskipTests
   ```

4. **Run**
   ```bash
   mvn spring-boot:run
   ```

5. **Verify**
   ```bash
   curl http://localhost:8087/health
   # {"status":"UP"}
   ```

### Docker

```bash
docker build \
  --build-arg GITHUB_USER=<user> \
  --build-arg GITHUB_TOKEN=<token> \
  --build-arg VERSION=$(cat VERSION) \
  -t be-legal-case:latest .

docker run -p 8087:8080 \
  --env-file .env \
  be-legal-case:latest
```

## Environment Variables

### Required

| Variable | Description |
|----------|-------------|
| `POSTGRES_HOST` | PostgreSQL host |
| `POSTGRES_PORT` | PostgreSQL port |
| `POSTGRES_DB` | Database name |
| `POSTGRES_USER` | Database user |
| `POSTGRES_PASSWORD` | Database password |
| `REDIS_HOST` | Redis host |
| `REDIS_PORT` | Redis port |
| `CONSUL_HOST` | Consul host |
| `CONSUL_PORT` | Consul port |
| `CONSUL_DISCOVERY_HOSTNAME` | Service discovery hostname |

### AI Configuration

| Variable | Default | Description |
|----------|---------|-------------|
| `AI_GATEWAY_ENABLED` | `true` | Enable AI Gateway (LiteLLM) routing |
| `AI_GATEWAY_URL` | — | AI Gateway base URL |
| `AI_GATEWAY_API_KEY` | — | AI Gateway API key |
| `OPENAI_API_KEY` | — | Direct OpenAI API key |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | OpenAI base URL |
| `AZURE_OPENAI_API_KEY` | — | Azure OpenAI API key |
| `AZURE_OPENAI_ENDPOINT` | — | Azure OpenAI endpoint |
| `AI_ENCRYPTION_KEY` | — | AES-256 key for API key storage |
| `AI_STRUCTURED_OUTPUTS_NATIVE` | `false` | Enable native structured outputs |
| `AI_RATE_LIMIT_RPM` | `750` | Max requests per minute |
| `AI_RATE_LIMIT_RPS` | `15` | Max requests per second |
| `AI_RATE_LIMIT_TPM` | `750000` | Max tokens per minute |

### Document Processing

| Variable | Default | Description |
|----------|---------|-------------|
| `PDF_IMAGE_DPI` | `250` | DPI for PDF → image conversion |
| `PDF_MAX_PAGES` | `20` | Max pages per PDF |
| `TEXT_CHUNKING_ENABLED` | `true` | Enable text chunking |
| `TEXT_MAX_LENGTH` | `5000` | Text length threshold for chunking |
| `OCR_CHUNK_ENABLED` | `true` | Enable OCR chunk processing |

### Processing & Concurrency

| Variable | Default | Description |
|----------|---------|-------------|
| `GROUP_PROCESSING_PARALLELISM` | `5` | Max concurrent group tasks |
| `PRECLASSIFY_EXTRACTION_PARALLELISM` | `8` | Page extraction parallelism |
| `PRECLASSIFY_CLASSIFICATION_PARALLELISM` | `5` | LLM classification parallelism |
| `PRECLASSIFY_CLASSIFICATION_BATCH_SIZE` | `15` | Pages per classification batch |
| `STREAM_TIMEOUT_DEFAULT` | `900` | Default SSE timeout (seconds) |
| `SERVICE_PORT` | `8087` | Application server port |

## Testing

The project includes 106 test classes covering:

- **Unit tests**: Schema validation, expression evaluation, MRZ correction, email parsing, data cleaning
- **Integration tests**: Travel history classification, LLM schema rules, group processing data flow
- **E2E tests**: Group processing pipeline, case controller flows
- **Memory leak tests**: Batch context manager, SSE stream connections, processing status streamer
- **Controller tests**: Admin cases, document groups, case CRUD

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=MrzCorrectorTest

# Run with coverage
mvn test jacoco:report
```

## Documentation

Additional architecture documentation is available in the `docs/` directory:

- [AI SaaS Architecture](AI-SAAS-ARCHITECTURE.md)
- [Architecture 2.0 Roadmap](AI-SAAS-ARCHITECTURE-2.0-ROADMAP.md)
- [Multi API Key Load Balancing](MULTI_API_KEY_LOAD_BALANCING.md)

## License

This project is available under a **dual licensing model**:

- **Open Source License (AGPL-3.0)** — See [LICENSE](./LICENSE) for details.
- **Commercial License** — For proprietary/commercial use, contact [license@ginkgoo.ai](mailto:license@ginkgoo.ai).

## Contributing

We welcome contributions! Please read our [Contributing Guide](CONTRIBUTING.md) before submitting issues or pull requests. All contributors must agree to the [CLA](CLA.md).

## Code of Conduct

We adhere to our [Code of Conduct](CODE_OF_CONDUCT.md) to foster a welcoming and inclusive community.

---

<p align="center">
  © 2025 Ginkgo Innovations (UK) Limited · <a href="https://ginkgoo.ai">ginkgoo.ai</a>
</p>

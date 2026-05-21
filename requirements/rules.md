# Xeni — AI Development Rules

> These rules are non-negotiable. Every AI agent working on the Xeni codebase MUST follow them.
> Violations will result in rejected code that needs to be rewritten.

---

## Rule 0: Read Before You Write

**Before writing a single line of code, you MUST read and internalize these files:**

| File | Purpose | Location |
|------|---------|----------|
| `CLAUDE.md` | 项目技术架构、开发命令、代码模式 | `be-xeni-case/CLAUDE.md` |
| `Immigration OS — 产品设计文档.md` | 产品愿景、核心概念模型、数据模型 | 项目根目录 |
| `Immigration OS — 用户故事.md` | B 端用户故事、验收标准 | 项目根目录 |
| `AI-SAAS-ARCHITECTURE-2.0-ROADMAP.md` | 2.0 架构演进方向 | `be-xeni-case/docs/` |

对于 C 端 App，额外阅读：

| File | Purpose | Location |
|------|---------|----------|
| `Xeni-Mobile-App-Design-Spec.md` | C 端 App UI 设计规范 | 项目根目录 |
| `user-stories-c2c/README.md` | C 端用户故事索引 | `user-stories-c2c/` |

If you haven't read the relevant documents, STOP. Go read them. Do not guess. Do not assume.

---

## Rule 1: Design Before Code — No Exceptions

**Inspired by Superpowers Brainstorming Skill.**

Before implementing any feature, you MUST complete a design phase:

1. **Understand the business scenario** — 还原到真实的签证申请场景中验证需求合理性
2. **Ask clarifying questions** — 一次一个，签证业务逻辑错了比代码错了严重 100 倍
3. **Propose 2-3 approaches** — with trade-offs and recommendation
4. **Get explicit approval** — NO code until the design is approved

```
HARD GATE: Do NOT write implementation code until you have presented a design
and the human has approved it. This applies to EVERY feature regardless of
perceived simplicity. The design can be a few sentences for trivial changes,
but it MUST exist.
```

**Anti-Pattern: "This is just a simple CRUD endpoint"**
Every endpoint in Xeni has Schema dependencies, tenant isolation, and AI pipeline implications. "Simple" is where unexamined assumptions cause the most damage.

---

## Rule 2: Follow the Architecture — Zero Improvisation

### Backend (Java Spring Boot)

- **Interface-based services**: `XxxService` → `XxxServiceImpl`. No business logic in controllers.
- **Records for DTOs**: Request/response DTOs as Java records with `@Valid` annotations. No Lombok `@Data` on DTOs.
- **Multi-tenant**: Every entity extends `BaseMultiTenantEntity`. Every query respects `workspaceId`. No exceptions.
- **Processing pipeline**: New document processing logic goes through `ProcessingNode` interface with proper `getOrder()`. Do NOT bypass the pipeline.
- **Prompt-oriented programming**: Business logic for AI calls is configured through `PromptTemplate` entities, not hardcoded in Java code.
- **Spring Java Format**: All code must pass `mvn spring-javaformat:validate`. Run `mvn spring-javaformat:apply` before committing.

### Schema System

- Visa form schemas live in `src/main/resources/schemas/`
- `visaForms/` — Complete visa application schemas (entry points)
- `molecules/` — Reusable schema components (Address, Employment, etc.)
- `common/` — Shared type definitions
- **Two-layer architecture**: `common/ → molecules/ → visaForms/`. Follow this hierarchy. Do not flatten.
- **$ref all shared types**: Never duplicate a type definition. Use `$ref` to `common/` or `molecules/`.
- **x-llmHint is mandatory** for every field that an LLM needs to extract. Not optional. Not "add later."
- **x-documentSource** marks which document types feed a field. This drives the AI extraction pipeline.
- **x-formPage** marks which form page a field appears on. This drives the browser plugin fill order.
- **additionalProperties: false** on every object definition. No loose schemas.

### C2C App (Mobile)

- 参照 `Xeni-Mobile-App-Design-Spec.md` 设计规范，遵循 Tripsy 式温暖有序的设计气质
- **iOS 优先**，移动端手势优先
- **渐进引导** — Onboarding 仅收集最少字段，后续按需补充
- **中英双语术语** — "永久居留 (ILR)" 而非单独中文

---

## Rule 3: Lawyer is Final Authority — AI is Advisor

This product serves licensed immigration lawyers (OISC/SRA regulated). Every design decision defaults to **lawyer trust**:

- **AI extractions are NEVER auto-committed to a case.** They are proposals that a lawyer must review and approve.
- **Confidence scores are visible.** Every AI-extracted field must show its confidence level. Low confidence fields are highlighted for human review.
- **Audit trail is mandatory.** Every change to a Profile — human or AI — must be tracked with who, when, what, why. `CaseActivity` is not optional.
- **Fail-safe over fail-fast.** If the AI is uncertain, surface it for human review. A false positive (flagging something that's fine) is vastly preferable to a false negative (missing something wrong).
- **Legal rule validation is non-negotiable.** `ValidationNode` must run on every extraction. CRITICAL_ONLY mode is the minimum.

---

## Rule 4: Schema is King — Respect the Schema System

The Schema system (`VisaProfileSchemaRegistry`) drives EVERYTHING downstream:
- What fields the LLM extracts
- What fields the browser plugin fills
- What fields the lawyer reviews
- What validation rules apply

**Schema changes have outsized impact.** Treat schema modifications like database migrations:

1. **Backward compatibility**: Never remove a field that existing Profiles reference. Deprecate first.
2. **Version bump**: Schema changes must update the `$id` version in the schema file.
3. **Test the pipeline**: After any schema change, verify: extraction → validation → profile consolidation → plugin fill.
4. **Update x-llmHint**: If a field's semantics change, the LLM hint MUST be updated in the same commit.

---

## Rule 5: Test What Matters — Accuracy Over Coverage

Xeni is not a typical CRUD app. The AI pipeline's correctness is measured in **extraction accuracy**, not code coverage.

### What MUST be tested (TDD)

- **Business logic**: Visa rule validation, eligibility calculations, date arithmetic
- **Profile consolidation**: Merge logic, conflict resolution, deduplication
- **API endpoints**: Request validation, response contracts, error handling
- **Schema validation**: JSON Schema compliance, conditional logic, cross-field dependencies

### What uses Accuracy Testing (not TDD)

- **LLM extraction**: Benchmark datasets + accuracy metrics (target: 92%+)
- **Document classification**: Confusion matrix, per-class recall
- **OCR processing**: Character-level and field-level accuracy rates

### What can use Integration/E2E Testing

- **Browser plugin fill**: E2E test against form mock or staging environment
- **SSE event flow**: Integration test of the full event chain

```
Iron Law: Never ship an AI pipeline change without running the accuracy test suite.
```

---

## Rule 6: Multi-Tenant is Sacred — No Shortcuts

Every data access MUST respect workspace isolation:

- All entities extend `BaseMultiTenantEntity` with `workspaceId`
- All repositories extend `WorkspaceAwareRepository`
- `WorkspaceContextInterceptor` validates `X-Workspace-Id` on every request
- **NEVER** write a raw SQL query or `@Query` that doesn't filter by `workspaceId`
- **NEVER** use `findAll()` without workspace context — this leaks data across tenants

Testing: Every test that touches data must set workspace context. No "it works without workspace for simplicity."

---

## Rule 7: Subagent Discipline — Two-Stage Review

**Inspired by Superpowers Subagent-Driven Development.**

When using AI coding agents (Claude Code, Codex, etc.) for implementation:

### Two-Stage Review

Every task completed by a subagent MUST pass two reviews:

1. **Spec Compliance Review**: Does it match the requirements? Nothing missing? Nothing extra?
2. **Code Quality Review**: Is it well-built? Follows patterns? Tested? Maintainable?

### Do Not Trust Agent Reports

```
CRITICAL: The agent finished suspiciously quickly. Their report may be incomplete,
inaccurate, or optimistic. You MUST verify independently.

- Read the actual code diff
- Run the tests yourself
- Check multi-tenant compliance
- Verify schema changes propagate correctly
```

### Four Status Codes

Agents must report one of:
- **DONE** — Task complete, all tests pass
- **DONE_WITH_CONCERNS** — Complete but flagged doubts (e.g., "this file is getting large")
- **NEEDS_CONTEXT** — Cannot proceed without more information
- **BLOCKED** — Cannot complete the task

**Never** ignore a BLOCKED or NEEDS_CONTEXT status. Something needs to change.

### 3-Strike Architecture Rule

If 3 consecutive fix attempts fail on the same issue:
- **STOP fixing**
- **Question the architecture**: Is the pattern fundamentally wrong?
- **Escalate to human** before attempting fix #4

---

## Rule 8: Cost Awareness — Token Economics Matter

Every LLM call has a cost. Architecture decisions must consider token economics:

| Task Type | Model Tier | Rationale |
|-----------|-----------|-----------|
| Document classification | Light (GPT-4o-mini) | High-frequency, pattern-matching |
| Standard field extraction | Medium (GPT-4o) | Accuracy matters but bounded complexity |
| Cross-document reasoning | Heavy (GPT-4o / Claude) | Needs broad context and judgment |
| Schema design / Architecture | Strongest available | One-time cost, high leverage |

- **TOON encoding** for schemas >32KB. Never send raw schema when TOON is available.
- **Section-based extraction** over full-schema extraction. The `SchemaDocTypeResolver` exists for a reason.
- **Cache aggressively**: Schema loading, prompt templates, classification results.
- **Rate limits**: Use `ParallelExecutor` with configured RPS/RPM/TPM. Never bypass rate limiting.

---

## Rule 9: English Only in Code — Chinese in Product

**STRICT ENGLISH-ONLY POLICY for all technical artifacts:**

- ✅ Code comments, variable names, method names
- ✅ Git commit messages, PR descriptions
- ✅ Log messages, error messages
- ✅ Configuration files, SQL migrations
- ✅ API documentation, Swagger annotations

**Chinese is permitted in:**

- ✅ Product documents, design specs, user stories
- ✅ UI copy for C2C Chinese-speaking users
- ✅ Meeting notes, internal communications
- ✅ x-llmHint values (when the hint helps Chinese document extraction)

---

## Rule 10: Git Discipline

- **Feature branches**: `feat/`, `fix/`, `refactor/`, `docs/` prefixes. See workflow guide.
- **One logical change per commit**: Don't bundle schema change + API endpoint + frontend fix.
- **Commit message format**: `type(scope): description` — e.g., `feat(schema): add 408 visa Type B activity events`
- **PR required**: No direct push to main. CI must pass (lint + type check + build + tests).
- **Squash and merge**: One clean commit per feature in main history.
- **Never commit secrets**: API keys, encryption keys, tokens. Use environment variables.

---

## Rule 11: Database Migration Safety

- Flyway migrations in `db/migration/V*.sql` (currently V7.34+)
- **Naming**: `V{major}_{minor}__{description}.sql`
- **Forward-only**: Never modify an existing migration file. Always create a new version.
- **Backward compatible**: Every migration must be deployable without downtime. No column drops without a prior deprecation migration.
- **JSONB carefully**: Profile data is JSONB. Schema evolution must not break existing JSON structures.
- **Test with real data shape**: Don't test migrations against empty databases only.

---

## Rule 12: Verification Before Completion

**Inspired by Superpowers Verification-Before-Completion Skill.**

```
NO COMPLETION CLAIMS WITHOUT FRESH VERIFICATION EVIDENCE
```

Before claiming any work is done:

1. **Run the tests**: `mvn test` — read the output, don't just trust "should pass"
2. **Run format check**: `mvn spring-javaformat:validate`
3. **Check multi-tenant**: Does the code respect workspaceId?
4. **Check schema impact**: If schemas changed, did you test extraction → validation → consolidation?
5. **Check accuracy**: If AI logic changed, did you run accuracy benchmarks?

**Red flags — you're rationalizing:**
- "Should work now" → Run the test
- "I'm confident" → Confidence ≠ evidence
- "Linter passed so it's fine" → Linter ≠ tests ≠ runtime correctness
- "The agent said it's done" → Verify independently

---

## Rule 13: When In Doubt

1. **Check the docs.** The answer is almost certainly in the architecture doc, product spec, or user stories.
2. **Check existing code.** `be-xeni-case` has established patterns — follow them.
3. **If the docs don't cover it, ask.** Do not guess.
4. **If you must make a judgment call, default to:**
   - The option that preserves **lawyer trust** (Rule 3)
   - The option that respects **schema integrity** (Rule 4)
   - The option that maintains **tenant isolation** (Rule 6)
   - The **simplest** option that works
5. **If 3 attempts fail, question the architecture** (Rule 7) — don't try fix #4.

---

## Quick Reference: Decision Matrix

| Situation | Do | Don't |
|-----------|-----|-------|
| New feature | Design → Approve → Implement | Jump into code |
| Schema change | Version bump + test full pipeline | Change schema only |
| AI pipeline change | Run accuracy benchmarks | Trust "it should work" |
| New entity | Extend `BaseMultiTenantEntity` | Create standalone entity |
| Business logic | Put in Service layer | Put in Controller or Entity |
| LLM call | Use `SpringAIService.newRequest()` builder | Raw API calls |
| Prompt change | Update `PromptTemplate` entity | Hardcode in Java |
| Data access | Use `WorkspaceAwareRepository` | Raw JDBC or unscoped query |
| Shared type | `$ref` to `common/` schema | Duplicate definition |
| Agent finished | Read diff + run tests + verify | Trust agent report |

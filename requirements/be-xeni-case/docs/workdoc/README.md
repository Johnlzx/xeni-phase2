# Work Documentation

This directory contains task-specific work documentation organized by date and branch name.

## Directory Structure

Each task should have its own directory following the naming convention:
```
YYYY-MM-DD-branch-name/
```

## Usage Guidelines

### When Starting a New Task

1. **Create a new branch** for your work:
   ```bash
   git checkout -b feature/add-mfa-support
   ```

2. **Create a work directory** with today's date and branch name:
   ```bash
   mkdir docs/workdoc/2025-10-28-feature-add-mfa-support
   ```

3. **Create README.md** as the main entry point:
   - Overview of the task
   - Todo checklist
   - Links to design documents
   - Implementation notes
   - Testing plan

4. **Add related documents** in the same directory:
   - Design documents
   - API specifications
   - Database schema changes
   - Configuration changes
   - Test plans

### Example Structure

```
docs/workdoc/
├── README.md (this file)
├── 2025-10-28-feature-add-mfa-support/
│   ├── README.md                    # Task overview and checklist
│   ├── design.md                    # Technical design document
│   ├── api-spec.md                  # API changes
│   └── testing-plan.md              # Testing approach
└── 2025-10-29-bugfix-token-expiry/
    ├── README.md
    └── investigation-notes.md
```

### README.md Template

Each task directory should have a README.md with:

```markdown
# Task: [Task Title]

**Branch:** `feature/task-name`
**Created:** YYYY-MM-DD
**Status:** In Progress | Review | Completed

## Overview
Brief description of what this task accomplishes.

## Todo Checklist
- [ ] Design review
- [ ] Implementation
- [ ] Unit tests
- [ ] Integration tests
- [ ] Documentation updates
- [ ] Code review
- [ ] Deployment

## Related Documents
- [Design Document](./design.md)
- [API Specification](./api-spec.md)

## Implementation Notes
Key decisions and notes during implementation.

## Testing Plan
How to test this feature.
```

## Benefits

1. **Historical Record**: Complete history of all development work
2. **Context Preservation**: Easy to revisit decisions made during development
3. **Knowledge Sharing**: New team members can understand past work
4. **Documentation**: Keeps documentation close to the code
5. **Traceability**: Link commits, branches, and PRs to design documents

## Best Practices

- Keep documents concise but complete
- Update README.md checklist as you progress
- Include screenshots or diagrams when helpful
- Link to external resources (Jira, Confluence, etc.)
- Archive completed work (don't delete)
- Use clear, descriptive directory names

---

**Note:** This is a living directory. Archive old work but keep it for reference.

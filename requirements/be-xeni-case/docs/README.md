# Documentation

This directory contains project documentation organized by topic.

## Directory Structure

```
docs/
├── README.md (this file)
├── workflow/          # CI/CD workflows and deployment documentation
└── workdoc/           # Task-specific work documentation
```

## Quick Links

### Workflow & Deployment
- [Workflow Overview](01-Projects/Xeni/be-xeni-case/docs/workflow/README.md) - CI/CD workflows overview
- [GitHub Actions Deployment](github-actions-deployment.md) - Complete deployment guide

### Work Documentation
- [Workdoc Guidelines](01-Projects/Xeni/be-xeni-case/docs/workdoc/README.md) - How to use workdoc for task tracking
- [Current Tasks](./workdoc/) - Browse ongoing and completed tasks

## How to Use This Documentation

### For CI/CD and Deployment
Navigate to the `workflow/` directory to find:
- Deployment process documentation
- GitHub Actions workflow configurations
- Release management guidelines
- Troubleshooting guides

### For Development Tasks
Navigate to the `workdoc/` directory to:
- Find documentation for specific features or tasks
- Review historical development decisions
- Create new task documentation following the established pattern

## Contributing to Documentation

When adding new documentation:

1. **Choose the right location:**
   - CI/CD related → `workflow/`
   - Task-specific → `workdoc/YYYY-MM-DD-branch-name/`
   - New category → Create new subdirectory with its own README

2. **Use English** for all documentation

3. **Include navigation:**
   - Add links to the relevant README files
   - Create a README in new subdirectories

4. **Keep it organized:**
   - One topic per file
   - Clear, descriptive filenames
   - Proper markdown formatting

## Documentation Standards

- **Language:** English only
- **Format:** Markdown (.md)
- **Structure:** Hierarchical with READMEs for navigation
- **Naming:** Use kebab-case for filenames (e.g., github-actions-deployment.md)
- **Links:** Use relative links within documentation

---

**Last Updated:** 2025-10-28

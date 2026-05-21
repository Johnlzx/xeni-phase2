# Task: Setup Documentation Structure and Analyze GitHub Workflows

**Branch:** `feature/refactor-github-workflow`
**Created:** 2025-10-28
**Status:** In Progress

## Overview

This task establishes a standardized documentation structure across all backend repositories and documents the current GitHub Actions deployment pipeline. This foundation will enable future workflow improvements and provide clear reference documentation for the team.

## Objectives

1. Create consistent `docs/` directory structure in all backend repositories
2. Document the current GitHub Actions deployment pipeline
3. Establish workdoc convention for future task tracking
4. Analyze current workflow for potential improvements

## Todo Checklist

- [x] Analyze existing GitHub workflows in be-core-identity
- [x] Retrieve and document the shared build-backend.yaml workflow
- [x] Create docs/workdoc directory structure in all 7 backend repos
- [x] Create docs/workflow directory in all 7 backend repos
- [x] Write comprehensive workflow documentation
- [x] Create workdoc usage guidelines
- [x] Update all CLAUDE.md files with documentation structure
- [x] Design K8s deployment enhancement
- [x] Create platform-engineering repository with reusable workflows
- [x] Implement build-backend.yaml in platform-engineering
- [x] Implement deploy-k8s.yaml in platform-engineering
- [x] Update be-core-identity prerelease.yaml to use new workflows
- [ ] Configure GitHub repository variables (AKS_CLUSTER_NAME, AKS_RESOURCE_GROUP)
- [ ] Configure GitHub staging environment
- [ ] Verify Azure Service Principal has AKS permissions
- [ ] Test deployment on be-core-identity with test prerelease
- [ ] Review workflow documentation with team
- [ ] Rollout to remaining 6 backend repositories
- [ ] Commit and push documentation changes
- [ ] Create pull request

## Related Documents

- [GitHub Actions Deployment Documentation](github-actions-deployment.md)
- [Workflow Directory README](01-Projects/Xeni/be-xeni-case/docs/workflow/README.md)
- [Workdoc Usage Guidelines](01-Projects/Xeni/be-xeni-case/docs/workdoc/README.md)
- [K8s Deployment Enhancement Design](k8s-deployment-design.md) - Initial design exploration
- [K8s Deployment Implementation Plan](implementation-plan.md) - Detailed implementation plan with Azure AKS integration
- [Configuration Guide](configuration-guide.md) - Step-by-step guide for GitHub environment configuration
- [Testing Steps](testing-steps.md) - **Quick testing guide (10-15 minutes)**

## Repository Structure Created

```
docs/
├── workflow/
│   ├── README.md
│   └── github-actions-deployment.md
└── workdoc/
    ├── README.md
    └── 2025-10-28-feature-refactor-github-workflow/
        └── README.md (this file)
```

## Current Workflow Analysis

### Existing Workflows

1. **prerelease.yaml** - Main deployment trigger
   - Triggered by GitHub prerelease publication
   - Extracts version from tag
   - Calls shared workflows from platform-engineering

2. **build-backend.yaml** (shared, in cosxai/platform-engineering)
   - Builds Docker image using Azure ACR
   - Tags image with version-sha-runNumber format
   - Pushes to Azure Container Registry

3. **deploy-k8s.yaml** (shared, in cosxai/platform-engineering) - NEW ✨
   - Deploys Docker images to AKS
   - Automatic naming transformation (be-core-identity → core-identity-api-stag)
   - GitHub Deployments integration
   - Environment-based (staging/production)

4. **release-drafter.yml** - Automated release notes
5. **auto-assign-reviewer.yml** - PR automation

### Key Findings

- **Strengths:**
  - Reusable workflow pattern promotes consistency
  - Clear separation of concerns
  - Good image tagging convention for traceability

- **Potential Improvements:**
  - Consider adding automated testing stage before build
  - Could add deployment status notifications
  - Might benefit from environment-specific workflows
  - Consider adding security scanning (e.g., Trivy)

## Implementation Notes

### Repositories Updated

All 7 backend repositories now have consistent documentation structure:
- be-core-gateway
- be-core-identity
- be-core-intelligence
- be-core-messaging
- be-core-storage
- be-core-workspace
- be-xeni-case

### Documentation Standards

- All documentation in English
- Organized by topic in subdirectories
- Each subdirectory has its own README for navigation
- Workdoc directories follow YYYY-MM-DD-branch-name convention

## Implementation Summary

### Platform Engineering Repository Created ✅
- **Repository:** `cosxai/platform-engineering`
- **Purpose:** Centralized location for reusable GitHub Actions workflows
- **Contents:**
  - `build-backend.yaml` - Build and push to ACR
  - `deploy-k8s.yaml` - Deploy to AKS with GitHub Deployments integration
  - Comprehensive README with usage examples

### Updated be-core-identity Workflow ✅
- Added `image_name` computation in prepare-prerelease job
- Changed workflow reference from `do-actions` to `platform-engineering`
- Added `deploy-to-staging` job calling `deploy-k8s.yaml`
- Parameterized for AKS cluster and resource group

### Deployment Flow
```
Prerelease created (v1.2.3)
    ↓
Extract: project_name, release_number, image_name
    ↓
Build image → ACR (myregistry.azurecr.io/cosx/be-core-identity:1.2.3-abc1234-42)
    ↓
Deploy to AKS staging:
  - Namespace: cosx-staging
  - Deployment: core-identity-api-stag
  - GitHub Deployment: visible in UI
```

## Next Steps

1. **Configuration Required:**
   - Add `AKS_CLUSTER_NAME` GitHub variable (organization or repository level)
   - Add `AKS_RESOURCE_GROUP` GitHub variable
   - Create `staging` environment in GitHub repository settings
   - Verify `AZURE_CREDENTIALS` service principal has AKS permissions

2. **Testing Phase:**
   - Create test prerelease on be-core-identity
   - Monitor workflow execution
   - Verify deployment to staging environment
   - Check GitHub Deployments UI

3. **Rollout:**
   - Update remaining 6 backend repositories
   - Commit documentation changes
   - Create PR for team review
   - Merge to main once approved

## Testing Plan

- Verify all documentation links work correctly
- Ensure markdown renders properly on GitHub
- Validate that workflow diagrams are clear
- Test that documentation structure is easy to navigate

## References

- [GitHub Actions Documentation](https://docs.github.com/en/actions)
- [Azure Container Registry](https://docs.microsoft.com/en-us/azure/container-registry/)
- [Reusable Workflows](https://docs.github.com/en/actions/using-workflows/reusing-workflows)

---

**Last Updated:** 2025-10-28

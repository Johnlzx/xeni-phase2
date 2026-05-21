# GitHub Actions Deployment Pipeline

## Overview

This project uses GitHub Actions for automated deployment. The deployment is triggered by creating a prerelease on GitHub, which builds a Docker image and pushes it to Azure Container Registry (ACR).

## Workflow Architecture

### 1. Prerelease Workflow (.github/workflows/prerelease.yaml)

**Trigger Conditions:**
- Event: GitHub Release is `published` or `edited`
- Constraint: Only handles prereleases (`github.event.release.prerelease == true`)

**Workflow Execution:**

#### Job 1: prepare-prerelease
```yaml
Trigger: github.event.release.prerelease == true
Runner: ubuntu-latest
```

**Steps:**
1. **Dump GitHub Context**
   - Prints complete GitHub event context for debugging

2. **Extract Project Variables**
   - `project_name`: Extracted from `github.repository` (e.g., be-core-identity)
   - `release_number`: Extracted from release tag, removes `v` prefix (e.g., v1.2.3 → 1.2.3)
   - Outputs these variables for subsequent jobs

#### Job 2: build-xeni-image
```yaml
Depends on: prepare-prerelease
Trigger: github.event.release.prerelease == true
```

**Tasks:**
- Calls reusable workflow: `cosxai/do-actions/.github/workflows/build-backend.yaml@main`
- Passes parameters:
  - `product_name`: cosx (hardcoded)
  - `project_name`: from prepare-prerelease output
  - `release_number`: from prepare-prerelease output
- Inherits all secrets

---

### 2. Build Java Workflow (cosxai/do-actions/.github/workflows/build-backend.yaml)

This is a reusable workflow designed to build Java service Docker images and push them to ACR.

**Input Parameters:**
```yaml
inputs:
  product_name: string (required)    # Product name, e.g., cosx
  project_name: string (required)    # Project name, e.g., be-core-identity
  release_number: string (required)  # Version number, e.g., 1.2.3
```

**Environment Variables:**
```bash
image_name: {ACR_REGISTRY}.azurecr.io/{product_name}/{project_name}:{release_number}-{git_sha_short}-{run_number}
```

**Image Naming Example:**
```
myregistry.azurecr.io/cosx/be-core-identity:1.2.3-a1b2c3d-42
```

**Execution Steps:**

1. **Checkout Code**
   - Uses `actions/checkout@v4`
   - Checks out the branch that triggered the workflow

2. **Azure Login**
   - Uses `azure/login@v2`
   - Credentials from: `secrets.AZURE_CREDENTIALS`

3. **Build and Push Image to ACR**
   - Uses `azure/cli@v2`
   - Command: `az acr build`
   - Parameters:
     - `--image`: Complete image name with tag
     - `--registry`: Azure Container Registry name
     - `--build-arg GITHUB_USER`: For accessing GitHub Packages
     - `--build-arg GITHUB_TOKEN`: For pulling private dependencies
     - `-f Dockerfile`: Uses project root Dockerfile

**Key Features:**
- Builds image directly on Azure (no local Docker daemon required)
- Automatically pushes to specified ACR
- Passes GitHub credentials as build args for private dependencies (e.g., be-core-common)

---

### 3. Release Drafter Workflow (.github/workflows/release-drafter.yml)

**Trigger Conditions:**
- Push to `main` branch
- Pull Request is `opened`, `reopened`, or `synchronize`

**Functionality:**
- Automatically generates and updates Release Drafts
- Categorizes changes based on PR labels
- Configuration file: `release-drafter-config.yml`
- Does not auto-publish; requires manual publishing

---

### 4. Auto Assign Reviewer Workflow (.github/workflows/auto-assign-reviewer.yml)

**Trigger Conditions:**
- Pull Request is `opened` or `reopened`

**Functionality:**
- Automatically assigns team reviewers based on project prefix:
  - `be-*` projects → backend team
  - `fe-*` projects → frontend team
  - Others → management team
- Automatically assigns PR author as assignee

---

## Complete Deployment Flow

### Step 1: Development and PR
```
Create feature branch → Develop code → Submit PR →
Auto-assign reviewers → Code review → Merge to main
```

### Step 2: Prepare Release
```
Merge to main → Release Drafter updates Draft →
Review Release Notes → Edit Release Draft
```

### Step 3: Deployment Process
```
Create Prerelease → Trigger prerelease.yaml →
Extract project info and version → Call build-backend.yaml →
Checkout code → Azure login → ACR build image →
Push to ACR → Deployment complete
```

---

## How to Release a New Version

### 1. Create Release Tag
```bash
# Ensure you're on main branch
git checkout main
git pull

# Create and push tag
git tag v1.2.3
git push origin v1.2.3
```

### 2. Create Prerelease on GitHub
1. Navigate to project's GitHub Releases page
2. Click "Draft a new release"
3. Select the tag you just created (v1.2.3)
4. Fill in release title and description (can copy from Draft)
5. **Check "Set as a pre-release"**
6. Click "Publish release"

### 3. Monitor Deployment
1. Go to Actions tab
2. Watch "Prerelease - Xeni" workflow execution status
3. Check if build steps succeed
4. Confirm image is pushed to ACR

### 4. Verify Image
```bash
# Login to Azure
az login

# List images in ACR
az acr repository show-tags \
  --name {AZURE_CONTAINER_REGISTRY} \
  --repository cosx/be-core-identity \
  --orderby time_desc \
  --output table
```

---

## Environment Variables and Secrets

### GitHub Repository Variables
- `AZURE_CONTAINER_REGISTRY`: Azure Container Registry name

### GitHub Repository Secrets
- `AZURE_CREDENTIALS`: Azure Service Principal credentials (JSON format)
- `SECRET_GITHUB_USER`: GitHub username (for accessing Packages)
- `SECRET_GITHUB_PACKAGE_PAT`: GitHub Personal Access Token (for pulling private dependencies)
- `MANAGE_PR_PAT`: PAT for auto-assigning reviewers
- `GITHUB_TOKEN`: Auto-provided GitHub token

---

## Image Naming Convention

### Format
```
{ACR_REGISTRY}.azurecr.io/{product_name}/{project_name}:{version}-{sha}-{run}
```

### Components
- `ACR_REGISTRY`: Azure Container Registry domain
- `product_name`: Product name (cosx)
- `project_name`: Project name (be-core-identity)
- `version`: Version number (extracted from tag, without v prefix)
- `sha`: First 7 characters of Git commit SHA
- `run`: GitHub Actions run number

### Example
```
myregistry.azurecr.io/cosx/be-core-identity:1.2.3-a1b2c3d-42
```

**Advantages:**
- Uniqueness: Each build has a unique identifier
- Traceability: Can trace back to specific commit via SHA
- Ordering: Run number indicates build sequence

---

## Troubleshooting

### Issue 1: Workflow Not Triggered
**Possible Causes:**
- Release not marked as prerelease
- Tag format incorrect (requires v prefix)

**Solutions:**
- Confirm Release has "Set as a pre-release" checked
- Ensure tag starts with `v` (e.g., v1.2.3)

### Issue 2: Build Fails
**Possible Causes:**
- Azure credentials expired or invalid
- GitHub token insufficient permissions
- Dockerfile errors

**Solutions:**
- Verify `AZURE_CREDENTIALS` is valid
- Ensure `SECRET_GITHUB_PACKAGE_PAT` has `read:packages` permission
- Test Dockerfile build locally

### Issue 3: Cannot Pull Private Dependencies
**Possible Causes:**
- GitHub token insufficient permissions
- Build args not properly used in Dockerfile

**Solutions:**
- Check Dockerfile has `ARG GITHUB_USER` and `ARG GITHUB_TOKEN`
- Verify Maven settings.xml is correctly configured for authentication

---

## Best Practices

### 1. Version Number Management
- Follow [Semantic Versioning](https://semver.org/)
- Format: `vMAJOR.MINOR.PATCH`
- Examples: v1.0.0, v1.2.3, v2.0.0-beta.1

### 2. Release Notes
- Use Release Drafter for automatic generation
- Manually review auto-generated content before editing
- Include: new features, bug fixes, breaking changes

### 3. Prerelease Usage Scenarios
- Test environment deployments
- Beta version releases
- Major changes requiring validation

### 4. Production Release
- After prerelease validation passes
- Edit Release and uncheck "pre-release"
- Triggers production deployment (if configured)

---

## Related Links

- [GitHub Actions Documentation](https://docs.github.com/en/actions)
- [Azure Container Registry Documentation](https://docs.microsoft.com/en-us/azure/container-registry/)
- [Reusable Workflows](https://docs.github.com/en/actions/using-workflows/reusing-workflows)
- [Release Drafter](https://github.com/release-drafter/release-drafter)

---

**Document Maintenance:**
- Created: 2025-10-28
- Last Updated: 2025-10-28
- Maintained by: Development Team

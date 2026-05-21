# K8s Deployment Implementation Plan

## Project Information

### Infrastructure Details
- **K8s Platform:** Azure AKS
- **Authentication:** Use existing `AZURE_CREDENTIALS` (same as ACR)
- **Resource Group:** TBD (need to confirm)
- **AKS Cluster Name:** TBD (need to confirm)

### Naming Conventions

#### Namespaces
- Staging: `cosx-staging`
- Production: `cosx-production`

#### Deployment Names
Pattern: `{service-name}-api-{env-suffix}`

Transformation rules:
- Remove `be-` prefix from project name
- Add `-api-stag` suffix for staging
- Add `-api-prod` suffix for production

Examples:
```
be-core-identity  → core-identity-api-stag  (staging)
be-core-identity  → core-identity-api-prod  (production)
be-core-gateway   → core-gateway-api-stag   (staging)
be-xeni-case      → xeni-case-api-stag      (staging)
```

#### Environment URLs
- Staging: `https://api.stag.cosx.dev`
- Production: `https://api.prod.cosx.dev`

---

## Solution Architecture

### Reusable Workflow Approach

Create a shared workflow in `cosxai/do-actions` repository that can be called by all backend services.

**Benefits:**
- Single source of truth for deployment logic
- Consistent deployment process across all services
- Easy to maintain and update
- Supports multiple environments (staging, production)

---

## Implementation

### 1. Create Shared Deploy Workflow

**File:** `cosxai/do-actions/.github/workflows/deploy-k8s.yaml`

```yaml
name: Deploy to AKS

on:
  workflow_call:
    inputs:
      product_name:
        required: true
        type: string
        description: 'Product name (e.g., cosx)'
      project_name:
        required: true
        type: string
        description: 'Project name (e.g., be-core-identity)'
      image_name:
        required: true
        type: string
        description: 'Full Docker image name with tag'
      environment:
        required: true
        type: string
        description: 'Target environment (staging or production)'
      aks_cluster_name:
        required: true
        type: string
        description: 'AKS cluster name'
      aks_resource_group:
        required: true
        type: string
        description: 'Azure resource group containing AKS cluster'

env:
  # Compute derived values
  NAMESPACE: ${{ inputs.product_name }}-${{ inputs.environment }}
  ENV_SUFFIX: ${{ inputs.environment == 'staging' && 'stag' || 'prod' }}
  ENV_URL: ${{ inputs.environment == 'staging' && 'https://api.stag.cosx.dev' || 'https://api.prod.cosx.dev' }}

jobs:
  deploy:
    name: Deploy to AKS ${{ inputs.environment }}
    runs-on: ubuntu-latest
    environment:
      name: ${{ inputs.environment }}
      url: ${{ inputs.environment == 'staging' && 'https://api.stag.cosx.dev' || 'https://api.prod.cosx.dev' }}

    steps:
      - name: Compute deployment name
        id: compute
        run: |
          # Transform project name: be-core-identity → core-identity
          service_name=$(echo "${{ inputs.project_name }}" | sed 's/^be-//')

          # Add suffix: core-identity → core-identity-api-stag
          deployment_name="${service_name}-api-${{ inputs.environment == 'staging' && 'stag' || 'prod' }}"

          echo "deployment_name=$deployment_name" >> $GITHUB_OUTPUT
          echo "service_name=$service_name" >> $GITHUB_OUTPUT

          echo "Deployment name: $deployment_name"
          echo "Namespace: ${{ inputs.product_name }}-${{ inputs.environment }}"

      - name: Create GitHub Deployment
        id: deployment
        uses: actions/github-script@v7
        with:
          script: |
            const deployment = await github.rest.repos.createDeployment({
              owner: context.repo.owner,
              repo: context.repo.repo,
              ref: context.ref,
              environment: '${{ inputs.environment }}',
              description: `Deploy to ${{ inputs.environment }}`,
              auto_merge: false,
              required_contexts: []
            });
            console.log('Created deployment:', deployment.data.id);
            return deployment.data.id;

      - name: Update Deployment Status - In Progress
        uses: actions/github-script@v7
        with:
          script: |
            await github.rest.repos.createDeploymentStatus({
              owner: context.repo.owner,
              repo: context.repo.repo,
              deployment_id: ${{ steps.deployment.outputs.result }},
              state: 'in_progress',
              description: 'Deploying to AKS...'
            });

      - name: Azure Login
        uses: azure/login@v2
        with:
          creds: ${{ secrets.AZURE_CREDENTIALS }}

      - name: Get AKS Credentials
        run: |
          az aks get-credentials \
            --resource-group ${{ inputs.aks_resource_group }} \
            --name ${{ inputs.aks_cluster_name }} \
            --overwrite-existing

      - name: Verify cluster access
        run: |
          kubectl cluster-info
          kubectl get nodes

      - name: Update Deployment Image
        run: |
          echo "Updating deployment: ${{ steps.compute.outputs.deployment_name }}"
          echo "Namespace: ${{ inputs.product_name }}-${{ inputs.environment }}"
          echo "Image: ${{ inputs.image_name }}"

          kubectl set image deployment/${{ steps.compute.outputs.deployment_name }} \
            ${{ steps.compute.outputs.deployment_name }}=${{ inputs.image_name }} \
            -n ${{ inputs.product_name }}-${{ inputs.environment }}

      - name: Wait for Rollout
        run: |
          kubectl rollout status deployment/${{ steps.compute.outputs.deployment_name }} \
            -n ${{ inputs.product_name }}-${{ inputs.environment }} \
            --timeout=5m

      - name: Verify Deployment
        run: |
          kubectl get deployment ${{ steps.compute.outputs.deployment_name }} \
            -n ${{ inputs.product_name }}-${{ inputs.environment }} \
            -o jsonpath='{.spec.template.spec.containers[0].image}'

      - name: Update Deployment Status - Success
        if: success()
        uses: actions/github-script@v7
        with:
          script: |
            await github.rest.repos.createDeploymentStatus({
              owner: context.repo.owner,
              repo: context.repo.repo,
              deployment_id: ${{ steps.deployment.outputs.result }},
              state: 'success',
              environment_url: '${{ inputs.environment == 'staging' && 'https://api.stag.cosx.dev' || 'https://api.prod.cosx.dev' }}',
              description: 'Deployment successful'
            });

      - name: Update Deployment Status - Failure
        if: failure()
        uses: actions/github-script@v7
        with:
          script: |
            await github.rest.repos.createDeploymentStatus({
              owner: context.repo.owner,
              repo: context.repo.repo,
              deployment_id: ${{ steps.deployment.outputs.result }},
              state: 'failure',
              description: 'Deployment failed'
            });
```

---

### 2. Update prerelease.yaml

Add a new job to call the shared deploy workflow:

```yaml
name: Prerelease - Xeni

on:
  release:
    types: [published, edited]

permissions:
  contents: read
  packages: read
  actions: read

jobs:
  prepare-prerelease:
    runs-on: ubuntu-latest
    if: github.event.release.prerelease == true
    outputs:
      project_name: ${{ steps.get_vars.outputs.project_name }}
      release_number: ${{ steps.get_vars.outputs.release_number }}
      image_name: ${{ steps.get_vars.outputs.image_name }}
    steps:
      - name: Dump GitHub context
        env:
          GITHUB_CONTEXT: ${{ toJSON(github) }}
        run: |
          echo "GITHUB_CONTEXT is: $GITHUB_CONTEXT"

      - name: get some vars
        id: get_vars
        run: |
          project_name=$(echo ${{github.repository}} | awk -F '/' '{print $2}')
          if [[ -n "${{ github.event.release.tag_name }}" ]]; then
            echo "Release tag name: ${{ github.event.release.tag_name }}"
          else
            echo "No release tag name found."
            exit 1
          fi
          release_number=$(echo ${{ github.event.release.tag_name }} | sed 's/^v//')

          # Compute full image name
          image_name="${{ vars.AZURE_CONTAINER_REGISTRY }}.azurecr.io/cosx/${project_name}:${release_number}-$(echo ${{ github.sha }} | cut -c 1-7)-${{ github.run_number }}"

          echo "project_name=$project_name" >> $GITHUB_OUTPUT
          echo "release_number=$release_number" >> $GITHUB_OUTPUT
          echo "image_name=$image_name" >> $GITHUB_OUTPUT

  build-xeni-image:
    needs: prepare-prerelease
    if: github.event.release.prerelease == true
    uses: cosxai/do-actions/.github/workflows/build-backend.yaml@main
    with:
      product_name: cosx
      project_name: ${{ needs.prepare-prerelease.outputs.project_name }}
      release_number: ${{ needs.prepare-prerelease.outputs.release_number }}
    secrets: inherit

  deploy-to-staging:
    needs: [prepare-prerelease, build-xeni-image]
    if: github.event.release.prerelease == true
    uses: cosxai/do-actions/.github/workflows/deploy-k8s.yaml@main
    with:
      product_name: cosx
      project_name: ${{ needs.prepare-prerelease.outputs.project_name }}
      image_name: ${{ needs.prepare-prerelease.outputs.image_name }}
      environment: staging
      aks_cluster_name: ${{ vars.AKS_CLUSTER_NAME }}
      aks_resource_group: ${{ vars.AKS_RESOURCE_GROUP }}
    secrets: inherit
```

---

### 3. Required Variables and Secrets

#### Repository Variables (at organization or repository level)
- `AZURE_CONTAINER_REGISTRY` - Already exists
- `AKS_CLUSTER_NAME` - AKS cluster name (e.g., `cosx-aks-prod`)
- `AKS_RESOURCE_GROUP` - Resource group name (e.g., `cosx-rg-prod`)

#### Repository Secrets
- `AZURE_CREDENTIALS` - Already exists (used for both ACR and AKS)

**Note:** The same `AZURE_CREDENTIALS` service principal must have:
- ACR push/pull permissions (already has)
- AKS cluster admin or deployment update permissions (need to verify/grant)

---

### 4. Service Principal Permissions Check

Verify the service principal in `AZURE_CREDENTIALS` has necessary permissions:

```bash
# Get service principal object ID from AZURE_CREDENTIALS
SP_APP_ID=$(echo $AZURE_CREDENTIALS | jq -r '.clientId')

# Check current role assignments
az role assignment list --assignee $SP_APP_ID --output table

# Required roles:
# 1. AcrPush (for ACR) - already has
# 2. Azure Kubernetes Service Cluster User Role (for AKS)
#    OR
#    Azure Kubernetes Service RBAC Writer (more granular)
```

If missing AKS permissions, grant them:

```bash
# Get AKS resource ID
AKS_ID=$(az aks show \
  --resource-group <AKS_RESOURCE_GROUP> \
  --name <AKS_CLUSTER_NAME> \
  --query id -o tsv)

# Grant cluster user role
az role assignment create \
  --assignee $SP_APP_ID \
  --role "Azure Kubernetes Service Cluster User Role" \
  --scope $AKS_ID
```

---

### 5. GitHub Environment Configuration

Configure environments in GitHub repository settings:

1. **Navigate to:** Repository Settings → Environments

2. **Create `staging` environment:**
   - Environment name: `staging`
   - URL: `https://api.stag.cosx.dev`
   - Protection rules (optional):
     - Required reviewers: None (auto-deploy prereleases)
     - Wait timer: 0 minutes
     - Deployment branches: Any branch (or limit to `main` and tags)

3. **Create `production` environment** (for future):
   - Environment name: `production`
   - URL: `https://api.prod.cosx.dev`
   - Protection rules (recommended):
     - Required reviewers: 1-2 team members
     - Wait timer: 0 minutes
     - Deployment branches: Only protected branches

---

## Deployment Flow

### Staging Deployment (Prerelease)

```
Developer creates prerelease (v1.2.3) on GitHub
    ↓
prepare-prerelease job extracts info
    ↓
build-xeni-image job builds & pushes Docker image to ACR
    ↓
deploy-to-staging job:
    1. Creates GitHub Deployment record
    2. Sets status to "in_progress"
    3. Authenticates with Azure
    4. Gets AKS credentials
    5. Transforms deployment name (be-core-identity → core-identity-api-stag)
    6. Updates K8s deployment in cosx-staging namespace
    7. Waits for rollout completion (5min timeout)
    8. Sets GitHub Deployment status to "success" or "failure"
    ↓
Visible in GitHub UI: Repository → Deployments → staging
```

### Production Deployment (Future)

For production releases (non-prerelease), add similar job:

```yaml
deploy-to-production:
  needs: [prepare-release, build-image]
  if: github.event.release.prerelease == false
  uses: cosxai/do-actions/.github/workflows/deploy-k8s.yaml@main
  with:
    product_name: cosx
    project_name: ${{ needs.prepare-release.outputs.project_name }}
    image_name: ${{ needs.prepare-release.outputs.image_name }}
    environment: production
    aks_cluster_name: ${{ vars.AKS_CLUSTER_NAME }}
    aks_resource_group: ${{ vars.AKS_RESOURCE_GROUP }}
  secrets: inherit
```

---

## Rollback Strategy

### Manual Rollback

```bash
# Login to Azure
az login

# Get AKS credentials
az aks get-credentials \
  --resource-group <AKS_RESOURCE_GROUP> \
  --name <AKS_CLUSTER_NAME>

# Rollback to previous revision
kubectl rollout undo deployment/core-identity-api-stag \
  -n cosx-staging

# Or rollback to specific revision
kubectl rollout history deployment/core-identity-api-stag -n cosx-staging
kubectl rollout undo deployment/core-identity-api-stag \
  -n cosx-staging \
  --to-revision=3
```

### Automated Rollback (Future Enhancement)

Add post-deployment health check and auto-rollback:

```yaml
- name: Health Check
  run: |
    # Wait for pods to be ready
    sleep 30

    # Check health endpoint
    response=$(curl -s -o /dev/null -w "%{http_code}" https://api.stag.cosx.dev/health)

    if [ "$response" != "200" ]; then
      echo "Health check failed with status $response"
      exit 1
    fi

- name: Rollback on Failure
  if: failure()
  run: |
    kubectl rollout undo deployment/${{ steps.compute.outputs.deployment_name }} \
      -n ${{ inputs.product_name }}-${{ inputs.environment }}
```

---

## Testing Plan

### Phase 1: Test on Single Service
1. Implement workflow on `be-core-identity` first
2. Create a test prerelease
3. Verify:
   - Docker image builds and pushes to ACR ✓
   - GitHub Deployment record is created ✓
   - K8s deployment updates successfully ✓
   - Rollout completes without errors ✓
   - GitHub Deployment status shows "success" ✓
   - Service is accessible and healthy ✓

### Phase 2: Test Failure Scenarios
1. Simulate deployment failure (e.g., invalid image)
2. Verify:
   - Rollout timeout triggers failure ✓
   - GitHub Deployment status shows "failure" ✓
   - Error messages are clear ✓

### Phase 3: Rollout to All Services
1. Update workflows in all 7 backend repositories
2. Test deployment for each service
3. Document any service-specific configurations

---

## Implementation Checklist

### Prerequisites
- [ ] Confirm AKS cluster name
- [ ] Confirm Azure resource group name
- [ ] Verify `AZURE_CREDENTIALS` service principal has AKS permissions
- [ ] Verify K8s deployments exist in `cosx-staging` namespace
- [ ] Verify deployment naming convention is correct

### Shared Workflow Creation
- [ ] Create `deploy-k8s.yaml` in `cosxai/do-actions` repository
- [ ] Test workflow syntax and logic
- [ ] Add documentation in do-actions repository

### Repository Configuration
- [ ] Add `AKS_CLUSTER_NAME` variable to organization/repository
- [ ] Add `AKS_RESOURCE_GROUP` variable to organization/repository
- [ ] Create `staging` environment in GitHub settings
- [ ] Configure environment protection rules (if needed)

### Code Changes
- [ ] Update `prerelease.yaml` in be-core-identity
- [ ] Compute `image_name` in prepare-prerelease job
- [ ] Add `deploy-to-staging` job
- [ ] Test on be-core-identity

### Rollout
- [ ] Deploy to be-core-identity (test)
- [ ] Verify deployment works end-to-end
- [ ] Update remaining 6 backend services
- [ ] Update workflow documentation

### Documentation
- [ ] Update `github-actions-deployment.md` with K8s deployment info
- [ ] Document rollback procedures
- [ ] Create troubleshooting guide
- [ ] Update CLAUDE.md with deployment workflow info

---

## Monitoring and Observability

### What to Monitor
1. **GitHub Actions Logs:**
   - Deployment job execution time
   - Rollout status and errors
   - kubectl command outputs

2. **AKS Metrics:**
   - Pod restart count
   - Deployment rollout status
   - Resource utilization

3. **Application Health:**
   - Health check endpoint status
   - Error rates post-deployment
   - Response times

### Alerting (Future)
- Slack/Teams notification on deployment failure
- PagerDuty alert on rollback
- Metrics dashboard for deployment frequency and success rate

---

## Security Considerations

### Least Privilege Access
- Service principal should only have:
  - ACR push/pull permissions
  - AKS deployment update permissions in `cosx-staging` and `cosx-production` namespaces
  - No cluster-admin or node-level access

### Secret Management
- Use Azure Key Vault for sensitive configuration (future)
- Rotate service principal credentials regularly
- Consider using Azure AD Workload Identity (OIDC) for passwordless auth

### Network Security
- Ensure AKS cluster has proper network policies
- Use private endpoints for ACR access (if not already)
- Implement pod security policies/standards

---

## Cost Optimization

- Workflow runs consume GitHub Actions minutes (free tier: 2000 min/month)
- AKS operations are minimal overhead
- Consider caching kubectl and Azure CLI to speed up deployments

---

## Next Steps

1. **Gather Missing Information:**
   - Get exact AKS cluster name from Azure Portal
   - Get exact resource group name
   - Verify deployment names in K8s match our assumptions

2. **Verify Permissions:**
   - Check service principal has AKS access
   - Test kubectl access with current credentials

3. **Implement:**
   - Create shared workflow in do-actions
   - Update prerelease.yaml in be-core-identity
   - Test end-to-end

4. **Document:**
   - Update all documentation with actual configuration
   - Create runbook for common issues
   - Train team on new deployment process

---

**Created:** 2025-10-28
**Author:** Development Team
**Status:** Ready for Implementation

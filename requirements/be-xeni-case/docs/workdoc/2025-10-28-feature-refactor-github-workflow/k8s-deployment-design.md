# K8s Deployment Enhancement Design

## Current State Analysis

### What's Already Working ✅

Based on the existing workflows:

1. **Version Extraction** ✅
   - `prerelease.yaml` extracts version from tag (e.g., `v1.2.3` → `1.2.3`)
   - Available in `release_number` output

2. **Image Building & Tagging** ✅
   - `build-backend.yaml` builds Docker image
   - Image tag format: `{version}-{sha}-{run_number}`
   - Example: `myregistry.azurecr.io/cosx/be-core-identity:1.2.3-a1b2c3d-42`
   - Automatically pushes to Azure ACR

3. **Azure Authentication** ✅
   - Already authenticates with Azure via `AZURE_CREDENTIALS` secret
   - Has access to ACR

### What Needs to Be Added 🚧

1. **Kubernetes Deployment Step**
   - Update K8s deployment with new image tag
   - Target: staging environment

2. **GitHub Deployment Integration**
   - Create deployment record in GitHub
   - Show status in GitHub Deployments UI
   - Link to staging environment

---

## Implementation Plan

### Option 1: Extend build-backend.yaml (Recommended)

**Pros:**
- Keeps deployment logic with build logic
- Single workflow call from prerelease.yaml
- Easier to maintain

**Cons:**
- Makes build-backend.yaml specific to K8s deployments
- Less flexible for non-K8s projects

### Option 2: Add Separate Deploy Step in prerelease.yaml

**Pros:**
- Separation of concerns (build vs deploy)
- More flexible for different deployment targets
- Build workflow remains generic

**Cons:**
- Need to pass image name between jobs
- Slightly more complex workflow structure

**Recommendation:** Option 2 - Better separation of concerns

---

## Required Components

### 1. Kubernetes Access Configuration

**Requirements:**
- Kubernetes cluster credentials
- kubectl access to staging namespace
- Service account with deployment update permissions

**Secrets Needed:**
```yaml
KUBE_CONFIG_STAGING: Base64-encoded kubeconfig for staging cluster
# OR
KUBE_SERVER: K8s API server URL
KUBE_TOKEN: Service account token
KUBE_CA: Cluster CA certificate
```

### 2. Deployment Update Logic

**Approach A: kubectl set image (Simple)**
```bash
kubectl set image deployment/be-core-identity \
  be-core-identity=myregistry.azurecr.io/cosx/be-core-identity:1.2.3-a1b2c3d-42 \
  -n staging
```

**Approach B: kubectl patch (More control)**
```bash
kubectl patch deployment be-core-identity \
  -n staging \
  -p '{"spec":{"template":{"spec":{"containers":[{"name":"be-core-identity","image":"..."}]}}}}'
```

**Approach C: Kustomize (GitOps friendly)**
- Update kustomization.yaml with new image tag
- Apply kustomization

**Recommendation:** Start with Approach A, consider GitOps later

### 3. GitHub Deployment API Integration

**Steps:**
1. Create deployment via GitHub API
2. Update deployment status (in_progress → success/failure)
3. Link to environment URL

**Example:**
```bash
# Create deployment
curl -X POST \
  -H "Authorization: token $GITHUB_TOKEN" \
  https://api.github.com/repos/cosxai/be-core-identity/deployments \
  -d '{
    "ref": "v1.2.3",
    "environment": "staging",
    "description": "Deploy version 1.2.3 to staging",
    "auto_merge": false
  }'

# Update status
curl -X POST \
  -H "Authorization: token $GITHUB_TOKEN" \
  https://api.github.com/repos/cosxai/be-core-identity/deployments/{deployment_id}/statuses \
  -d '{
    "state": "success",
    "environment_url": "https://staging.api.ginkgoo.ai",
    "description": "Deployment successful"
  }'
```

---

## Proposed Workflow Structure

### Enhanced prerelease.yaml

```yaml
jobs:
  prepare-prerelease:
    # ... existing code ...

  build-xeni-image:
    # ... existing code ...
    outputs:
      image_name: ${{ steps.build.outputs.image_name }}

  deploy-to-staging:
    needs: [prepare-prerelease, build-xeni-image]
    runs-on: ubuntu-latest
    environment:
      name: staging
      url: https://staging.api.ginkgoo.ai
    steps:
      - name: Create GitHub Deployment
        id: deployment
        uses: actions/github-script@v7
        with:
          script: |
            const deployment = await github.rest.repos.createDeployment({
              owner: context.repo.owner,
              repo: context.repo.repo,
              ref: context.ref,
              environment: 'staging',
              description: 'Deploy to staging',
              auto_merge: false
            });
            return deployment.data.id;

      - name: Setup kubectl
        uses: azure/setup-kubectl@v3

      - name: Configure kubectl
        run: |
          echo "${{ secrets.KUBE_CONFIG_STAGING }}" | base64 -d > kubeconfig
          export KUBECONFIG=kubeconfig

      - name: Update K8s Deployment
        run: |
          kubectl set image deployment/${{ needs.prepare-prerelease.outputs.project_name }} \
            ${{ needs.prepare-prerelease.outputs.project_name }}=${{ needs.build-xeni-image.outputs.image_name }} \
            -n staging

          kubectl rollout status deployment/${{ needs.prepare-prerelease.outputs.project_name }} \
            -n staging \
            --timeout=5m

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
              environment_url: 'https://staging.api.ginkgoo.ai',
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

## Implementation Checklist

### Prerequisites
- [ ] K8s cluster for staging environment exists
- [ ] Deployments already exist in K8s (name convention confirmed)
- [ ] Service account with deployment update permissions
- [ ] Staging environment URLs defined

### Configuration Steps
- [ ] Create K8s service account for GitHub Actions
- [ ] Generate kubeconfig or token for service account
- [ ] Add `KUBE_CONFIG_STAGING` secret to GitHub
- [ ] Define staging environment in GitHub repository settings
- [ ] Configure environment protection rules (optional)

### Code Changes
- [ ] Modify `build-backend.yaml` to output image_name
- [ ] Add `deploy-to-staging` job to `prerelease.yaml`
- [ ] Test workflow on be-core-identity first
- [ ] Roll out to other services

### Testing
- [ ] Test deployment creation in GitHub
- [ ] Verify K8s deployment updates correctly
- [ ] Check rollout status monitoring works
- [ ] Validate GitHub Deployments UI shows status
- [ ] Test failure scenarios

---

## Alternative: Shared Deploy Workflow

Similar to `build-backend.yaml`, create `deploy-k8s.yaml` in `cosxai/do-actions`:

```yaml
# .github/workflows/deploy-k8s.yaml
name: Deploy to Kubernetes

on:
  workflow_call:
    inputs:
      image_name:
        required: true
        type: string
      environment:
        required: true
        type: string
      deployment_name:
        required: true
        type: string
      namespace:
        required: true
        type: string
      environment_url:
        required: true
        type: string
```

**Benefits:**
- Reusable across all services
- Consistent deployment process
- Easier to maintain and update

---

## Security Considerations

1. **Least Privilege Access**
   - K8s service account should only have permissions for:
     - Get/List deployments in staging namespace
     - Patch/Update deployments in staging namespace
   - No cluster-admin permissions

2. **Secret Management**
   - Use GitHub environment secrets for staging credentials
   - Rotate credentials regularly
   - Consider using Azure AD workload identity instead of static credentials

3. **Deployment Validation**
   - Implement rollout status check with timeout
   - Consider readiness probe validation
   - Add smoke tests post-deployment

4. **Rollback Strategy**
   - Keep previous deployment revision
   - Document manual rollback procedure
   - Consider automated rollback on health check failure

---

## Questions to Answer

1. **Kubernetes Setup:**
   - Which K8s cluster are we deploying to? (AKS?)
   - What namespace structure? (per-service or shared?)
   - Existing deployment naming convention?

2. **Environment Strategy:**
   - Only staging for prerelease? What about production?
   - Multiple staging environments?
   - Environment URL pattern?

3. **Deployment Strategy:**
   - Rolling update (default)?
   - Blue-green deployment?
   - Canary deployment?

4. **Monitoring:**
   - Post-deployment health checks?
   - Metrics integration?
   - Alerting on deployment failures?

---

## Next Steps

1. **Gather Information:**
   - K8s cluster details and access method
   - Existing deployment configurations
   - Environment URL structure

2. **Create Proof of Concept:**
   - Test on be-core-identity first
   - Validate all components work together

3. **Documentation:**
   - Update workflow documentation
   - Add troubleshooting guide
   - Document rollback procedures

4. **Rollout:**
   - Deploy to all 7 backend services
   - Update shared workflows if needed
   - Train team on new process

---

**Created:** 2025-10-28
**Status:** Design Phase

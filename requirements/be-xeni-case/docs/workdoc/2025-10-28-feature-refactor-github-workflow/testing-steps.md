# Testing Steps for be-core-identity

Quick guide to test the new K8s deployment workflow.

## Prerequisites

Before testing, ensure you have:
- [ ] AKS cluster name
- [ ] Azure resource group name
- [ ] Access to GitHub repository settings

## Step 1: Configure GitHub Environment (5 minutes)

1. Go to: https://github.com/cosxai/be-core-identity/settings/environments
2. Click "New environment"
3. Name: `staging`
4. Click "Configure environment"
5. Set:
   - **Environment URL:** `https://api.stag.cosx.dev`
   - **Add variable:** `AKS_CLUSTER_NAME` = `<your-cluster-name>`
   - **Add variable:** `AKS_RESOURCE_GROUP` = `<your-resource-group>`
6. Click "Save protection rules"

## Step 2: Verify Azure Permissions (Optional, 2 minutes)

Check if service principal has AKS access:

```bash
# Get your service principal client ID from AZURE_CREDENTIALS secret
az role assignment list --assignee <SP_CLIENT_ID> --output table | grep "Kubernetes"
```

Expected: Should see "Azure Kubernetes Service Cluster User Role"

If missing:
```bash
az role assignment create \
  --assignee <SP_CLIENT_ID> \
  --role "Azure Kubernetes Service Cluster User Role" \
  --scope /subscriptions/<SUBSCRIPTION_ID>/resourceGroups/<RG>/providers/Microsoft.ContainerService/managedClusters/<AKS_NAME>
```

## Step 3: Create Test Prerelease (2 minutes)

1. Go to: https://github.com/cosxai/be-core-identity/releases/new
2. Fill in:
   - **Tag:** `v0.0.1-test` (or any version)
   - **Title:** `Test K8s Deployment`
   - **Description:** `Testing automated deployment to staging`
   - ✅ **Check:** "Set as a pre-release"
3. Click "Publish release"

## Step 4: Monitor Workflow (5-10 minutes)

1. Go to: https://github.com/cosxai/be-core-identity/actions
2. Click on the running "Prerelease - Xeni" workflow
3. Watch the jobs:
   - ✅ `prepare-prerelease` - Should complete in ~30s
   - ✅ `build-xeni-image` - Should complete in ~3-5 min
   - ✅ `deploy-to-staging` - Should complete in ~2-3 min

## Step 5: Verify Deployment

### Check GitHub Deployments UI
1. Go to: https://github.com/cosxai/be-core-identity/deployments
2. Should see: "staging" deployment with status "Active"
3. Click on it to see details

### Check Kubernetes (Optional)
```bash
# Login to AKS
az aks get-credentials \
  --resource-group <AKS_RESOURCE_GROUP> \
  --name <AKS_CLUSTER_NAME>

# Check deployment
kubectl get deployment core-identity-api-stag -n cosx-staging

# Check pods
kubectl get pods -n cosx-staging -l app=core-identity-api-stag

# Check image version
kubectl get deployment core-identity-api-stag -n cosx-staging \
  -o jsonpath='{.spec.template.spec.containers[0].image}'
```

Expected output: Image should be `<registry>.azurecr.io/cosx/be-core-identity:0.0.1-test-<sha>-<run>`

### Check Application (Optional)
```bash
# Test health endpoint
curl https://api.stag.cosx.dev/health
```

## Troubleshooting

### Workflow Failed at "Get AKS Credentials"
**Cause:** Service principal missing AKS permissions
**Fix:** Follow Step 2 to grant permissions

### Workflow Failed at "Update Deployment Image"
**Cause:** Deployment name mismatch or not found
**Fix:**
1. Check deployment exists: `kubectl get deployment -n cosx-staging`
2. Verify name matches: `core-identity-api-stag`

### Workflow Failed at "Wait for Rollout"
**Cause:** Image pull failed or pod crash
**Fix:**
```bash
kubectl describe deployment core-identity-api-stag -n cosx-staging
kubectl logs -n cosx-staging -l app=core-identity-api-stag --tail=50
```

### GitHub Deployment Not Created
**Cause:** Missing permissions
**Fix:** Ensure workflow has `deployments: write` permission (should be automatic in environment)

## Success Criteria ✅

- [ ] Workflow completed all 3 jobs successfully
- [ ] GitHub Deployments page shows "staging" deployment as "Active"
- [ ] Kubernetes deployment shows correct image tag
- [ ] Pods are running and ready
- [ ] Application health endpoint responds (if applicable)

## Cleanup (Optional)

To remove test release:
1. Go to: https://github.com/cosxai/be-core-identity/releases
2. Find `v0.0.1-test`
3. Click "Delete"
4. Delete the tag: `git push origin :refs/tags/v0.0.1-test`

---

**Estimated Total Time:** 10-15 minutes

**Next Steps After Success:**
1. Rollout to remaining 6 backend repositories
2. Commit documentation changes
3. Create PR for review
4. Merge to main

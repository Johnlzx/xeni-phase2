# GitHub Configuration Guide

This guide explains how to configure GitHub for the K8s deployment workflow.

## Overview

The deployment workflow uses environment-level configuration, allowing different environments (staging/production) to use different AKS clusters automatically.

## Required Configuration

### 1. GitHub Secrets (Organization or Repository Level)

These should already exist:
- ✅ `AZURE_CREDENTIALS` - Azure Service Principal (used for ACR and AKS)
- ✅ `SECRET_GITHUB_USER` - GitHub username for packages
- ✅ `SECRET_GITHUB_PACKAGE_PAT` - GitHub PAT for private dependencies

### 2. GitHub Variables (Organization or Repository Level)

- ✅ `AZURE_CONTAINER_REGISTRY` - Already exists

### 3. GitHub Environments

Each backend repository needs these environments configured.

#### Staging Environment Configuration

**Step-by-step:**

1. Navigate to: Repository → Settings → Environments
2. Click "New environment"
3. Name: `staging`
4. Click "Configure environment"
5. Set environment URL: `https://api.stag.cosx.dev`
6. Add environment variables:
   - Name: `AKS_CLUSTER_NAME`, Value: `<your-staging-aks-cluster>`
   - Name: `AKS_RESOURCE_GROUP`, Value: `<your-staging-resource-group>`
7. Protection rules (optional for staging):
   - ☐ Required reviewers: None
   - ☐ Wait timer: 0 minutes
   - ☐ Deployment branches: Any branch or tags

#### Production Environment Configuration (Future)

**Step-by-step:**

1. Navigate to: Repository → Settings → Environments
2. Click "New environment"
3. Name: `production`
4. Click "Configure environment"
5. Set environment URL: `https://api.prod.cosx.dev`
6. Add environment variables:
   - Name: `AKS_CLUSTER_NAME`, Value: `<your-production-aks-cluster>`
   - Name: `AKS_RESOURCE_GROUP`, Value: `<your-production-resource-group>`
7. Protection rules (recommended for production):
   - ✅ Required reviewers: 1-2 team members
   - ✅ Wait timer: 0 minutes
   - ✅ Deployment branches: Only protected branches

---

## Verify Azure Service Principal Permissions

The service principal in `AZURE_CREDENTIALS` needs permissions for both ACR and AKS.

### Check Current Permissions

```bash
# Extract client ID from AZURE_CREDENTIALS
SP_APP_ID="<your-service-principal-client-id>"

# List current role assignments
az role assignment list --assignee $SP_APP_ID --output table
```

### Required Roles

1. **AcrPush** (for ACR) - ✅ Should already exist
2. **Azure Kubernetes Service Cluster User Role** (for AKS) - ⚠️ May need to add

### Grant AKS Permissions (If Needed)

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

## Configuration Checklist

### For be-core-identity (Test First)

- [ ] Create `staging` environment in GitHub
- [ ] Set environment URL: `https://api.stag.cosx.dev`
- [ ] Add `AKS_CLUSTER_NAME` environment variable
- [ ] Add `AKS_RESOURCE_GROUP` environment variable
- [ ] Verify `AZURE_CREDENTIALS` has AKS permissions
- [ ] Test deployment with prerelease

### For Remaining 6 Repositories (After Testing)

- [ ] be-core-gateway
- [ ] be-core-intelligence
- [ ] be-core-messaging
- [ ] be-core-storage
- [ ] be-core-workspace
- [ ] be-xeni-case

**For each repository:**
1. Create `staging` environment
2. Set URL and environment variables (same values as be-core-identity)
3. Update prerelease.yaml workflow
4. Test deployment

---

## Environment-Level vs Repository-Level Configuration

### Repository-Level (Shared across all environments)
- `AZURE_CONTAINER_REGISTRY` - Same ACR for all environments
- `AZURE_CREDENTIALS` - Same Azure credentials
- `SECRET_GITHUB_USER` / `SECRET_GITHUB_PACKAGE_PAT` - Same GitHub access

### Environment-Level (Different per environment)
- `AKS_CLUSTER_NAME` - Different cluster per environment
- `AKS_RESOURCE_GROUP` - Different resource group per environment
- Environment URL - Different URL per environment

**Benefits:**
- Staging and production can use completely separate AKS clusters
- Easy to test changes in staging before production
- Clear separation of environments
- Simple workflow code (environment automatically provides correct config)

---

## Troubleshooting

### Issue: "Error: AKS_CLUSTER_NAME not found"
**Solution:** Ensure the variable is set in the GitHub Environment (not repository variables)

### Issue: "Error: Failed to get AKS credentials"
**Solution:**
1. Verify service principal has "Azure Kubernetes Service Cluster User Role"
2. Check AKS cluster name and resource group are correct
3. Ensure `AZURE_CREDENTIALS` secret is valid

### Issue: "Error: kubectl: command not found"
**Solution:** This should not happen (kubectl is installed automatically), but verify workflow uses `azure/login@v2`

### Issue: "Error: deployment 'core-identity-api-stag' not found"
**Solution:**
1. Verify deployment exists in K8s: `kubectl get deployments -n cosx-staging`
2. Check deployment naming matches convention: `<service-name>-api-stag`
3. Verify namespace exists: `kubectl get namespace cosx-staging`

---

**Last Updated:** 2025-10-28

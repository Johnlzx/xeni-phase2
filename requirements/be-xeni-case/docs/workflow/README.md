# Workflow Documentation

This directory contains documentation related to CI/CD workflows and deployment processes.

## Contents

- [GitHub Actions Deployment](github-actions-deployment.md) - Complete guide to the GitHub Actions based deployment pipeline

## Overview

Our deployment process uses GitHub Actions to automate building and deploying Docker images to Azure Container Registry (ACR). The workflow is triggered by creating a prerelease on GitHub.

## Quick Links

- `.github/workflows/prerelease.yaml` - Main deployment workflow
- `.github/workflows/release-drafter.yml` - Automated release notes generation
- `.github/workflows/auto-assign-reviewer.yml` - Automatic PR reviewer assignment

## Related Resources

- [Shared Workflows Repository](https://github.com/cosxai/do-actions) - Contains reusable workflow definitions
- [Azure Container Registry](https://azure.microsoft.com/en-us/services/container-registry/) - Where our Docker images are stored

---

**Last Updated:** 2025-10-28

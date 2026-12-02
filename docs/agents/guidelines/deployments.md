# Deployments

Three layers, applied in this order by the `Environment` workflow (`.github/workflows/environment.yml`):

1. **Infrastructure** — `deployments/infrastructure`, applied with OpenTofu
   (`infrastructure.yml`). `environments/<env>/persistent` (project init, tfstate bucket, CI
   service account; applied once by hand) and `environments/<env>/ephemeral` (secrets, Firestore,
   GKE, Cloudflare DNS; brought up and down by the workflow). Reusable code goes to `modules/`.
2. **Cluster bootstrap** — `deployments/k8s/helmfile.yaml.gotmpl` (`k8s-install.yml`): ArgoCD,
   cert-manager, Cloudflare origin-ca-issuer, external-secrets and the local `cluster-init` chart
   (gateway, certificate, secret store, ArgoCD `Application`). Per-environment values in
   `environments/<env>.yml.gotmpl`.
3. **Applications** — `deployments/k8s-apps`, synced by ArgoCD from the committed `targetRevision`
   (`environments/<env>/kustomization.yml`). Each workload has `workloads/<name>/base/` and `workloads/<name>/overlays/<env>/`;
   configuration as env vars in `overlays/<env>/config/.env`; shared pieces as kustomize
   `components/`.

Rules:
- Edit `deployments/installations/dev.json` for non-secret installation values, then run
  `python3 scripts/generate-installation.py` and commit its outputs; `--check` detects drift.
- Pin every chart, provider and action version. OpenTofu: root configurations
  (`environments/<env>/*`) declare `required_version = ">= 1.12"` and pin exact provider versions;
  modules declare `~> major.minor`. Each root commits its `.terraform.lock.hcl`; after a provider
  bump regenerate it with
  `tofu providers lock -platform=linux_amd64 -platform=linux_arm64 -platform=darwin_arm64`.
- Secrets never go into the repository — Secret Manager + external-secrets (ADR-0006).
- Long-running application containers declare liveness and readiness probes. Add a startup
  probe when initialization can exceed the liveness budget. See
  [ADR-0031](../adr/0031-provide-health-probes-for-long-running-kubernetes-applications.md).
- Every container declares CPU/memory requests and a memory limit. Leave CPU limits unset.
- The `version` pod label is set by the overlay (`overlays/<env>/deployment-version-patch.yml`),
  never in `base/`.
- YAML files end in `.yml`. `.yaml` only where a tool requires the name: `Chart.yaml` and `values.yaml`
  of a chart, `helmfile.yaml.gotmpl`.
- YAML style: 2-space indentation, sequences indented under their key, newline at end of file;
  enforced by yamllint with `deployments/.yamllint.yml`.
- Changes under `deployments/` are a planning trigger (`AGENTS.md`) and impact `OPERATIONS`.
- Run `tofu fmt -recursive deployments/infrastructure` before committing.
- `scripts/check-deployments.sh` runs the same checks as the `deployments` CI job (YAML style,
  OpenTofu formatting and validation, helmfile and kustomize rendering, kubeconform schema validation);
  a missing tool skips its check locally and fails it in CI (`CI` set).

Environment uses the workflow checkout for both up and down. Do not derive targetRevision from
the workflow ref or override it at render time. Release commits point to their version tag and
versioned image; the subsequent development commit restores master and snapshot. The release
helper updates the installation template and generated overlay together. Local charts stay
unpublished and installed by path. See ADR-0015 for the release automation exception.

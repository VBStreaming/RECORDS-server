#!/usr/bin/env bash
set -euo pipefail
umask 077

repo_dir="$(cd "$(dirname "$0")/.." && pwd)"
root_env="$repo_dir/.env"
monitoring_env="$repo_dir/monitoring/.env"
secret_dir="$repo_dir/monitoring/secrets"
token_file="$secret_dir/metrics-token"

mkdir -p "$secret_dir"
touch "$root_env"

metrics_token="$(sed -n 's/^METRICS_TOKEN=//p' "$root_env" | tail -n 1)"
if [ -z "$metrics_token" ]; then
  metrics_token="$(openssl rand -hex 32)"
  printf '\nMETRICS_TOKEN=%s\n' "$metrics_token" >> "$root_env"
fi
printf '%s\n' "$metrics_token" > "$token_file"
chmod 0444 "$token_file"

if [ ! -s "$monitoring_env" ]; then
  grafana_password="$(openssl rand -base64 24 | tr -d '\n')"
  {
    printf 'GRAFANA_ADMIN_USER=admin\n'
    printf 'GRAFANA_ADMIN_PASSWORD=%s\n' "$grafana_password"
    printf 'GRAFANA_BIND_ADDRESS=0.0.0.0\n'
  } > "$monitoring_env"
fi

if docker compose version >/dev/null 2>&1; then
  compose=(docker compose)
else
  compose=(docker-compose)
fi
"${compose[@]}" --env-file "$monitoring_env" -p records-observability -f "$repo_dir/compose.observability.yaml" up -d
printf 'Grafana: http://localhost:3000 (credentials: monitoring/.env)\n'
printf 'Prometheus: http://localhost:9090\n'
printf 'Restart the backend once after the first bootstrap so it loads METRICS_TOKEN.\n'

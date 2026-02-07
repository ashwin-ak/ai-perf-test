# Production-Ready Multi-Tenant Performance Testing Platform

**Created by:** Ashwin Kulkarni

A complete performance testing solution combining **Playwright** (UI behavior discovery), **JMeter** (load testing), **YAML** (configuration), and **Groovy** (dynamic control).

---

## Quick Navigation

- [Architecture](#architecture)
- [Quick Start](#quick-start)  
- [Behavior Discovery](#behavior-discovery)
- [Configuration](#configuration)
- [Running Tests](#running-tests)
- [Results](#results--reporting)
- [Maintenance](#maintenance)
- [Deployment](#production-deployment)
- [Troubleshooting](#troubleshooting)

---

## Architecture

**Core Workflow:**
```
Real UI (Playwright) → API Sequences (YAML) → Scale to Load (JMeter) → Metrics
```

**Components:**
- **Playwright:** Captures real user behavior (one user at a time)
- **JMeter:** Replays behaviors at scale (100s concurrent users)
- **YAML:** Versioned behavior definitions and tenant configs
- **Groovy:** Dynamic initialization and behavior control

---

## Quick Start

### Prerequisites

```bash
Java 11+, Node.js 14+, Apache JMeter 5.6+
```

### Installation

```bash
npm install
jmeter --version
```

### Capture Behaviors

```bash
npm run capture-behaviors
# Output → config/behaviors/v1/ui-behavior.yaml
```

### Run Smoke Test

```bash
jmeter -p jmeter.properties \
  -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
  -l results/smoke.csv \
  -Jthreads=5 -Jduration=60
```

### Generate Report

```bash
jmeter -g results/smoke.csv -o results/html-report/
open results/html-report/index.html
```

---

## Behavior Discovery

**What:** Playwright records real UI flows and extracts API sequences

**How:**
1. Test script navigates UI screens
2. Playwright intercepts all API calls
3. APIs are logged with timing & payload info
4. YAML generated with assertions & timeouts

**Behaviors Captured:**
- `login` — Authentication and setup
- `dashboard_load` — Dashboard with parallel widgets
- `search_results` — Query + parallel page loads  
- `detail_view` — Deep nested resource load
- `create_object` — Form submission
- `update_object` — Fetch, modify, verify
- `bulk_export` — Long-running async + polling

---

## Configuration

### Behaviors (YAML)

**File:** `config/behaviors/v1/ui-behavior.yaml`

```yaml
version: "1.0"
behaviors:
  login:
    enabled: true
    type: "sequential"  # sequential | parallel | mixed
    duration_ms_min: 500
    duration_ms_max: 2000
    api_sequence:
      - name: "POST /api/v1/auth/login"
        payload_size_bytes: 256
        timeout_ms: 5000
        assertions:
          - field: "response.status"
            value: 200
      - name: "GET /api/v1/auth/profile"
        timeout_ms: 3000
```

**Behavior Types:**
- **sequential:** APIs execute one-by-one
- **parallel:** All APIs execute concurrently
- **mixed:** Sequential phases with parallel sections

**Versioning:** Create `config/behaviors/v2/` for new versions, activate with:
```bash
jmeter -Jbehavior.version=v2 ...
```

### Tenants (YAML)

**File:** `config/tenants/tenants.yaml`

```yaml
tenants:
  acme-corp:
    enabled: true
    tier: "enterprise"
    baseUrl: "https://acme.saas-platform.com"
    authType: "oauth2"  # oauth2 | api-key | saml | basic
    clientId: "${ACME_CLIENT_ID}"       # From environment
    clientSecret: "${ACME_CLIENT_SECRET}"
    isolationLevel: "strong"            # strong | standard | weak
    concurrencyLimit: 500
```

**Set Environment Variables:**
```bash
# Linux/macOS
export ACME_CLIENT_ID="your-id"
export ACME_CLIENT_SECRET="your-secret"

# Windows PowerShell  
$env:ACME_CLIENT_ID="your-id"
```

### Tenant CSV

**File:** `config/tenants/tenants.csv`

```csv
tenant_name,enabled,tier,load_weight
acme-corp,true,enterprise,40
global-finance,true,enterprise,30
techstart-inc,true,mid-market,20
```

Load weight distributes concurrent users proportionally.

### Think Time Profiles

**File:** `config/timers/think-time.yaml`

```yaml
profiles:
  viewer:      # Read-intensive
    mean_ms: 3500
    stddev_ms: 500
  operator:    # Operational
    mean_ms: 2000
    stddev_ms: 400
  power_user:  # Fast users
    mean_ms: 700
    stddev_ms: 300
```

---

## Running Tests

### Basic Command

```bash
jmeter -p jmeter.properties \
  -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
  -l results/test.csv \
  -Jthreads=N -Jduration=SECONDS
```

### Test Modes

| Mode | Threads | Duration | Purpose |
|------|---------|----------|---------|
| **Smoke** | 5 | 60s | Validation |
| **Load** | 100 | 600s | Baseline |
| **Stress** | 500 | 600s | Breaking point |
| **Endurance** | 100 | 3600s+ | Stability |

### Examples

```bash
# Smoke test
jmeter -p jmeter.properties \
  -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
  -l results/smoke.csv \
  -Jthreads=5 -Jduration=60

# Load test with custom tenants
jmeter -p jmeter.properties \
  -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
  -l results/load.csv \
  -Jthreads=100 -Jduration=600 \
  -Jtenants.csv.file=config/tenants/tenants.csv
```

### Key Parameters

| Parameter | Description |
|-----------|-------------|
| `-Jthreads=N` | Concurrent virtual users |
| `-Jrampup=60` | Seconds to reach target threads |
| `-Jduration=300` | Test duration in seconds |
| `-Jbehavior.version=v1` | Behavior YAML version |

---

## Multi-Tenant Execution

**Threading Model:**
- One CSV row = One virtual user = One tenant
- 30 tenants × 5 users each = 150 threads

**Isolation Levels:**
| Level | Database | Auth | Use Case |
|-------|----------|------|----------|
| **Strong** | Separate | Separate | Enterprise |
| **Standard** | Shared (filtered) | Separate | Mid-market |
| **Weak** | Shared | Shared | SMB |

**Per-Tenant Analysis:**
```bash
grep "acme-corp" results/test.csv | \
  awk -F, '{sum+=$2; count++} END {print "Avg: " sum/count "ms"}'
```

---

## Results & Reporting

### Generated Files

```
results/
├── test.csv              # Raw results
├── jmeter.log            # Execution log
└── html-report/          # Dashboard
    └── index.html
```

### Key Metrics

| Metric | Target | Notes |
|--------|--------|-------|
| **P95 Response Time** | < 2s | User expectation |
| **P99 Response Time** | < 5s | Outlier threshold |
| **Error Rate** | < 1% | Failed requests % |
| **Throughput** | Linear scaling | Requests/sec |

### Generate Report

```bash
jmeter -g results/test.csv -o results/html-report/
open results/html-report/index.html
```

### Extract Performance Per Behavior

```bash
awk -F, 'NR>1 {
  b=$3; elapsed=$2; success=$9
  if(success=="true") {
    count[b]++; sum[b]+=elapsed
  }
} END {
  for(b in count) 
    printf "%s: %dms\n", b, sum[b]/count[b]
}' results/test.csv
```

---

## Maintenance

### Update Triggers

| Change | Action |
|--------|--------|
| UI flow changes | Add/update behavior in YAML |
| New API endpoint | Add to `api_sequence` |
| Parallelization found | Add `parallelGroup` |
| Timeout issues | Adjust `timeout_ms` |
| New tenant | Add to tenants.yaml |

### Quarterly Review

- [ ] Run Playwright capture (find UI changes)
- [ ] Compare captured APIs vs test plan
- [ ] Update timeouts based on trends
- [ ] Review error logs
- [ ] Plan next behavior version

### Versioning

```
config/behaviors/v1/    Current (production)
config/behaviors/v2/    Next (under dev)
config/behaviors/v3/    Previous (archive)
```

---

## Production Deployment

### GitHub Actions

```yaml
name: Performance Test
on:
  schedule:
    - cron: '0 2 * * *'  # Daily 2am

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      - uses: actions/setup-java@v3
        with:
          java-version: '11'
      - name: Run Test
        run: |
          jmeter -p jmeter.properties \
            -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
            -l results/test.csv \
            -Jthreads=100 -Jduration=600
        env:
          ACME_CLIENT_ID: ${{ secrets.ACME_CLIENT_ID }}
```

### Docker

```bash
docker build -t perf-test .
docker run -e ACME_CLIENT_ID=$ID \
  -v $(pwd)/results:/app/results \
  perf-test
```

### Scheduled Tests

```
Daily 2am:      Smoke test (validation)
Weekly Friday:  Load test (baseline)
Monthly:        Stress test (breaking point)
```

---

## Troubleshooting

### Common Issues

| Issue | Solution |
|-------|----------|
| **Cannot load YAML** | Check file path, validate YAML syntax |
| **Auth fails** | Verify environment variables, check tenant config |
| **Assertion failures** | Re-run Playwright capture, check API response |
| **Tests hang** | Reduce threads, check loop limits |
| **Out of memory** | Increase heap: `export HEAP="-Xmx4g"` |
| **Slow capture** | Test against localhost, add waits |

### Debug Mode

```bash
jmeter -p jmeter.properties \
  -n -t jmeter/test-plans/Performance_Test_Plan.jmx \
  -l results/debug.csv \
  -Jlog.level=DEBUG \
  -Jthreads=5 -Jduration=60
```

### Pre-Test Checklist

- [ ] JMeter installed (`jmeter --version`)
- [ ] YAML files valid (no syntax errors)
- [ ] Tenant credentials in environment
- [ ] Test file exists and readable
- [ ] Results directory writable

---

## Best Practices

**Architecture**
- Keep behaviors in YAML (not JMeter GUI)
- One CSV row = one virtual user
- Use Parallel Controller (not workarounds)
- Version control YAML + JMX

**Testing**
- Start small: smoke (5) → load (100) → stress (500)
- Run off-peak (no production impact)
- Monitor server metrics in parallel
- Compare against baseline

**Maintenance**
- Run Playwright capture quarterly
- Update behaviors when UI changes
- Archive results for trending
- Document assumptions

---

## Resources

- [DELIVERY_SUMMARY.md](DELIVERY_SUMMARY.md) — Project overview
- [docs/PROJECT_STRUCTURE.md](docs/PROJECT_STRUCTURE.md) — Directory structure
- [jmeter/TEST_PLAN_ARCHITECTURE.txt](jmeter/TEST_PLAN_ARCHITECTURE.txt) — JMeter guide
- [scripts/ci-cd/CI_CD_INTEGRATION.md](scripts/ci-cd/CI_CD_INTEGRATION.md) — CI/CD examples

---

**Status:** ✅ Complete and Production-Ready  
**Version:** 1.0  
**Created by:** Ashwin Kulkarni

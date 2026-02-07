# QUICK START GUIDE - 10 Minutes to First Performance Test

## Step 1: Prerequisites (2 minutes)

Verify installations:
```bash
java --version              # Should be Java 11+
jmeter --version           # Should be JMeter 5.6+
npm --version              # Should be Node 14+
```

Install SnakeYAML (for YAML parsing in JMeter):
```bash
# Download
wget https://repo1.maven.org/maven2/org/yaml/snakeyaml/1.32/snakeyaml-1.32.jar

# Copy to JMeter lib
cp snakeyaml-1.32.jar $JMETER_HOME/lib/
```

## Step 2: Install Node Dependencies (2 minutes)

```bash
cd /path/to/ai-perf-test
npm install
```

## Step 3: Capture One Behavior (Optional, 2 minutes)

To capture actual API sequences from your application:

```bash
# Set environment variable with app URL
export APP_URL="https://your-api.com"

# Run Playwright to capture behavior
npm run capture-behaviors -- --grep "Login"

# Output: API sequence printed to console
# Copy and add to config/behaviors/v1/ui-behavior.yaml
```

Then edit `config/behaviors/v1/ui-behavior.yaml` and add your captured behavior.

## Step 4: Set Credentials (1 minute)

```bash
# Export tenant credentials as environment variables
export ACME_CLIENT_ID="your-client-id"
export ACME_CLIENT_SECRET="your-client-secret"
export GLOBAL_FINANCE_API_KEY="your-api-key"
```

Or create `.env` file:
```
ACME_CLIENT_ID=your-client-id
ACME_CLIENT_SECRET=your-client-secret
GLOBAL_FINANCE_API_KEY=your-api-key
```

## Step 5: Run Smoke Test (1 minute)

```bash
./scripts/ci-cd/run-performance-test.sh smoke
```

This runs:
- 5 virtual users
- 10 seconds ramp-up
- 60 seconds duration
- Against the sample tenants in config/tenants/tenants.csv

Expected output:
```
════════════════ RESULTS SUMMARY ════════════════
Total Samples:    XX
Successful:       XX
Failed:           0
Error Rate:       0.00%

Response Time (ms):
  Min:            XXX
  Median:         XXX
  Max:            XXX
════════════════════════════════════════════════
✓ Results within acceptable thresholds
```

## Step 6: View Results (1 minute)

Open the HTML report:
```bash
# macOS
open results/smoke_*/html-report/index.html

# Linux
xdg-open results/smoke_*/html-report/index.html

# Windows
start results/smoke_*/html-report/index.html
```

---

## Scale Up from Here

### Run Load Test (100 users, 10 minutes)
```bash
./scripts/ci-cd/run-performance-test.sh load
```

### Run Stress Test (500 users, 10 minutes)
```bash
./scripts/ci-cd/run-performance-test.sh stress
```

### Run Against All Tenants
```bash
./scripts/ci-cd/run-performance-test.sh load \
  config/tenants/tenants.csv 600
```

### Generate More Tenants (50-100+)
```bash
python3 scripts/ci-cd/generate-tenants.py \
  --start 100 --end 150 \
  --output config/tenants/tenants-generated.yaml
```

---

## Common Tasks

### Add New Behavior
1. Run Playwright capture: `npm run capture-behaviors`
2. Copy output to `config/behaviors/v1/ui-behavior.yaml`
3. Update JMeter test plan with samplers for new behavior

### Add New Tenant
1. Edit `config/tenants/tenants.yaml`: Add new tenant config
2. Edit `config/tenants/tenants.csv`: Add CSV row
3. Set credentials in environment (if needed)
4. Re-run test

### Change User Load
```bash
# Command line override
jmeter ... -Jthreads=200 -Jrampup=120 -Jduration=600
```

### Change Think Time
```bash
# Edit config/timers/think-time.yaml
# Or override:
jmeter ... -Jthink.time.profile=peak_rush
```

---

## Key Files to Review

| File | Purpose | Edit When |
|------|---------|-----------|
| README.md | Full documentation | Need details |
| config/behaviors/v1/ui-behavior.yaml | API sequences | UI changes |
| config/tenants/tenants.yaml | Tenant definitions | Add/change tenants |
| config/timers/think-time.yaml | User pacing | Behavior changes |
| jmeter.properties | Test configuration | Change settings |

---

## Troubleshooting

**"JMeter not found"**
```bash
export PATH=$PATH:$JMETER_HOME/bin
```

**"Cannot load behavior YAML"**
- Verify SnakeYAML is in `$JMETER_HOME/lib/`
- Check YAML syntax: `yamllint config/behaviors/v1/ui-behavior.yaml`

**"Authentication fails"**
- Verify credentials in environment: `echo $ACME_CLIENT_ID`
- Check tenant authType in `config/tenants/tenants.yaml`

**"High error rate"**
- Check assertions match your API response
- Increase timeout values in YAML
- Verify tenant URLs are correct

---

## Next: Integrate with CI/CD

Once working locally, integrate with CI/CD:
- GitHub Actions: Copy `.github/workflows/performance-test.yml` from [scripts/ci-cd/CI_CD_INTEGRATION.md](scripts/ci-cd/CI_CD_INTEGRATION.md)
- Jenkins: Use `Jenkinsfile` example
- GitLab: Use `.gitlab-ci.yml` example

Schedule tests to run:
- Daily at 2am (smoke test validation)
- Weekly Friday (load test baseline)
- Monthly (stress test breaking point)

---

## Useful Commands Reference

```bash
# Behavior capture & validation
npm run capture-behaviors         # Record UI interactions
npm run validate-behavior         # Validate against JMeter results

# Test execution
./scripts/ci-cd/run-performance-test.sh smoke
./scripts/ci-cd/run-performance-test.sh load
./scripts/ci-cd/run-performance-test.sh stress
./scripts/ci-cd/run-performance-test.sh endurance

# Generate reports
jmeter -g results/jmeter-results.csv \
  -o results/html-report/

# Tenant generation
python3 scripts/ci-cd/generate-tenants.py \
  --start 100 --end 130

# Clean up
npm run clean               # Remove old results
rm -rf results/*           # Delete all results

# Debug
tail -f results/jmeter.log  # Monitor test log
grep ",false," results/jmeter-results.csv | head -10  # View failures
```

---

## Success Criteria

Your test is working when:
- ✓ Smoke test completes with 0% error rate
- ✓ HTML report generates without errors
- ✓ Response times are < 2 seconds for P95
- ✓ All configured tenants appear in results
- ✓ Multiple behaviors executed (>100 samples)

---

**Time to first test**: ~10 minutes
**Time to production**: ~1 hour (add your behaviors and tenants)

For more details, see [README.md](README.md)

# CI/CD Integration Examples

## GitHub Actions Workflow

Create `.github/workflows/performance-test.yml`:

```yaml
name: Performance Test

on:
  schedule:
    # Run daily at 2 AM UTC
    - cron: '0 2 * * *'
  
  # Allow manual trigger
  workflow_dispatch:
    inputs:
      mode:
        description: 'Test mode'
        required: true
        default: 'smoke'
        type: choice
        options:
          - smoke
          - load
          - stress
          - endurance

jobs:
  
  smoke-test:
    runs-on: ubuntu-latest
    if: github.event_name == 'schedule' || github.event.inputs.mode == 'smoke'
    
    steps:
      - uses: actions/checkout@v3
      
      - name: Set up Java
        uses: actions/setup-java@v3
        with:
          java-version: '11'
          distribution: 'temurin'
      
      - name: Cache JMeter
        uses: actions/cache@v3
        with:
          path: apache-jmeter
          key: jmeter-5.6
      
      - name: Download JMeter
        run: |
          if [ ! -d "apache-jmeter" ]; then
            wget https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-5.6.tgz
            tar -xzf apache-jmeter-5.6.tgz
            mv apache-jmeter-5.6 apache-jmeter
          fi
      
      - name: Install SnakeYAML
        run: |
          wget https://repo1.maven.org/maven2/org/yaml/snakeyaml/1.32/snakeyaml-1.32.jar
          cp snakeyaml-1.32.jar apache-jmeter/lib/
      
      - name: Run Smoke Test
        run: |
          export PATH="$PATH:$(pwd)/apache-jmeter/bin"
          bash scripts/ci-cd/run-performance-test.sh smoke \
            config/tenants/tenants.csv 60
        env:
          ACME_CLIENT_ID: ${{ secrets.ACME_CLIENT_ID }}
          ACME_CLIENT_SECRET: ${{ secrets.ACME_CLIENT_SECRET }}
          GLOBAL_FINANCE_API_KEY: ${{ secrets.GLOBAL_FINANCE_API_KEY }}
      
      - name: Generate Report
        if: always()
        run: |
          export PATH="$PATH:$(pwd)/apache-jmeter/bin"
          TIMESTAMP=$(ls -td results/smoke_* | head -1 | xargs basename)
          jmeter -g results/$TIMESTAMP/jmeter-results.csv \
            -o results/$TIMESTAMP/html-report/
      
      - name: Upload Results
        if: always()
        uses: actions/upload-artifact@v3
        with:
          name: jmeter-results-smoke
          path: results/smoke_*/
          retention-days: 30
      
      - name: Publish Report
        if: always()
        uses: actions/upload-artifact@v3
        with:
          name: jmeter-html-report
          path: results/smoke_*/html-report/
      
      - name: Comment on PR
        if: github.event_name == 'pull_request' && always()
        uses: actions/github-script@v6
        with:
          script: |
            const fs = require('fs');
            const results = fs.readFileSync('results/smoke_*/jmeter-results.csv', 'utf8');
            const lines = results.split('\n');
            const failed = lines.filter(l => l.includes(',false,')).length;
            const total = lines.length - 1;
            
            github.rest.issues.createComment({
              issue_number: context.issue.number,
              owner: context.repo.owner,
              repo: context.repo.repo,
              body: `✓ Smoke test completed\n- Samples: ${total}\n- Failed: ${failed}\n- Success Rate: ${(100*(total-failed)/total).toFixed(1)}%`
            });

  load-test:
    runs-on: ubuntu-latest
    if: github.event_name == 'workflow_dispatch' && github.event.inputs.mode == 'load'
    
    steps:
      # Same steps as smoke-test, but with 'load' mode
      - uses: actions/checkout@v3
      - name: Run Load Test
        run: bash scripts/ci-cd/run-performance-test.sh load
      # ... rest of steps

```

## Jenkins Pipeline

Create `Jenkinsfile`:

```groovy
pipeline {
  agent {
    docker {
      image 'openjdk:11-slim'
      args '-v /var/run/docker.sock:/var/run/docker.sock'
    }
  }
  
  options {
    timeout(time: 2, unit: 'HOURS')
    buildDiscarder(logRotator(numToKeepStr: '10'))
  }
  
  parameters {
    choice(name: 'MODE', choices: ['smoke', 'load', 'stress', 'endurance'], description: 'Test mode')
  }
  
  environment {
    JMETER_VERSION = '5.6'
    RESULTS_DIR = 'results/${MODE}_${BUILD_NUMBER}'
  }
  
  triggers {
    cron(env.BRANCH_NAME == 'main' ? 'H 2 * * *' : '')
  }
  
  stages {
    stage('Prepare') {
      steps {
        script {
          sh '''
            apt-get update && apt-get install -y wget
            
            # Download JMeter
            if [ ! -d "apache-jmeter" ]; then
              wget https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-${JMETER_VERSION}.tgz
              tar -xzf apache-jmeter-${JMETER_VERSION}.tgz
              mv apache-jmeter-${JMETER_VERSION} apache-jmeter
            fi
            
            # Download SnakeYAML
            wget https://repo1.maven.org/maven2/org/yaml/snakeyaml/1.32/snakeyaml-1.32.jar
            cp snakeyaml-1.32.jar apache-jmeter/lib/
          '''
        }
      }
    }
    
    stage('Validate') {
      steps {
        sh '''
          export PATH="$PATH:$(pwd)/apache-jmeter/bin"
          jmeter --version
        '''
      }
    }
    
    stage('Run Test') {
      steps {
        withCredentials([
          string(credentialsId: 'acme-client-id', variable: 'ACME_CLIENT_ID'),
          string(credentialsId: 'acme-client-secret', variable: 'ACME_CLIENT_SECRET')
        ]) {
          sh '''
            export PATH="$PATH:$(pwd)/apache-jmeter/bin"
            bash scripts/ci-cd/run-performance-test.sh ${MODE}
          '''
        }
      }
    }
    
    stage('Generate Report') {
      steps {
        sh '''
          export PATH="$PATH:$(pwd)/apache-jmeter/bin"
          jmeter -g results/${MODE}_*/jmeter-results.csv \
            -o results/${MODE}_*/html-report/
        '''
      }
    }
    
    stage('Publish Results') {
      steps {
        junit 'results/${MODE}_*/jmeter-results.xml' ?. : null
        
        publishHTML([
          reportDir: "results/${MODE}_*/html-report",
          reportFiles: 'index.html',
          reportName: "JMeter Report (${MODE})"
        ])
        
        archiveArtifacts 'results/${MODE}_*/**'
      }
    }
  }
  
  post {
    always {
      cleanWs()
    }
    
    failure {
      emailext(
        subject: "Performance Test Failed: ${env.MODE}",
        body: "Check: ${env.BUILD_URL}HTML_Report/",
        to: '${DEFAULT_RECIPIENTS}'
      )
    }
  }
}
```

## GitLab CI

Create `.gitlab-ci.yml`:

```yaml
stages:
  - test
  - report

variables:
  JMETER_VERSION: "5.6"

smoke_test:
  stage: test
  image: openjdk:11-slim
  script:
    - apt-get update && apt-get install -y wget
    - wget https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-${JMETER_VERSION}.tgz
    - tar -xzf apache-jmeter-${JMETER_VERSION}.tgz
    - export PATH="$PATH:$(pwd)/apache-jmeter-${JMETER_VERSION}/bin"
    - bash scripts/ci-cd/run-performance-test.sh smoke
  artifacts:
    paths:
      - results/smoke_*/
    reports:
      junit: results/smoke_*/jmeter-results.xml
  only:
    - main
  schedule:
    # Nightly smoke test
  retry:
    max: 2
    when: script_failure

load_test:
  stage: test
  image: openjdk:11-slim
  script:
    - apt-get update && apt-get install -y wget
    - wget https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-${JMETER_VERSION}.tgz
    - tar -xzf apache-jmeter-${JMETER_VERSION}.tgz
    - export PATH="$PATH:$(pwd)/apache-jmeter-${JMETER_VERSION}/bin"
    - bash scripts/ci-cd/run-performance-test.sh load
  artifacts:
    paths:
      - results/load_*/
  only:
    - scheduled
```

## Running Tests Locally

Quick validation:
```bash
# Smoke test (5 users, 1 minute)
./scripts/ci-cd/run-performance-test.sh smoke

# Load test (100 users, 10 minutes)
./scripts/ci-cd/run-performance-test.sh load

# Stress test (custom setup)
./scripts/ci-cd/run-performance-test.sh stress config/tenants/tenants-full.csv
```

## Monitoring & Alerts

Integrate with monitoring tools:

```bash
# Prometheus endpoint (if enabled)
curl http://localhost:9090/metrics

# Datadog integration
DD_AGENT_MAJOR_VERSION=7 \
DD_API_KEY=<key> \
DD_SITE=datadoghq.com \
bash -c "$(curl -L https://s3.amazonaws.com/dd-agent/scripts/install_agent.sh)"

# Send results to external dashboard
curl -X POST https://perf-dashboard.example.com/api/results \
  -H "Content-Type: application/json" \
  -d @results/load_*/summary.json
```

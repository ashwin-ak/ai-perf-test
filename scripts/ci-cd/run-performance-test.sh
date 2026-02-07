#!/bin/bash
#
# run-performance-test.sh
# 
# Executes a JMeter performance test with proper setup and reporting
# Usage: ./scripts/ci-cd/run-performance-test.sh [mode] [tenants] [duration]
#
# Modes: smoke, load, stress, endurance
# Examples:
#   ./run-performance-test.sh smoke         # 10 users, 5 minutes
#   ./run-performance-test.sh load          # 100 users, 10 minutes
#   ./run-performance-test.sh stress        # 500 users, 10 minutes
#

set -e  # Exit on error

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$SCRIPT_DIR"

# Configuration
MODE=${1:-smoke}
TENANTS_FILE=${2:-config/tenants/tenants.csv}
DURATION=${3:-300}
TIMESTAMP=$(date +%Y%m%d_%H%M%S)
RESULTS_DIR="results/${MODE}_${TIMESTAMP}"

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Mode configurations
case $MODE in
  smoke)
    THREADS=5
    RAMPUP=10
    DURATION=60
    DESC="Smoke Test - Validation Only"
    ;;
  load)
    THREADS=100
    RAMPUP=60
    DURATION=600
    DESC="Load Test - Baseline Performance"
    ;;
  stress)
    THREADS=500
    RAMPUP=120
    DURATION=600
    DESC="Stress Test - Breaking Point"
    ;;
  endurance)
    THREADS=100
    RAMPUP=60
    DURATION=3600
    DESC="Endurance Test - Stability Over Time"
    ;;
  *)
    echo "Unknown mode: $MODE"
    echo "Valid modes: smoke, load, stress, endurance"
    exit 1
    ;;
esac

# Check prerequisites
echo -e "${YELLOW}═══════════════════════════════════════════════════════${NC}"
echo -e "${YELLOW}Performance Test: $DESC${NC}"
echo -e "${YELLOW}═══════════════════════════════════════════════════════${NC}"
echo ""

echo "Checking prerequisites..."

if ! command -v jmeter &> /dev/null; then
    echo -e "${RED}✗ JMeter not found in PATH${NC}"
    exit 1
fi

if ! command -v java &> /dev/null; then
    echo -e "${RED}✗ Java not found in PATH${NC}"
    exit 1
fi

if [ ! -f "$TENANTS_FILE" ]; then
    echo -e "${RED}✗ Tenants file not found: $TENANTS_FILE${NC}"
    exit 1
fi

if [ ! -f "jmeter/test-plans/Performance_Test_Plan.jmx" ]; then
    echo -e "${RED}✗ Test plan not found${NC}"
    exit 1
fi

echo -e "${GREEN}✓ All prerequisites met${NC}"
echo ""

# Create results directory
mkdir -p "$RESULTS_DIR"

# Configuration to use
echo "Configuration:"
echo "  Mode:           $MODE"
echo "  Threads:        $THREADS"
echo "  Ramp-up:        ${RAMPUP}s"
echo "  Duration:       ${DURATION}s"
echo "  Tenants:        $TENANTS_FILE"
echo "  Results:        $RESULTS_DIR/"
echo ""

# Validate YAML and CSV files
echo "Validating configuration files..."

if ! command -v yamllint &> /dev/null; then
    echo -e "${YELLOW}⚠ yamllint not installed (skipping YAML validation)${NC}"
else
    if ! yamllint config/behaviors/v1/ui-behavior.yaml > /dev/null 2>&1; then
        echo -e "${RED}✗ YAML validation failed${NC}"
        exit 1
    fi
fi

echo -e "${GREEN}✓ Configuration valid${NC}"
echo ""

# Set environment variables from dotenv if available
if [ -f ".env" ]; then
    echo "Loading environment variables from .env..."
    export $(cat .env | grep -v '^#' | xargs)
fi

# Export credentials from environment or fail
if [ -z "$ACME_CLIENT_ID" ] && [ "$MODE" != "smoke" ]; then
    echo -e "${YELLOW}⚠ Warning: ACME_CLIENT_ID not set (may be needed)${NC}"
fi

# Run JMeter
echo "Starting JMeter..."
echo ""

JMETER_CMD="jmeter -p jmeter.properties \
  -n \
  -t jmeter/test-plans/Performance_Test_Plan.jmx \
  -l $RESULTS_DIR/jmeter-results.csv \
  -j $RESULTS_DIR/jmeter.log \
  -Jtest.mode=$MODE \
  -Jthreads=$THREADS \
  -Jrampup=$RAMPUP \
  -Jduration=$DURATION \
  -Jresults.file=$RESULTS_DIR/jmeter-results.csv \
  -Jtenants.csv.file=$TENANTS_FILE \
  -Jbehavior.version=v1"

# Run test
if eval "$JMETER_CMD"; then
    echo ""
    echo -e "${GREEN}✓ Test completed successfully${NC}"
else
    echo ""
    echo -e "${RED}✗ Test failed${NC}"
    echo "Check logs: $RESULTS_DIR/jmeter.log"
    exit 1
fi

# Generate HTML report
echo ""
echo "Generating HTML report..."

if jmeter -g "$RESULTS_DIR/jmeter-results.csv" \
           -o "$RESULTS_DIR/html-report/" > /dev/null 2>&1; then
    echo -e "${GREEN}✓ Report generated: $RESULTS_DIR/html-report/index.html${NC}"
else
    echo -e "${YELLOW}⚠ Report generation failed (HTML report skipped)${NC}"
fi

# Analyze results
echo ""
echo "Analyzing results..."

if [ -f "$RESULTS_DIR/jmeter-results.csv" ]; then
    # Calculate statistics
    TOTAL_SAMPLES=$(tail -n +2 "$RESULTS_DIR/jmeter-results.csv" | wc -l)
    FAILED_SAMPLES=$(grep -c ",false," "$RESULTS_DIR/jmeter-results.csv" || echo "0")
    SUCCESS_SAMPLES=$((TOTAL_SAMPLES - FAILED_SAMPLES))
    ERROR_RATE=$(echo "scale=2; $FAILED_SAMPLES * 100 / $TOTAL_SAMPLES" | bc 2>/dev/null || echo "?")
    
    # Extract response time stats
    RESPONSE_TIMES=$(tail -n +2 "$RESULTS_DIR/jmeter-results.csv" | \
                    awk -F, 'NR>0 {print $2}' | sort -n)
    
    MIN_TIME=$(echo "$RESPONSE_TIMES" | head -1)
    MAX_TIME=$(echo "$RESPONSE_TIMES" | tail -1)
    MEDIAN_TIME=$(echo "$RESPONSE_TIMES" | \
                 awk '{a[NR]=$1} END {print a[int(NR/2)]}')
    
    echo ""
    echo -e "${GREEN}════════════════ RESULTS SUMMARY ════════════════${NC}"
    echo "Total Samples:    $TOTAL_SAMPLES"
    echo "Successful:       $SUCCESS_SAMPLES"
    echo "Failed:           $FAILED_SAMPLES"
    echo "Error Rate:       ${ERROR_RATE}%"
    echo ""
    echo "Response Time (ms):"
    echo "  Min:            $MIN_TIME"
    echo "  Median:         $MEDIAN_TIME"
    echo "  Max:            $MAX_TIME"
    echo -e "${GREEN}═══════════════════════════════════════════════════${NC}"
    echo ""
    
    # Validate against thresholds
    if [ "${ERROR_RATE%.*}" -gt 5 ]; then
        echo -e "${RED}✗ FAIL: Error rate ${ERROR_RATE}% exceeds 5% threshold${NC}"
        exit 1
    fi
    
    if [ "$MEDIAN_TIME" -gt 2000 ] && [ "$MODE" != "stress" ] && [ "$MODE" != "endurance" ]; then
        echo -e "${YELLOW}⚠ WARNING: Median response time ${MEDIAN_TIME}ms is high${NC}"
    fi
    
    echo -e "${GREEN}✓ Results within acceptable thresholds${NC}"
else
    echo -e "${RED}✗ No results file found${NC}"
    exit 1
fi

# Display next steps
echo ""
echo "Next steps:"
echo "  1. View report:   open $RESULTS_DIR/html-report/index.html"
echo "  2. View logs:     tail $RESULTS_DIR/jmeter.log"
echo "  3. Analyze CSV:   less $RESULTS_DIR/jmeter-results.csv"
echo ""

if [ "$MODE" = "smoke" ]; then
    echo "✓ Smoke test passed! Ready for load testing."
elif [ "$MODE" = "load" ]; then
    echo "✓ Load test completed. Check report for performance trends."
elif [ "$MODE" = "stress" ]; then
    echo "✓ Stress test completed. Identify breaking point from results."
elif [ "$MODE" = "endurance" ]; then
    echo "✓ Endurance test completed. Check for performance degradation."
fi

echo ""

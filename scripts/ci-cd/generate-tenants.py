#!/bin/bash
#
# generate-tenants.py
#
# Script to generate multiple tenant configurations for scaling
# Usage: python3 scripts/generate-tenants.py --start 100 --end 130 --output config/tenants/tenants-generated.yaml
#

import argparse
import yaml
import sys

def generate_tenants(start, end, output_file, template):
    """Generate tenant configurations from template"""
    
    tenants = {}
    
    for i in range(start, end + 1):
        tenant_id = f"tenant-{i:03d}"
        
        # Create tenant from template
        tenant_config = template.copy()
        
        # Customize for this tenant
        tenant_config['baseUrl'] = tenant_config['baseUrl'].replace('{id}', str(i))
        tenant_config['dataPool'] = f"scale-pool-{i % 5}"  # Distribute across 5 pools
        
        headers = tenant_config.get('headers', {})
        headers['X-Tenant-ID'] = f"tenant-{i:03d}"
        tenant_config['headers'] = headers
        
        tenants[tenant_id] = tenant_config
    
    return tenants

def main():
    parser = argparse.ArgumentParser(description='Generate tenant configurations')
    parser.add_argument('--start', type=int, required=True, help='Start tenant number')
    parser.add_argument('--end', type=int, required=True, help='End tenant number')
    parser.add_argument('--output', required=True, help='Output YAML file')
    parser.add_argument('--tier', default='smb', help='Tenant tier')
    parser.add_argument('--region', default='us-east-1', help='Tenant region')
    parser.add_argument('--auth', default='api-key', help='Auth type')
    
    args = parser.parse_args()
    
    # Template for generated tenants
    template = {
        'enabled': True,
        'tier': args.tier,
        'region': args.region,
        'baseUrl': 'https://tenant-{id}.saas-platform.com',
        'authType': args.auth,
        'apiKey': '${SCALE_API_KEY_%d}' % args.start,
        'headers': {
            'X-API-Version': '1.0',
            'User-Agent': 'PerfTest/1.0'
        },
        'dataPool': 'scale-pool',
        'isolationLevel': 'weak',
        'concurrencyLimit': 10
    }
    
    # Generate tenants
    tenants = generate_tenants(args.start, args.end, args.output, template)
    
    # Create YAML structure
    yaml_data = {
        'version': '1.0',
        'lastUpdated': '2026-02-08',
        'generatedTenants': {
            'start': args.start,
            'end': args.end,
            'count': len(tenants)
        },
        'tenants': tenants
    }
    
    # Write YAML
    try:
        with open(args.output, 'w') as f:
            yaml.dump(yaml_data, f, default_flow_style=False, sort_keys=False)
        
        print(f"✓ Generated {len(tenants)} tenants ({args.start}-{args.end})")
        print(f"✓ Written to {args.output}")
        
    except Exception as e:
        print(f"✗ Error writing output file: {e}", file=sys.stderr)
        sys.exit(1)

if __name__ == '__main__':
    main()

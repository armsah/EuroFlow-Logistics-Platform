import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

import {
  options as performanceOptions,
  baseUrl,
  accessToken,
  profile,
} from './config.js';

export const options = performanceOptions;

const successfulRequests = new Counter('logistics_successful_requests');
const failedRequests = new Counter('logistics_failed_requests');
const workflowSuccess = new Rate('logistics_iteration_success');

const ordersLatency = new Trend('orders_latency', true);
const inventoryLatency = new Trend('inventory_latency', true);
const shipmentsLatency = new Trend('shipments_latency', true);

const services = [
  {
    name: 'orders',
    path: '/api/v1/orders',
    latency: ordersLatency,
  },
  {
    name: 'inventory',
    path: '/api/v1/inventory',
    latency: inventoryLatency,
  },
  {
    name: 'shipments',
    path: '/api/v1/shipments',
    latency: shipmentsLatency,
  },
];

function requestParameters(service, phase = 'workload') {
  return {
    headers: {
      Authorization: `Bearer ${accessToken}`,
      Accept: 'application/json',
    },
    tags: {
      service,
      phase,
      name: `${service}_list`,
    },
    timeout: '10s',
    redirects: 0,
  };
}

export function setup() {
  const health = http.get(`${baseUrl}/healthz`, {
    timeout: '10s',
    responseType: 'text',
    tags: {
      service: 'gateway',
      phase: 'preflight',
      name: 'gateway_health',
    },
  });

  if (health.status !== 200) {
    throw new Error(`Gateway readiness failed: HTTP ${health.status}`);
  }

  for (const service of services) {
    const response = http.get(
      `${baseUrl}${service.path}`,
      requestParameters(service.name, 'preflight'),
    );

    if (response.status !== 200) {
      throw new Error(
        `${service.name} authentication failed: HTTP ${response.status}`,
      );
    }
  }

  console.log(`Performance preflight passed. Profile: ${profile}`);
}

export default function () {
  let iterationPassed = true;

  group('Authenticated logistics API requests', () => {
    const requests = services.map((service) => ({
      method: 'GET',
      url: `${baseUrl}${service.path}`,
      params: requestParameters(service.name, 'workload'),
    }));

    const responses = http.batch(requests);

    responses.forEach((response, index) => {
      const service = services[index];

      service.latency.add(response.timings.duration);

      const passed = check(response, {
        [`${service.name}: HTTP 200`]: (r) => r.status === 200,
      });

      if (passed) {
        successfulRequests.add(1);
      } else {
        failedRequests.add(1);
        iterationPassed = false;
      }
    });
  });

  workflowSuccess.add(iterationPassed);

  sleep(1);
}

export function handleSummary(data) {
  const reportDir = __ENV.K6_REPORT_DIR || "/reports";
  const metrics = data.metrics;

  const summary = {
    profile,
    generatedAt: new Date().toISOString(),
    durationMs: data.state.testRunDurationMs,
    metrics,
  };

  function value(metric, key) {
    return metrics[metric]?.values?.[key] ?? 0;
  }

  const thresholds = [];

  for (const [name, metric] of Object.entries(metrics)) {
    for (const [expression, result] of Object.entries(
      metric.thresholds || {},
    )) {
      thresholds.push({
        metric: name,
        expression,
        passed: result.ok,
      });
    }
  }

  summary.thresholds = thresholds;

  const lines = [
    '',
    '========== EUROFLOW PERFORMANCE SUMMARY ==========',
    `Profile: ${profile}`,
    `Duration: ${(summary.durationMs / 1000).toFixed(2)} seconds`,
    `HTTP requests: ${value('http_reqs{phase:workload}', 'count')}`,
    `Requests/second: ${value('http_reqs{phase:workload}', 'rate').toFixed(2)}`,
    `Failure rate: ${(value('http_req_failed{phase:workload}', 'rate') * 100).toFixed(3)}%`,
    `Average latency: ${value('http_req_duration{phase:workload}', 'avg').toFixed(2)} ms`,
    `P95 latency: ${value('http_req_duration{phase:workload}', 'p(95)').toFixed(2)} ms`,
    `P99 latency: ${value('http_req_duration{phase:workload}', 'p(99)').toFixed(2)} ms`,
    `Orders P95: ${value('orders_latency', 'p(95)').toFixed(2)} ms`,
    `Inventory P95: ${value('inventory_latency', 'p(95)').toFixed(2)} ms`,
    `Shipments P95: ${value('shipments_latency', 'p(95)').toFixed(2)} ms`,
    `Completed iterations: ${value('iterations', 'count')}`,
    `Peak virtual users: ${value('vus', 'max')}`,
    '',
    'Threshold results:',
    ...thresholds.map((threshold) =>
      `${threshold.passed ? 'PASS' : 'FAIL'} ${threshold.metric}: ${threshold.expression}`,
    ),
    '==================================================',
    '',
  ];

  return {
    stdout: lines.join('\n'),
    [`${reportDir}/${profile}-summary.json`]: JSON.stringify(summary, null, 2),
    [`${reportDir}/${profile}-summary.txt`]: lines.join('\n'),
  };
}

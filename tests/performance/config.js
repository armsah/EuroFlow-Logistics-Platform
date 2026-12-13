const profiles = {
  smoke: {
    executor: 'constant-vus',
    vus: 1,
    duration: '15s',
    gracefulStop: '10s',
  },

  load: {
    executor: 'ramping-vus',
    startVUs: 0,
    stages: [
      { duration: '15s', target: 10 },
      { duration: '45s', target: 10 },
      { duration: '15s', target: 20 },
      { duration: '45s', target: 20 },
      { duration: '15s', target: 0 },
    ],
    gracefulRampDown: '10s',
    gracefulStop: '10s',
  },

  stress: {
    executor: 'ramping-vus',
    startVUs: 0,
    stages: [
      { duration: '15s', target: 10 },
      { duration: '30s', target: 25 },
      { duration: '30s', target: 50 },
      { duration: '30s', target: 75 },
      { duration: '30s', target: 100 },
      { duration: '30s', target: 100 },
      { duration: '15s', target: 0 },
    ],
    gracefulRampDown: '15s',
    gracefulStop: '15s',
  },
};

export const profile = __ENV.K6_PROFILE || 'smoke';

if (!profiles[profile]) {
  throw new Error(`Unsupported performance profile: ${profile}`);
}

export const baseUrl = (
  __ENV.K6_BASE_URL || 'http://host.docker.internal:4200'
).replace(/\/+$/, '');

export const accessToken = __ENV.K6_ACCESS_TOKEN;

if (!accessToken) {
  throw new Error('K6_ACCESS_TOKEN is required');
}

const stress = profile === 'stress';

export const options = {
  scenarios: {
    logistics_api: profiles[profile],
  },

  thresholds: {
    'http_req_failed{phase:workload}': [
      stress ? 'rate<0.05' : 'rate<0.01',
    ],

    'http_req_duration{phase:workload}': [
      stress ? 'p(95)<2000' : 'p(95)<500',
      stress ? 'p(99)<5000' : 'p(99)<1000',
    ],

    'http_req_duration{phase:preflight}': ['max<10000'],
    'http_req_failed{phase:preflight}': ['rate==0'],
    checks: [
      stress ? 'rate>0.95' : 'rate>0.99',
    ],

    'http_req_duration{service:orders,phase:workload}': [
      stress ? 'p(95)<2000' : 'p(95)<500',
    ],

    'http_req_duration{service:inventory,phase:workload}': [
      stress ? 'p(95)<2000' : 'p(95)<500',
    ],

    'http_req_duration{service:shipments,phase:workload}': [
      stress ? 'p(95)<2000' : 'p(95)<500',
    ],

    'http_reqs{phase:workload}': ['count>0'],
  },

  summaryTrendStats: [
    'avg',
    'min',
    'med',
    'max',
    'p(90)',
    'p(95)',
    'p(99)',
  ],

  discardResponseBodies: true,
  insecureSkipTLSVerify: false,
};

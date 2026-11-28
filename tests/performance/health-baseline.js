import http from 'k6/http';
import { check, sleep } from 'k6';

const baseUrl = (__ENV.BASE_URL || 'http://127.0.0.1:8182').replace(/\/$/, '');

export const options = {
  stages: [
    { duration: '10s', target: 5 },
    { duration: '20s', target: 5 },
    { duration: '5s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
};

export default function () {
  const response = http.get(`${baseUrl}/api/v1/health`, {
    tags: { endpoint: 'public-health' },
  });
  check(response, {
    'health returns HTTP 200': (result) => result.status === 200,
    'health payload reports UP': (result) => result.body.includes('"status":"UP"'),
  });
  sleep(1);
}

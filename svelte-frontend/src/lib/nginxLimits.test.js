import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const nginx = readFileSync(new URL('../../nginx.conf', import.meta.url), 'utf8');
const props = readFileSync(new URL('../../../javapi/src/main/resources/application.properties', import.meta.url), 'utf8');

const mib = (text) => Number(/^(\d+)M$/.exec(text)[1]);

test('container nginx body limit fits six 1 MB files plus multipart overhead and matches the backend request limit', () => {
  const perFile = mib(/max-file-size=(\d+)MB/.exec(props)[1] + 'M');
  const request = mib(/max-request-size=(\d+)MB/.exec(props)[1] + 'M');
  assert.equal(perFile, 1);
  assert.ok(request >= 6 * perFile + 0.5);
  const limits = [...nginx.matchAll(/client_max_body_size\s+(\d+M);/g)].map(match => mib(match[1]));
  assert.equal(limits.length, 2, 'upload locations /v2/ and /extract/');
  for (const limit of limits) assert.equal(limit, request);
});

test('container nginx sends one year of HSTS for HTTPS requests only', () => {
  const headers = nginx.match(/^\s*add_header\s+Strict-Transport-Security\b[^;]*;/gim) ?? [];
  assert.deepEqual(headers.map(line => line.trim()), ['add_header Strict-Transport-Security $hsts_header always;']);
  assert.doesNotMatch(nginx, /includeSubDomains/i);

  const map = /map "\$scheme:\$http_x_forwarded_proto" \$hsts_header\s*\{([^}]*)\}/.exec(nginx);
  assert.ok(map);
  assert.match(map[1], /^\s*default "";/m);
  assert.match(map[1], /^\s*~\^https: "max-age=31536000";/m);
  const forwarded = /^\s*"~\*([^"]+)" "max-age=31536000";/m.exec(map[1]);
  assert.ok(forwarded);
  const matchesForwardedHttps = new RegExp(forwarded[1], 'i');
  for (const proto of ['https', 'HTTPS', 'https, https', 'HTTPS , http']) {
    assert.ok(matchesForwardedHttps.test('http:' + proto), proto);
  }
  for (const proto of ['', 'http', 'http, https', 'httpsx']) {
    assert.ok(!matchesForwardedHttps.test('http:' + proto), proto);
  }
});

import test from 'node:test';
import assert from 'node:assert/strict';
import { readJson, responseError, unexpectedResponseError } from './apiResponse.js';

test('a plain-text refusal does not throw and becomes a readable Portuguese error', async () => {
  const response = new Response('Invalid CORS request', { status: 403 });
  const json = await readJson(response);
  assert.equal(json, null);
  const err = responseError(response, json, 'Erro desconhecido');
  assert.match(err.message, /recusou o pedido/);
  assert.doesNotMatch(err.message, /expected pattern/);
  assert.equal(err.errorCode, 'HTTP_403');
  assert.equal(err.details, null);
});

test('an HTML proxy error page is not shown to the user', async () => {
  const response = new Response('<html><body>502 Bad Gateway</body></html>', { status: 502 });
  const err = responseError(response, await readJson(response), 'Erro desconhecido');
  assert.match(err.message, /erro 502/);
  assert.doesNotMatch(err.message, /html/i);
});

test('the server\'s own JSON message and code are kept', async () => {
  const body = { message: 'Arquivo inválido', errorCode: 'INVALID_FILE', details: ['x'] };
  const response = new Response(JSON.stringify(body), { status: 400 });
  const err = responseError(response, await readJson(response), 'Erro desconhecido');
  assert.equal(err.message, 'Arquivo inválido');
  assert.equal(err.errorCode, 'INVALID_FILE');
  assert.deepEqual(err.details, ['x']);
});

test('a successful answer without JSON is reported, not parsed', async () => {
  const response = new Response('', { status: 200 });
  assert.equal(await readJson(response), null);
  assert.match(unexpectedResponseError(response).message, /inesperado/);
});

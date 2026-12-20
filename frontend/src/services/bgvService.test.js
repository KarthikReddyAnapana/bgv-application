import assert from 'node:assert/strict';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import axios from 'axios';
import { createServer } from 'vite';

test('user management fetches all pages and rejects incomplete responses', async () => {
  const originalAdapter = axios.defaults.adapter;
  const originalStorage = globalThis.sessionStorage;
  const offsets = [];
  let incomplete = false;
  globalThis.sessionStorage = { getItem: () => null };
  axios.defaults.adapter = async (config) => {
    const { offset, limit } = config.params;
    offsets.push(offset);
    const count = incomplete ? 0 : Math.min(limit, 201 - offset);
    return {
      config,
      status: 200,
      statusText: 'OK',
      headers: {},
      data: { success: true, total: 201, data: Array.from({ length: count }, (_, i) => ({ id: offset + i })) }
    };
  };
  const server = await createServer({
    root: fileURLToPath(new URL('../..', import.meta.url)),
    configFile: false,
    server: { middlewareMode: true },
    appType: 'custom'
  });
  try {
    const { bgvService } = await server.ssrLoadModule('/src/services/bgvService.js');
    const result = await bgvService.getAllUsers();
    assert.deepEqual(offsets, [0, 200]);
    assert.equal(result.data.data.length, 201);
    assert.equal(result.data.data[200].id, 200);
    incomplete = true;
    await assert.rejects(bgvService.getAllUsers(), /Incomplete paginated response/);
  } finally {
    await server.close();
    axios.defaults.adapter = originalAdapter;
    if (originalStorage === undefined) delete globalThis.sessionStorage;
    else globalThis.sessionStorage = originalStorage;
  }
});

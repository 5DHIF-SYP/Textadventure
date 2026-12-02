import assert from 'node:assert/strict';
import { spawn, spawnSync } from 'node:child_process';
import { once } from 'node:events';
import { mkdtemp, mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { basename, dirname, join, resolve } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import test from 'node:test';

// Explicit opt-in integration check: missing nginx is a failure, never a skipped test.
// No production sessions/gameplay are created; the upstream below is a transport fixture.
for (const config of ['../nginx/default.conf.template', '../../Docker/nginx.conf']) {
test(`E13-08: ${config} forwards private SSE promptly and closes upstream`, async () => {
  const binary = process.env.NGINX_BINARY || 'nginx';
  const directory = await mkdtemp(join(tmpdir(), 'textadventure-proxy-'));
  let nginx;
  let upstream;
  let diagnostics = '';
  let streamClosed = false;
  const token = 'test-fixture-only';
  try {
    upstream = createServer((request, response) => {
      if (request.url === '/api/hello') {
        response.writeHead(200, { 'Content-Type': 'application/json' });
        response.end('{"message":"fixture"}');
      } else if (request.headers.authorization !== `Bearer ${token}`) {
        response.writeHead(401, { 'Content-Type': 'application/json', 'WWW-Authenticate': 'Bearer' });
        response.end('{"message":"unauthorized fixture"}');
      } else if (request.url !== '/api/realtime') {
        response.writeHead(400); response.end('selector rejected');
      } else {
        assert.equal(request.httpVersion, '1.1');
        assert.notEqual(request.headers.connection, 'close');
        assert.equal(request.headers.upgrade, undefined);
        assert.ok(request.headers['x-forwarded-for']);
        response.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-store' });
        // Deliberately omit X-Accel-Buffering to verify nginx's own configuration.
        response.write('event: resync-required\ndata: {"protocolVersion":1}\n\n');
        const heartbeat = setInterval(() => response.write(':keepalive\n\n'), 50);
        response.on('close', () => { streamClosed = true; clearInterval(heartbeat); });
      }
    });
    upstream.listen(0, '127.0.0.1');
    await once(upstream, 'listening');
    const upstreamPort = upstream.address().port;
    const reservation = createServer();
    reservation.listen(0, '127.0.0.1'); await once(reservation, 'listening');
    const proxyPort = reservation.address().port;
    await new Promise((resolve) => reservation.close(resolve));
    await mkdir(join(directory, 'logs'));
    await mkdir(join(directory, 'temp'));
    const template = (await readFile(new URL(config, import.meta.url), 'utf8'))
      .replaceAll('${NGINX_LOCAL_RESOLVERS}', '127.0.0.1')
      .replaceAll('${BACKEND_URL}', `http://127.0.0.1:${upstreamPort}`)
      .replaceAll('http://backend:8080', `http://127.0.0.1:${upstreamPort}`)
      .replace('listen 80;', `listen 127.0.0.1:${proxyPort};`);
    await writeFile(join(directory, 'nginx.conf'),
      `daemon off;\nmaster_process off;\npid nginx.pid;\nerror_log logs/error.log warn;\nevents {}\nhttp { access_log off;\n${template}\n}\n`);
    const args = ['-p', directory.replaceAll('\\', '/') + '/', '-c', 'nginx.conf'];
    const syntax = spawnSync(binary, [...args, '-t'], { encoding: 'utf8', windowsHide: true });
    assert.equal(syntax.error, undefined, `Cannot execute nginx: ${syntax.error?.message}`);
    assert.equal(syntax.status, 0, syntax.stderr);
    nginx = spawn(binary, args, { cwd: directory, windowsHide: true, stdio: ['ignore', 'ignore', 'pipe'] });
    nginx.stderr.on('data', (data) => { diagnostics += data.toString(); });
    const base = `http://127.0.0.1:${proxyPort}`;
    let ready = false;
    for (let attempt = 0; attempt < 50; attempt++) {
      try {
        const response = await fetch(`${base}/api/hello`, { signal: AbortSignal.timeout(500) });
        assert.deepEqual(await response.json(), { message: 'fixture' }); ready = true; break;
      } catch { await delay(50); }
    }
    assert.ok(ready, `nginx did not start: ${diagnostics}`);
    const unauthorized = await fetch(`${base}/api/realtime`, { signal: AbortSignal.timeout(2000) });
    assert.equal(unauthorized.status, 401);
    assert.equal(unauthorized.headers.get('www-authenticate'), 'Bearer');
    await unauthorized.body.cancel();
    const invalid = await fetch(`${base}/api/realtime?playerId=other`, {
      headers: { Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(2000),
    });
    assert.equal(invalid.status, 400); await invalid.body.cancel();

    const controller = new AbortController();
    const deadline = setTimeout(() => controller.abort(), 3000);
    try {
      const response = await fetch(`${base}/api/realtime`, {
        headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream', 'Accept-Encoding': 'gzip' },
        signal: controller.signal,
      });
      assert.equal(response.status, 200);
      assert.equal(response.headers.get('content-type'), 'text/event-stream');
      assert.equal(response.headers.get('cache-control'), 'no-store');
      assert.equal(response.headers.get('x-accel-buffering'), 'no');
      assert.equal(response.headers.get('content-encoding'), null);
      const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
      let received = '';
      while (!received.includes(':keepalive\n\n')) {
        const part = await reader.read(); assert.equal(part.done, false); received += part.value;
      }
      assert.ok(received.includes('event: resync-required\ndata: {"protocolVersion":1}\n\n'));
      controller.abort(); await reader.cancel().catch(() => {});
    } finally { clearTimeout(deadline); controller.abort(); }
    for (let attempt = 0; attempt < 40 && !streamClosed; attempt++) await delay(50);
    assert.ok(streamClosed, 'Client cancellation did not close the upstream stream');
  } finally {
    if (nginx && nginx.exitCode === null) {
      const exited = once(nginx, 'exit'); nginx.kill(); await exited;
    }
    if (upstream) { upstream.closeAllConnections(); await new Promise((resolve) => upstream.close(resolve)); }
    assert.equal(resolve(dirname(directory)), resolve(tmpdir()));
    assert.ok(basename(directory).startsWith('textadventure-proxy-'));
    await rm(directory, { recursive: true, force: true });
  }
});
}

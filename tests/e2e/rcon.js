const net = require('net');

function encode(id, type, body) {
  const b = Buffer.from(String(body), 'utf8');
  const len = 4 + 4 + b.length + 2;
  const buf = Buffer.alloc(4 + len);
  buf.writeInt32LE(len, 0);
  buf.writeInt32LE(id, 4);
  buf.writeInt32LE(type, 8);
  b.copy(buf, 12);
  return buf;
}

function rcon(commands, opts = {}) {
  const host = opts.host || '127.0.0.1';
  const port = opts.port || 25575;
  const password = opts.password || 'active';
  return new Promise((resolve, reject) => {
    const socket = net.connect(port, host);
    let buffer = Buffer.alloc(0);
    let authResolve, authReject;
    const authPromise = new Promise((res, rej) => { authResolve = res; authReject = rej; });
    let waiting = null;
    let timer = null;
    const finishResponse = () => {
      if (!waiting) return;
      clearTimeout(timer);
      const w = waiting; waiting = null;
      const text = w.chunks.join('');
      w.resolve(text);
    };
    socket.on('data', (data) => {
      buffer = Buffer.concat([buffer, data]);
      while (buffer.length >= 4) {
        const len = buffer.readInt32LE(0);
        if (buffer.length < 4 + len) break;
        const id = buffer.readInt32LE(4);
        const type = buffer.readInt32LE(8);
        const body = buffer.slice(12, 4 + len - 2).toString('utf8');
        buffer = buffer.slice(4 + len);
        if (type === 2) { if (id === 1) authResolve(true); else if (id === -1) authReject(new Error('RCON auth failed')); }
        else if (type === 0 && id === 1) { /* auth request response */ }
        else if (type === 0 && waiting && id === waiting.id) {
          waiting.chunks.push(body);
          if (timer) clearTimeout(timer);
          timer = setTimeout(finishResponse, 350);
        }
      }
    });
    socket.on('error', (e) => { authReject(e); if (waiting) waiting.reject(e); });
    socket.on('connect', async () => {
      socket.write(encode(1, 3, password));
      try { await authPromise; } catch (e) { reject(e); socket.destroy(); return; }
      const results = [];
      for (let i = 0; i < commands.length; i++) {
        const cmd = commands[i];
        const id = 10 + i;
        const resp = await new Promise((res, rej) => {
          waiting = { id, chunks: [], resolve: res, reject: rej };
          socket.write(encode(id, 2, cmd));
          timer = setTimeout(finishResponse, 8000);
        });
        results.push({ cmd, response: resp.replace(/\u00a7./g, '') });
      }
      socket.end();
      resolve(results);
    });
  });
}
module.exports = { rcon };
if (require.main === module) {
  const cmds = process.argv.slice(2);
  rcon(cmds).then(results => {
    for (const r of results) console.log('> ' + r.cmd + '\n' + r.response + '\n');
  }).catch(e => { console.error('RCON ERROR', e.message); process.exit(1); });
}

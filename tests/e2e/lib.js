const mineflayer = require('mineflayer');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function extractChat(value) {
  if (value === null || value === undefined) return '';
  if (typeof value === 'string') {
    const stripped = value.replace(/§./g, '');
    if (stripped.trim().startsWith('{') || stripped.trim().startsWith('[')) {
      try { return extractChat(JSON.parse(stripped)); } catch (e) { return stripped; }
    }
    if (stripped.trim().startsWith('"')) {
      try { return extractChat(JSON.parse(stripped)); } catch (e) { return stripped; }
    }
    return stripped;
  }
  if (Array.isArray(value)) return value.map(extractChat).join('');
  if (typeof value === 'object') {
    if (value.json !== undefined) return extractChat(value.json);
    if (value.value !== undefined && value.type !== undefined) return extractChat(value.value);
    let out = '';
    if (typeof value.text === 'string') out += value.text;
    if (value[''] !== undefined) out += extractChat(value['']);
    if (Array.isArray(value.extra)) out += value.extra.map(extractChat).join('');
    if (Array.isArray(value.value) && out === '') out += value.value.map(extractChat).join('');
    if (value.value && typeof value.value === 'object' && out === '') out += extractChat(value.value);
    return out.replace(/§./g, '');
  }
  return String(value);
}

function titleText(win) {
  try {
    if (!win || !win.title) return '';
    return extractChat(win.title);
  } catch (e) { return ''; }
}

class TBot {
  constructor(name, version = '1.21.11') {
    this.name = name;
    this.version = version;
    this.logs = [];
    this.windows = [];
    this.healthLog = [];
    this.bot = null;
  }
  async connect() {
    this.bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: this.name, version: this.version, auth: 'offline' });
    this.bot.on('messagestr', (m) => this.logs.push({ t: Date.now(), m }));
    this.bot.on('windowOpen', (w) => this.windows.push(w));
    this.bot.on('health', () => this.healthLog.push(this.bot.health));
    this.bot.on('kicked', (r) => console.log(`[${this.name}] KICKED`, JSON.stringify(r).slice(0, 300)));
    this.bot.on('error', (e) => console.log(`[${this.name}] ERROR`, e.message));
    await new Promise((resolve, reject) => {
      const to = setTimeout(() => reject(new Error(this.name + ' spawn timeout')), 30000);
      this.bot.once('spawn', () => { clearTimeout(to); resolve(); });
    });
    await sleep(1500);
    return this;
  }
  chat(msg) { this.logs.push({ t: Date.now(), m: '>> ' + msg, own: true }); this.bot.chat(msg); }
  mark() { return this.logs.length; }
  since(mark) { return this.logs.slice(mark); }
  findSince(mark, substr) { return this.logs.slice(mark).find(x => x.m.includes(substr)); }
  async waitChat(substr, mark = 0, timeout = 5000) {
    const end = Date.now() + timeout;
    while (Date.now() < end) {
      const hit = this.logs.slice(mark).find(x => x.m.includes(substr));
      if (hit) return hit;
      await sleep(50);
    }
    throw new Error(`${this.name}: chat not found "${substr}" since ${mark}; recent: ` + this.logs.slice(-8).map(x => x.m).join(' | '));
  }
  async waitWindow(part = '', timeout = 5000) {
    const end = Date.now() + timeout;
    while (Date.now() < end) {
      const idx = this.windows.findIndex(w => titleText(w).includes(part));
      if (idx >= 0) return this.windows.splice(idx, 1)[0];
      await sleep(40);
    }
    throw new Error(`${this.name}: window "${part}" not found; open: ` + this.windows.map(w => titleText(w)).join(', ') + '; recent: ' + this.logs.slice(-6).map(x => x.m).join(' | '));
  }
  async cmdWindow(cmd, part = '', timeout = 5000) {
    this.bot.chat(cmd);
    return this.waitWindow(part, timeout);
  }
  async clickRaw(slot, button = 0, mode = 0) {
    try {
      await this.bot.clickWindow(slot, button, mode);
    } catch (e) {
      // Protocol <= 1.16.5: the click is applied (window opens/closes) but the server's transaction
      // confirmation can race with the window change. Mineflayer then throws even though it worked.
      if (!/didn't respond to transaction|Server rejected transaction/.test(e.message || '')) throw e;
    }
    await sleep(250);
  }
  async click(slot, button = 0, mode = 0) {
    await this.clickRaw(slot, button, mode);
  }
  async clickOpen(slot, part = '', button = 0, mode = 0, timeout = 5000) {
    const beforeId = this.bot.currentWindow ? this.bot.currentWindow.id : null;
    let queueWin = null;
    this.waitWindow(part, timeout).then(w => { queueWin = w; }).catch(() => {});
    await this.clickRaw(slot, button, mode);
    const end = Date.now() + timeout;
    while (Date.now() < end) {
      if (queueWin) { await sleep(120); return queueWin; }
      const cw = this.bot.currentWindow;
      if (cw && titleText(cw).includes(part) && (beforeId === null || cw.id !== beforeId)) {
        await sleep(150);
        return cw;
      }
      await sleep(40);
    }
    if (queueWin) return queueWin;
    throw new Error(`${this.name}: window "${part}" not found after click on ${slot}; open: ` + this.windows.map(w => titleText(w)).join(', ') + '; current: ' + (this.bot.currentWindow ? titleText(this.bot.currentWindow) : 'none') + '; recent: ' + this.logs.slice(-6).map(x => x.m).join(' | '));
  }
  async cmd(cmd) { this.bot.chat(cmd); await sleep(300); }
  async look(yaw, pitch) { await this.bot.look(yaw, pitch, true); }
  pos() { const p = this.bot.entity.position; return { x: Math.round(p.x * 100) / 100, y: Math.round(p.y * 100) / 100, z: Math.round(p.z * 100) / 100 }; }
  async waitPosNear(x, y, z, tol = 1.5, timeout = 6000) {
    const end = Date.now() + timeout;
    let last;
    while (Date.now() < end) {
      last = this.pos();
      if (Math.abs(last.x - x) <= tol && Math.abs(last.y - y) <= tol && Math.abs(last.z - z) <= tol) return last;
      await sleep(100);
    }
    throw new Error(`${this.name}: position not near ${x},${y},${z}; last ${JSON.stringify(last)}`);
  }
  itemSummary() {
    return this.bot.inventory.items().map(it => `${it.name}[${it.slot}]x${it.count}`).join(', ');
  }
  async close() { try { this.bot.quit('bye'); } catch (e) {} }
}

function check(cond, msg, failures) {
  if (cond) { console.log('PASS:', msg); }
  else { console.log('FAIL:', msg); failures.push(msg); }
}

module.exports = { TBot, sleep, titleText, check, extractChat };

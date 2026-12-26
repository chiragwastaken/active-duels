const { TBot, sleep, check, titleText } = require('./lib');
const failures = [];
function itemCount(bot, name) { let t = 0; try { for (const it of bot.bot.inventory.items()) if (it.name === name) t += it.count; } catch (e) {} return t; }
function names(bot) { try { return bot.bot.inventory.items().map(i => `${i.name}x${i.count}`).join(','); } catch (e) { return ''; } }
function findRaw(win, name) { for (let i = 54; i < win.slots.length; i++) if (win.slots[i] && win.slots[i].name === name) return i; return -1; }

async function main() {
  let a = await new TBot('Alice').connect();
  let b = await new TBot('Bob').connect();
  let c = await new TBot('Cara').connect();
  await sleep(800);
  await a.cmd('/difficulty peaceful'); await a.cmd('/time set day');
  await a.cmd('/clear Alice'); await a.cmd('/clear Bob'); await a.cmd('/clear Cara');
  await sleep(600);
  const aStart = a.pos(), bStart = b.pos(), cStart = c.pos();
  a.windows.length = b.windows.length = c.windows.length = 0;

  // ---- kit editor close without saving returns items and does not create the kit
  await a.cmd('/give Alice diamond_sword 1'); await a.cmd('/give Alice golden_apple 3'); await sleep(450);
  a.windows.length = 0;
  let p = a.waitWindow('Kit Editor', 5000); a.chat('/ad kit edit canceltest'); let ed = await p; await sleep(400);
  const raw = findRaw(ed, 'diamond_sword');
  await a.click(raw, 0, 0); await a.click(0, 0, 0); await sleep(300);
  a.bot.closeWindow(ed); await sleep(700);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(a, 'golden_apple') === 3, 'closing kit editor without saving returns all items: ' + names(a), failures);
  let m = a.mark(); a.chat('/ad kit list'); await sleep(500);
  check(!a.since(m).some(x => x.m.includes('canceltest')), 'cancelled kit editor does not create a kit', failures);
  a.windows.length = 0;

  // ---- fighter disconnect during BYOK duel -> opponent wins, quitter keeps own items on reconnect
  await a.cmd('/give Bob iron_sword 1'); await sleep(400);
  p = a.waitWindow('Choose a Kit', 5000); a.chat('/ad Bob'); await p;
  let conf = await a.clickOpen(38, 'Confirm');
  await a.click(15); await sleep(500);
  let bm = b.mark(); b.chat('/ad accept Alice'); await b.waitChat('accepted', bm, 5000).catch(() => null);
  await sleep(4800);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(b, 'iron_sword') === 1, 'duel active before disconnect', failures);
  m = a.mark();
  b.bot.quit('disconnect-test');
  await sleep(3200);
  const logs = a.since(m).map(x => x.m).join(' | ');
  check(/defeated Bob/.test(logs) && /disconnect/i.test(logs), 'opponent wins by disconnect and result is broadcast: ' + logs.slice(-250), failures);
  const aAfterDc = a.pos();
  check(Math.abs(aAfterDc.x - aStart.x) < 3.5 && Math.abs(aAfterDc.z - aStart.z) < 3.5, 'winner restored to original location after disconnect win: ' + JSON.stringify(aAfterDc), failures);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(a, 'golden_apple') === 3, 'winner inventory restored after disconnect win: ' + names(a), failures);

  // reconnect Bob
  b = await new TBot('Bob').connect(); await sleep(1200);
  check(itemCount(b, 'iron_sword') === 1 && itemCount(b, 'golden_apple') === 0 && !names(b).includes('wooden_'), 'quitter keeps own inventory (not duel kit items) after reconnect: ' + names(b), failures);
  const bBack = b.pos();
  check(Math.abs(bBack.x - bStart.x) < 4 && Math.abs(bBack.z - bStart.z) < 4, 'quitter logs back in at original location, not at arena: ' + JSON.stringify(bBack) + ' vs ' + JSON.stringify(bStart), failures);
  b.windows.length = 0;

  // ---- spectator disconnect + rejoin returns to original location
  a.windows.length = 0;
  p = a.waitWindow('Choose a Kit', 5000); a.chat('/ad Bob'); await p;
  conf = await a.clickOpen(38, 'Confirm');
  await a.click(15); await sleep(500);
  bm = b.mark(); b.chat('/ad accept Alice'); await b.waitChat('accepted', bm, 5000).catch(() => null);
  await sleep(4800);
  const cBefore = c.pos();
  c.windows.length = 0;
  let cm = c.mark(); c.chat('/ad spectate Alice'); await c.waitChat('now spectating', cm, 5000).catch(() => null);
  await sleep(700);
  check(Math.abs(c.pos().x - 531.0) < 2.5 && Math.abs(c.pos().y - (-58)) < 2.5, 'spectator at gallery before quit: ' + JSON.stringify(c.pos()), failures);
  c.bot.quit('spectator-disconnect');
  await sleep(1500);
  c = await new TBot('Cara').connect();
  await sleep(2200);
  const cBack = c.pos();
  check(Math.abs(cBack.x - cBefore.x) < 4 && Math.abs(cBack.z - cBefore.z) < 4 && Math.abs(cBack.y - cBefore.y) < 4, 'spectator rejoins and is returned to pre-spectate location: ' + JSON.stringify(cBack) + ' vs ' + JSON.stringify(cBefore), failures);
  check(c.logs.slice(-12).some(x => /returned|Welcome back/i.test(x.m)), 'spectator gets a return message on join', failures);
  // finish the duel
  b.chat('/ad forfeit'); await sleep(2800);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(b, 'iron_sword') === 1, 'duel cleanup after spectator disconnect test', failures);

  await a.close(); await b.close(); await c.close();
  await sleep(600);
  console.log('\nRESULT:', failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error('FATAL', e.stack); process.exit(1); });

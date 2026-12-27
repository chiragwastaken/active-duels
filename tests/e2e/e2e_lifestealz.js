// Real-plugin lifesteal integration test for ActiveDuels.
// Requirements on the Paper 1.21.11 test server:
//   - LifeStealZ 2.21.1 (Modrinth: lifestealz-2.21.1.jar, default config)
//   - tests/e2e/mock-lifesteal MockLifesteal.jar (test-only plugin that changes max health on deaths)
//   - AD_CONFIG env = full path to the server's plugins/ActiveDuels/config.yml
//   - ops.json with Alice, Bob, Cara at level 4; offline mode; fresh LifeStealZ data (10 hearts each)
const { TBot, sleep, check } = require('./lib');
const fs = require('fs');
const failures = [];
const version = '1.21.11';
const CONFIG = process.env.AD_CONFIG;

async function cmdOutput(bot, cmd, wait = 600) {
  const m = bot.mark();
  bot.chat(cmd);
  await sleep(wait);
  return bot.since(m).map(x => x.m).join(' | ');
}
async function attr(bot, target, attribute) {
  const text = await cmdOutput(bot, `/attribute ${target} minecraft:${attribute} get`, 500);
  const line = text.split(' | ').find(x => /value of attribute/i.test(x));
  const mm = line && line.match(/is\s+(-?[\d.]+)/);
  return mm ? Number(mm[1]) : null;
}
async function hearts(bot, player) {
  const text = await cmdOutput(bot, `/lifestealz hearts get ${player}`, 600);
  const mm = text.match(/currently has\s+(\d+)\s+hearts/i);
  return mm ? Number(mm[1]) : null;
}
async function setHearts(bot, player, amount) {
  await cmdOutput(bot, `/lifestealz hearts set ${player} ${amount}`, 700);
}
async function startDuel(a, b, enchanted = false) {
  a.windows.length = 0; b.windows.length = 0;
  const p = a.waitWindow('Choose a Kit', 6000);
  a.chat('/ad Bob');
  await p;
  await a.clickOpen(10, 'Confirm');
  if (enchanted) { a.bot.clickWindow(13, 0, 0); await sleep(300); }
  const bm = b.mark();
  a.bot.clickWindow(15, 0, 0);
  await sleep(500);
  if (!b.findSince(bm, 'wants to duel you')) throw new Error('duel request not delivered: ' + b.since(bm).map(x => x.m).join(' | '));
  b.chat('/ad accept Alice');
  await b.waitChat('accepted', bm, 4000).catch(() => null);
  await sleep(4600);
}
async function setConfig(value) {
  const original = fs.readFileSync(CONFIG, 'utf8');
  const pattern = /count-duel-deaths:\s*(true|false)/;
  if (!pattern.test(original)) throw new Error('could not find lifesteal.count-duel-deaths in config.yml');
  const next = original.replace(pattern, 'count-duel-deaths: ' + value);
  if (next !== original) fs.writeFileSync(CONFIG, next, 'utf8');
  await sleep(200);
}

async function main() {
  if (!CONFIG) throw new Error('AD_CONFIG env var is required');
  const originalConfig = fs.readFileSync(CONFIG, 'utf8');
  const alice = await new TBot('Alice', version).connect();
  const bob = await new TBot('Bob', version).connect();
  try {
    await sleep(1200);
    await alice.cmd('/difficulty peaceful');
    await alice.cmd('/time set day');
    await alice.cmd('/clear Alice'); await alice.cmd('/clear Bob');
    await setConfig('false');
    await cmdOutput(alice, '/ad reload', 900);
    // MockLifesteal stays passive during this suite: it only forces real deaths on request and never
    // changes hearts, so LifeStealZ is the only lifesteal plugin modifying hearts here.
    await cmdOutput(alice, '/mockls passive on', 300);
    await setHearts(alice, 'Alice', 10);
    await setHearts(alice, 'Bob', 10);
    await cmdOutput(alice, '/mockls reset', 400);
    await sleep(400);
    console.log('hearts A/B:', await hearts(alice, 'Alice'), await hearts(alice, 'Bob'), 'max A/B:', await attr(alice, 'Alice', 'max_health'), await attr(bob, 'Bob', 'max_health'));
    check(await attr(alice, 'Alice', 'max_health') === 20 && await attr(bob, 'Bob', 'max_health') === 20, 'LifeStealZ + ActiveDuels start at 10 hearts / 20 max health for both', failures);

    // ---- 1) /ad integrations
    let text = await cmdOutput(alice, '/ad integrations', 600);
    check(text.includes('LifeStealZ') && text.includes('BLOCKED'), '/ad integrations detects LifeStealZ and BLOCKED mode: ' + text.slice(0, 220), failures);

    // ---- 2) Combat knockout: LifeStealZ never sees a death, no heart is lost or stolen
    console.log('\n=== 1. Lethal hit knockout with LifeStealZ installed (default: blocked) ===');
    await startDuel(alice, bob, true);
    let am = alice.mark();
    bob.chat('/damage Bob 100 minecraft:player_attack by Alice');
    await sleep(3200);
    check(!!alice.findSince(am, 'defeated Bob') || !!alice.findSince(am, 'VICTORY'), 'knockout ends the duel (Alice wins)', failures);
    check(await hearts(alice, 'Alice') === 10 && await hearts(alice, 'Bob') === 10, 'LifeStealZ hearts unchanged after knockout (A=' + await hearts(alice, 'Alice') + ', B=' + await hearts(alice, 'Bob') + ')', failures);
    check(await attr(alice, 'Alice', 'max_health') === 20 && await attr(bob, 'Bob', 'max_health') === 20, 'max health unchanged after knockout (20/20)', failures);

    // ---- 3) Forced real death (PlayerDeathEvent): LifeStealZ natural-death event is cancelled + max health restored
    console.log('\n=== 2. Real death event (plugin-forced) with LifeStealZ ===');
    await startDuel(alice, bob, false);
    am = alice.mark();
    bob.chat('/mockls killpvp Bob Alice');
    await sleep(3600);
    check(!!alice.findSince(am, 'defeated Bob') || !!alice.findSince(am, 'VICTORY'), 'forced death ends the duel (Alice wins)', failures);
    const hA3 = await hearts(alice, 'Alice'), hB3 = await hearts(alice, 'Bob');
    check(hA3 === 10 && hB3 === 10, 'real duel death does not change LifeStealZ hearts (A=' + hA3 + ', B=' + hB3 + ')', failures);
    const mA3 = await attr(alice, 'Alice', 'max_health'), mB3 = await attr(bob, 'Bob', 'max_health');
    check(mA3 === 20 && mB3 === 20, 'max health restored to 20/20 after real duel death (A=' + mA3 + ', B=' + mB3 + ')', failures);
    check(bob.bot.health > 0, 'victim is alive again after real duel death (health=' + bob.bot.health + ')', failures);

    // ---- 4) Elimination protection: Bob at 1 heart cannot be eliminated/banned by a duel death
    console.log('\n=== 3. Elimination protection at 1 heart ===');
    await setHearts(alice, 'Bob', 1);
    await sleep(500);
    console.log('  Bob at 1 heart: hearts=' + await hearts(alice, 'Bob') + ' max_health=' + await attr(bob, 'Bob', 'max_health'));
    check(await hearts(alice, 'Bob') === 1 && await attr(bob, 'Bob', 'max_health') === 2, 'Bob set to 1 heart (max health 2) via LifeStealZ', failures);
    await startDuel(alice, bob, false);
    am = alice.mark();
    bob.chat('/damage Bob 100 minecraft:player_attack by Alice');
    await sleep(3400);
    check(!!alice.findSince(am, 'defeated Bob') || !!alice.findSince(am, 'VICTORY'), 'duel ends as knockout while Bob has 1 heart', failures);
    bob.windows.length = 0;
    let hubP = bob.waitWindow('Active Duels', 5000).catch(() => null);
    bob.chat('/ad');
    const bobHub = await hubP;
    check(!!bobHub, 'Bob (1 heart) is still online and can open /ad: not eliminated or banned', failures);
    if (bobHub) { bob.bot.closeWindow(bobHub); await sleep(300); }
    check(await hearts(alice, 'Bob') === 1, 'Bob still has his 1 heart after the duel (no elimination)', failures);
    await setHearts(alice, 'Bob', 10);
    await cmdOutput(alice, '/mockls reset', 400);
    await sleep(400);
    check(await attr(bob, 'Bob', 'max_health') === 20, 'Bob restored to 10 hearts / 20 max health after the test', failures);

    // ---- 5) count-duel-deaths: true -> LifeStealZ handles the duel death normally
    console.log('\n=== 4. count-duel-deaths: true with LifeStealZ ===');
    await setConfig('true');
    await cmdOutput(alice, '/ad reload', 900);
    text = await cmdOutput(alice, '/ad integrations', 600);
    check(text.includes('ALLOWED') && text.includes('LifeStealZ'), '/ad integrations shows ALLOWED with LifeStealZ', failures);
    await startDuel(alice, bob, true);
    am = alice.mark();
    bob.chat('/damage Bob 100 minecraft:player_attack by Alice');
    await sleep(3800);
    check(!!alice.findSince(am, 'defeated Bob') || !!alice.findSince(am, 'VICTORY'), 'real death duel ends with Alice as winner', failures);
    const hA5 = await hearts(alice, 'Alice'), hB5 = await hearts(alice, 'Bob');
    check(hA5 === 11 && hB5 === 9, 'LifeStealZ transfers a heart when allowed (expected A=11, B=9; got A=' + hA5 + ', B=' + hB5 + ')', failures);
    const mA5 = await attr(alice, 'Alice', 'max_health'), mB5 = await attr(bob, 'Bob', 'max_health');
    check(mA5 === 22 && mB5 === 18, 'max health reflects the transfer when allowed (expected A=22, B=18; got A=' + mA5 + ', B=' + mB5 + ')', failures);
    check(!bob.since(am).some(x => x.m.includes('eliminated')) && bob.bot.health > 0, 'Bob is alive and not eliminated (still has 9 hearts)', failures);

    // ---- cleanup: back to blocked, 10 hearts each
    await setConfig('false');
    await cmdOutput(alice, '/ad reload', 900);
    await setHearts(alice, 'Alice', 10);
    await setHearts(alice, 'Bob', 10);
    await cmdOutput(alice, '/mockls reset', 400);
    await cmdOutput(alice, '/mockls passive off', 300);
    await sleep(400);
    text = await cmdOutput(alice, '/ad integrations', 600);
    check(text.includes('BLOCKED'), 'config restored to BLOCKED', failures);
    check(await hearts(alice, 'Alice') === 10 && await hearts(alice, 'Bob') === 10 && await attr(alice, 'Alice', 'max_health') === 20 && await attr(bob, 'Bob', 'max_health') === 20,
      'both players back at 10 hearts / 20 max health after cleanup', failures);
  } finally {
    fs.writeFileSync(CONFIG, originalConfig, 'utf8');
    await sleep(200);
    try { await cmdOutput(alice, '/ad reload', 900); } catch (e) {}
    try { await alice.close(); await bob.close(); } catch (e) {}
    await sleep(600);
  }
  console.log('\nRESULT:', failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error('FATAL', e.stack); process.exit(1); });

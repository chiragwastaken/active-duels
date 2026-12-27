// Real-plugin integration test with SimpleLifesteal (Paper 1.21.11 build, SQLite heart storage).
// Requirements on the Paper 1.21.11 test server:
//   - SimpleLifesteal 2.0 jar (GitHub: Jelly-Pudding/SimpleLifesteal release v2.0), default config
//   - tests/e2e/mock-lifesteal MockLifesteal.jar (used in passive mode only to force a real death event)
//   - fresh plugins/SimpleLifesteal data (both players at 10 hearts)
// Verifies: detection, knockout on lethal hit, and that hearts lost/gained through a forced real
// PlayerDeathEvent are put back for both fighters by the SimpleLifesteal API hook.
const { TBot, sleep, check } = require('./lib');
const failures = [];
const version = '1.21.11';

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
async function hearts(bot) {
  const text = await cmdOutput(bot, '/hearts', 650);
  const mm = text.match(/currently have\s+(\d+)\s+hearts/i);
  return mm ? Number(mm[1]) : null;
}
async function startDuel(a, b) {
  a.windows.length = 0; b.windows.length = 0;
  const p = a.waitWindow('Choose a Kit', 6000);
  a.chat('/ad Bob');
  await p;
  await a.clickOpen(10, 'Confirm');
  const bm = b.mark();
  a.bot.clickWindow(15, 0, 0);
  await sleep(500);
  if (!b.findSince(bm, 'wants to duel you')) throw new Error('duel request not delivered');
  b.chat('/ad accept Alice');
  await b.waitChat('accepted', bm, 4000).catch(() => null);
  await sleep(4600);
}

async function main() {
  const alice = await new TBot('Alice', version).connect();
  const bob = await new TBot('Bob', version).connect();
  await sleep(1500);
  await alice.cmd('/difficulty peaceful');
  await alice.cmd('/time set day');
  await alice.cmd('/clear Alice'); await alice.cmd('/clear Bob');
  await cmdOutput(alice, '/mockls passive on', 300);
  await cmdOutput(alice, '/mockls reset', 400);
  await sleep(600);
  console.log('start hearts A/B:', await hearts(alice), await hearts(bob), 'max A/B:', await attr(alice, 'Alice', 'max_health'), await attr(bob, 'Bob', 'max_health'));
  let text = await cmdOutput(alice, '/ad integrations', 600);
  check(text.includes('SimpleLifesteal') && text.includes('BLOCKED'), '/ad integrations detects SimpleLifesteal and BLOCKED mode: ' + text.slice(0, 220), failures);

  console.log('\n=== 1. Lethal hit knockout with SimpleLifesteal installed ===');
  await startDuel(alice, bob);
  let am = alice.mark();
  bob.chat('/damage Bob 100 minecraft:player_attack by Alice');
  await sleep(3200);
  check(!!alice.findSince(am, 'defeated Bob') || !!alice.findSince(am, 'VICTORY'), 'knockout ends the duel (Alice wins)', failures);
  check(await hearts(alice) === 10 && await hearts(bob) === 10, 'SimpleLifesteal hearts unchanged after knockout (A=' + await hearts(alice) + ', B=' + await hearts(bob) + ')', failures);
  check(await attr(alice, 'Alice', 'max_health') === 20 && await attr(bob, 'Bob', 'max_health') === 20, 'max health unchanged after knockout (20/20)', failures);

  console.log('\n=== 2. Forced real death: SimpleLifesteal API hook restores both heart balances ===');
  await startDuel(alice, bob);
  am = alice.mark();
  bob.chat('/mockls killpvp Bob Alice');
  await sleep(3600);
  check(!!alice.findSince(am, 'defeated Bob') || !!alice.findSince(am, 'VICTORY'), 'forced death ends the duel (Alice wins)', failures);
  await sleep(800);
  const hA = await hearts(alice), hB = await hearts(bob);
  check(hA === 10 && hB === 10, 'SimpleLifesteal hearts restored to 10/10 after real duel death (A=' + hA + ', B=' + hB + ')', failures);
  const mA = await attr(alice, 'Alice', 'max_health'), mB = await attr(bob, 'Bob', 'max_health');
  check(mA === 20 && mB === 20, 'max health restored to 20/20 after real duel death (A=' + mA + ', B=' + mB + ')', failures);
  check(bob.bot.health > 0, 'victim is alive again (health=' + bob.bot.health + ')', failures);

  await cmdOutput(alice, '/mockls passive off', 300);
  await alice.close(); await bob.close();
  await sleep(600);
  console.log('\nRESULT:', failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error('FATAL', e.stack); process.exit(1); });

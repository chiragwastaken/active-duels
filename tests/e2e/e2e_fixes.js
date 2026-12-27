// E2E coverage for the 1.1.0 fixes (run on Paper 1.21.11 with the test-only MockLifesteal plugin installed):
//  - movement speed stays vanilla during countdown and active duel (no 0.05 half-speed bug)
//  - enchanted kits carry every vanilla enchantment for every gear piece, and never enchant food/blocks
//  - every starter kit carries 16 cobblestone + 4 golden apples
//  - fighters can dig down through the floor and support layers, cannot break bedrock/rim
//  - generated arenas have 10 mixed layers + bedrock, legacy arenas are upgraded on load
//  - duel deaths never change hearts for lifesteal plugins (knockout + /kill safety net, default)
//  - lifesteal.count-duel-deaths: true lets the lifesteal plugin handle duel deaths
//  - /ad integrations reports detected lifesteal plugins and the current mode
//
// Optional env: AD_CONFIG = full path to the test server's plugins/ActiveDuels/config.yml
// (required only for the config-toggle section).
const { TBot, sleep, check } = require('./lib');
const Vec3 = require('vec3').Vec3;
const fs = require('fs');
const failures = [];
const version = process.argv[2] || '1.21.11';
const CONFIG = process.env.AD_CONFIG ? process.env.AD_CONFIG : null;
const env = { floorY: -61, cx: 512.5, cz: 512.5 };

function plainName(item) {
  try {
    const v = item.customName.value; let out = v.text && v.text.value !== undefined ? v.text.value : '';
    if (v.extra && v.extra.value) for (const e of v.extra.value.value) { if (e.text) out += e.text.value || ''; }
    return out;
  } catch (e) { return ''; }
}
function enchCount(item) {
  try { return (item && item.enchants && item.enchants.enchantments ? item.enchants.enchantments.length : 0); } catch (e) { return 0; }
}
function items(bot) { try { return bot.bot.inventory.items(); } catch (e) { return []; } }
function countItem(bot, name) { return items(bot).filter(i => i.name === name).reduce((a, b) => a + b.count, 0); }
function findItem(bot, name) { return items(bot).find(i => i.name === name); }
function armorSlot(bot, idx) { try { return bot.bot.inventory.slots[idx]; } catch (e) { return null; } }
function allGear(bot) {
  const arr = items(bot).map(i => i.name);
  for (let i = 5; i <= 8; i++) { const s = armorSlot(bot, i); if (s && s.name) arr.push(s.name); }
  return arr;
}
function blockName(bot, x, y, z) { const b = bot.bot.blockAt(new Vec3(x, y, z)); return b ? b.name : null; }
function distXZ(pos, x, z) { return Math.sqrt((pos.x - x) ** 2 + (pos.z - z) ** 2); }

async function attr(bot, target, attribute) {
  const m = bot.mark();
  bot.chat(`/attribute ${target} minecraft:${attribute} get`);
  await sleep(500);
  const line = bot.since(m).map(x => x.m).find(x => /value of attribute/i.test(x));
  const mm = line && line.match(/is\s+(-?[\d.]+)/);
  return mm ? Number(mm[1]) : null;
}
async function resetHearts(bot) {
  bot.chat('/mockls reset');
  await sleep(350);
}

async function startDuel(a, b, { kitSlot = 10, enchanted = false, ownInventory = false } = {}) {
  a.windows.length = 0; b.windows.length = 0;
  const p = a.waitWindow('Choose a Kit', 6000);
  a.chat('/ad Bob');
  await p;
  const conf = await a.clickOpen(ownInventory ? 38 : kitSlot, 'Confirm');
  if (enchanted) { a.bot.clickWindow(13, 0, 0); await sleep(300); }
  const bm = b.mark();
  a.bot.clickWindow(15, 0, 0);
  await sleep(500);
  if (!b.findSince(bm, 'wants to duel you')) throw new Error('duel request was not delivered: ' + b.since(bm).map(x => x.m).join(' | '));
  b.chat('/ad accept Alice');
  await b.waitChat('accepted', bm, 4000).catch(() => null);
  return conf;
}

async function waitActive(ms = 4500) { await sleep(ms); }

async function main() {
  const alice = await new TBot('Alice', version).connect();
  const bob = await new TBot('Bob', version).connect();
  await sleep(800);
  await alice.cmd('/difficulty peaceful');
  await alice.cmd('/time set day');
  await alice.cmd('/clear Alice'); await alice.cmd('/clear Bob');
  await resetHearts(alice);
  await sleep(500);
  alice.windows.length = bob.windows.length = 0;
  const aStart = alice.pos(), bStart = bob.pos();
  console.log('START POS', aStart, bStart);

  // ---------------- 1) /ad integrations with the mock lifesteal plugin installed
  console.log('\n=== 1. Lifesteal integration status ===');
  let m = alice.mark();
  alice.chat('/ad integrations');
  await sleep(500);
  let text = alice.since(m).map(x => x.m).join(' | ');
  check(text.includes('MockLifesteal') && text.includes('BLOCKED'), '/ad integrations lists MockLifesteal and BLOCKED mode: ' + text.slice(0, 260), failures);

  // ---------------- 2) Movement speed, kit supplies, max vanilla enchants
  console.log('\n=== 2. Enchanted kit, supplies, speed ===');
  const speedOutside = await attr(alice, 'Alice', 'movement_speed');
  console.log('  movement_speed outside duel =', speedOutside);
  check(speedOutside !== null && speedOutside >= 0.1, 'vanilla movement_speed outside duel is >= 0.1 (got ' + speedOutside + ')', failures);
  let maxOutsideA = await attr(alice, 'Alice', 'max_health');
  let maxOutsideB = await attr(alice, 'Bob', 'max_health');
  check(maxOutsideA === 20 && maxOutsideB === 20, 'both players start with 20 max health (A=' + maxOutsideA + ', B=' + maxOutsideB + ')', failures);

  await startDuel(alice, bob, { kitSlot: 10, enchanted: true });
  await sleep(900);
  const speedCountdown = await attr(alice, 'Alice', 'movement_speed');
  check(speedCountdown !== null && Math.abs(speedCountdown - speedOutside) < 0.001, 'movement_speed during countdown is unchanged (' + speedCountdown + ')', failures);
  // Frozen during countdown
  const f0 = bob.pos();
  bob.bot.setControlState('forward', true);
  await sleep(650);
  bob.bot.setControlState('forward', false);
  check(Math.abs(bob.pos().z - f0.z) < 0.3, 'players stay frozen during countdown without touching walk speed', failures);
  await waitActive(4300);
  const speedActive = await attr(alice, 'Alice', 'movement_speed');
  check(speedActive !== null && Math.abs(speedActive - speedOutside) < 0.001, 'movement_speed during active duel equals vanilla speed (' + speedActive + ', no half-speed 0.05 bug)', failures);

  // Starter supplies
  const cobble = countItem(alice, 'cobblestone');
  const gapples = countItem(alice, 'golden_apple');
  check(cobble === 16, 'premade kit gives 16 cobblestone (got ' + cobble + ')', failures);
  check(gapples === 4, 'premade kit gives 4 golden apples (got ' + gapples + ')', failures);
  check(countItem(bob, 'cobblestone') === 16 && countItem(bob, 'golden_apple') === 4, 'both fighters receive the supplies', failures);
  const cobbleItem = findItem(alice, 'cobblestone');
  const appleItem = findItem(alice, 'golden_apple');
  check(enchCount(cobbleItem) === 0 && enchCount(appleItem) === 0, 'cobblestone and golden apples are never enchanted in the enchanted variant (cobble=' + enchCount(cobbleItem) + ', apple=' + enchCount(appleItem) + ')', failures);

  // Full vanilla enchantment loadout
  const sword = findItem(alice, 'wooden_sword');
  const pickaxe = findItem(alice, 'wooden_pickaxe');
  const axe = findItem(alice, 'wooden_axe');
  const spear = findItem(alice, 'wooden_spear');
  const helmet = armorSlot(alice, 5), chest = armorSlot(alice, 6), legs = armorSlot(alice, 7), boots = armorSlot(alice, 8);
  console.log('  enchant counts: sword', enchCount(sword), 'pickaxe', enchCount(pickaxe), 'axe', enchCount(axe), 'spear', enchCount(spear),
    'helmet', enchCount(helmet), 'chest', enchCount(chest), 'legs', enchCount(legs), 'boots', enchCount(boots));
  check(sword && enchCount(sword) >= 10, 'sword has every vanilla weapon enchant (>=10, got ' + enchCount(sword) + ')', failures);
  check(pickaxe && enchCount(pickaxe) >= 6, 'pickaxe has every vanilla tool enchant (>=6, got ' + enchCount(pickaxe) + ')', failures);
  check(axe && enchCount(axe) >= 12, 'axe has every vanilla weapon + tool enchant (>=12, got ' + enchCount(axe) + ')', failures);
  check(spear && enchCount(spear) >= 10, 'spear has every vanilla weapon enchant + Lunge (>=10, got ' + enchCount(spear) + ')', failures);
  for (const [label, item] of [['helmet', helmet], ['chestplate', chest], ['leggings', legs], ['boots', boots]]) {
    check(item && enchCount(item) >= 16, `${label} has the full vanilla armor enchant family (>=16, got ${enchCount(item)})`, failures);
  }
  // No potion effects are applied by the enchanted variant.
  let effectCount = 0;
  try { effectCount = Object.keys(alice.bot.entity.effects || {}).length; } catch (e) {}
  check(effectCount === 0, 'enchanted variant applies no potion effects (effects=' + effectCount + ')', failures);

  // ---------------- 3) Lethal combat hit ends duel as knockout; lifesteal plugin never sees a death
  console.log('\n=== 3. Lethal hit knockout (lifesteal blocked by default) ===');
  let aliceMark = alice.mark();
  bob.chat('/damage Bob 100 minecraft:player_attack by Alice');
  await sleep(3000);
  text = alice.since(aliceMark).map(x => x.m).join(' | ');
  check(!!alice.findSince(aliceMark, 'defeated Bob') || !!alice.findSince(aliceMark, 'VICTORY'), 'lethal player hit ends the duel with Alice as winner: ' + text.slice(0, 200), failures);
  maxOutsideA = await attr(alice, 'Alice', 'max_health');
  maxOutsideB = await attr(bob, 'Bob', 'max_health');
  check(maxOutsideA === 20 && maxOutsideB === 20, 'knockout leaves both players at 20 max health (A=' + maxOutsideA + ', B=' + maxOutsideB + ')', failures);
  check(bob.bot.health === 20 || Math.abs(bob.bot.health - 20) < 0.01, 'loser is restored to full health, not left dead (health=' + bob.bot.health + ')', failures);
  check(allGear(alice).length === 0 && allGear(bob).length === 0, 'premade inventories restored after knockout (A=' + allGear(alice) + ', B=' + allGear(bob) + ')', failures);
  check(Math.abs(alice.pos().x - aStart.x) < 3.5 && Math.abs(bob.pos().x - bStart.x) < 3.5, 'both players returned to their pre-duel locations after knockout', failures);
  bob.windows.length = 0;
  let hubP = bob.waitWindow('Active Duels', 5000).catch(() => null);
  bob.chat('/ad');
  let bobHub = await hubP;
  check(!!bobHub, 'loser is not stuck on a death screen after knockout', failures);
  if (bobHub) { bob.bot.closeWindow(bobHub); await sleep(300); }

  // ---------------- 4) Plugin-forced real death (PlayerDeathEvent with killer) -> max health restored for BOTH fighters
  console.log('\n=== 4. Forced real-death safety net (PlayerDeathEvent) ===');
  await resetHearts(alice);
  await startDuel(alice, bob, { kitSlot: 10, enchanted: false });
  await waitActive(4500);
  aliceMark = alice.mark();
  // setHealth(0) from another plugin bypasses EntityDamageEvent, so PlayerDeathEvent fires and
  // MockLifesteal takes 2 max health from Bob and gives 2 to Alice. ActiveDuels must restore both.
  bob.chat('/mockls killpvp Bob Alice');
  await sleep(3500);
  text = alice.since(aliceMark).map(x => x.m).join(' | ');
  check(!!alice.findSince(aliceMark, 'defeated Bob') || !!alice.findSince(aliceMark, 'VICTORY'), 'plugin-forced death ends the duel with Alice as winner: ' + text.slice(0, 180), failures);
  maxOutsideA = await attr(alice, 'Alice', 'max_health');
  maxOutsideB = await attr(bob, 'Bob', 'max_health');
  check(maxOutsideA === 20 && maxOutsideB === 20, 'real duel death leaves both at 20 max health even though MockLifesteal reacted (A=' + maxOutsideA + ', B=' + maxOutsideB + ')', failures);
  check(allGear(alice).length === 0 && allGear(bob).length === 0, 'inventories restored after forced-death duel', failures);
  check(bob.bot.health > 0 && bob.pos().y > -70, 'victim respawned and restored, not stuck dead (health=' + bob.bot.health + ', pos=' + JSON.stringify(bob.pos()) + ')', failures);

  // ---------------- 5) count-duel-deaths: true lets lifesteal apply
  if (CONFIG) {
    console.log('\n=== 5. lifesteal.count-duel-deaths: true ===');
    const original = fs.readFileSync(CONFIG, 'utf8');
    try {
      const enabled = original.replace(/count-duel-deaths:\s*(true|false)/, 'count-duel-deaths: true');
      if (enabled === original) console.log('  WARN: count-duel-deaths key not found in config.yml');
      fs.writeFileSync(CONFIG, enabled, 'utf8');
      m = alice.mark(); alice.chat('/ad reload'); await sleep(800);
      m = alice.mark(); alice.chat('/ad integrations'); await sleep(500);
      text = alice.since(m).map(x => x.m).join(' | ');
      check(text.includes('ALLOWED'), '/ad integrations shows ALLOWED after reload: ' + text.slice(0, 220), failures);
      await startDuel(alice, bob, { kitSlot: 10, enchanted: false });
      await waitActive(4500);
      bob.chat('/damage Bob 100 minecraft:player_attack by Alice');
      await sleep(3500);
      maxOutsideA = await attr(alice, 'Alice', 'max_health');
      maxOutsideB = await attr(bob, 'Bob', 'max_health');
      check(maxOutsideA === 22 && maxOutsideB === 18, 'with count-duel-deaths=true the lifesteal plugin handles the duel death (expected A=22, B=18; got A=' + maxOutsideA + ', B=' + maxOutsideB + ')', failures);
      check(allGear(alice).length === 0 && allGear(bob).length === 0, 'inventories still restored after lifesteal duel death', failures);
    } finally {
      fs.writeFileSync(CONFIG, original.replace(/count-duel-deaths:\s*(true|false)/, 'count-duel-deaths: false'), 'utf8');
      await sleep(200);
      m = alice.mark(); alice.chat('/ad reload'); await sleep(800);
      await resetHearts(alice);
      await sleep(300);
      m = alice.mark(); alice.chat('/ad integrations'); await sleep(500);
      text = alice.since(m).map(x => x.m).join(' | ');
      check(text.includes('BLOCKED'), 'config restored to BLOCKED after test: ' + text.slice(0, 220), failures);
      const afterA = await attr(alice, 'Alice', 'max_health');
      const afterB = await attr(bob, 'Bob', 'max_health');
      check(afterA === 20 && afterB === 20, 'hearts reset to 20 after allowing test (A=' + afterA + ', B=' + afterB + ')', failures);
    }
  } else {
    console.log('\n=== 5. lifesteal.count-duel-deaths: true (SKIPPED: set AD_CONFIG to the test config.yml) ===');
  }

  // ---------------- 6) Generated arena underlay + digging down to bedrock + rollback
  console.log('\n=== 6. Arena underlay, digging down, bedrock protection, rollback ===');
  await alice.cmd('/ad arena disable default');
  await sleep(400);
  m = alice.mark();
  alice.chat('/ad arena generate deep 700 30 700 16');
  await alice.waitChat('Generated arena', m, 15000).catch(() => null);
  await sleep(800);
  check(!!alice.findSince(m, 'Generated arena'), 'generated arena deep at 700,30,700: ' + (alice.findSince(m, 'deep') || {}).m, failures);
  m = alice.mark(); alice.chat('/ad arena info deep'); await sleep(600);
  text = alice.since(m).map(x => x.m).join(' | ');
  check(text.includes('Bedrock floor: Y=19') && text.includes('diggable down to Y=20'), 'arena info reports bedrock Y=19 / diggable down to Y=20: ' + text.slice(0, 420), failures);

  // Load chunks around the new arena through Alice's client
  alice.chat('/tp Alice 700.5 31 700.5');
  await sleep(1800);
  check(blockName(alice, 700, 30, 700) === 'chiseled_stone_bricks', 'deep arena centre medallion at Y=30: ' + blockName(alice, 700, 30, 700), failures);
  const mixed = ['dirt', 'coarse_dirt', 'cobblestone', 'stone', 'andesite', 'granite', 'diorite', 'tuff', 'deepslate', 'deepslate_bricks', 'deepslate_tiles'];
  const cols = [[700, 700], [704, 702], [696, 705], [707, 707], [695, 695]];
  let mixedOk = true, bedrockOk = true, singleTop = true;
  for (const [x, z] of cols) {
    const top = blockName(alice, x, 29, z);
    const low = blockName(alice, x, 20, z);
    if (!mixed.includes(top) || !mixed.includes(low)) { mixedOk = false; console.log('  unexpected underlay at', x, z, 'top=', top, 'low=', low); }
    const bed = blockName(alice, x, 19, z);
    if (bed !== 'bedrock') { bedrockOk = false; console.log('  expected bedrock at', x, 19, z, 'got', bed); }
    for (let y = 29; y >= 20; y--) {
      const n = blockName(alice, x, y, z);
      if (n === 'bedrock' || !mixed.includes(n)) { singleTop = false; console.log('  layer', y, 'at', x, z, 'is', n); }
    }
  }
  check(mixedOk && singleTop, 'all 10 underlay layers (Y=29..20) are mixed dirt/cobblestone/stone/deepslate materials', failures);
  check(bedrockOk, 'bedrock layer sits at Y=19 directly below the 10 diggable layers (checked 5 columns)', failures);
  check(blockName(alice, 716, 30, 700) === 'obsidian' && blockName(alice, 717, 33, 700) === 'red_stained_glass', 'deep arena rim/glass intact (obsidian=' + blockName(alice, 716, 30, 700) + ', glass=' + blockName(alice, 717, 33, 700) + ')', failures);
  alice.chat(`/tp Alice ${aStart.x} ${aStart.y} ${aStart.z}`);
  await sleep(700);

  // BYOK duel in the deep arena with a fast pickaxe
  await alice.cmd('/clear Alice'); await alice.cmd('/clear Bob');
  await alice.cmd('/give Alice diamond_pickaxe 1');
  await alice.cmd('/give Alice cobblestone 16');
  await sleep(300);
  await startDuel(alice, bob, { ownInventory: true });
  await waitActive(4600);
  check(blockName(alice, 700, 30, 700) !== null && Math.abs(alice.pos().x - 700.5) < 2.0 && Math.abs(alice.pos().z - 693.5) < 2.5,
    'duel started in the deep arena at spawn 1 (Alice at ' + JSON.stringify(alice.pos()) + ')', failures);
  const digMark = alice.mark();
  bob.chat('/tp Alice 700.5 31 700.5');
  await sleep(900);
  const dug = [];
  for (let i = 0; i < 4; i++) {
    const y = 30 - i;
    const before = blockName(alice, 700, y, 700);
    const target = alice.bot.blockAt(new Vec3(700, y, 700));
    try {
      await Promise.race([alice.bot.dig(target, true), sleep(3500)]);
    } catch (e) { console.log('  dig error at y=' + y, e.message); }
    await sleep(650);
    const after = blockName(alice, 700, y, 700);
    dug.push({ y, before, after });
    check(before !== 'air' && after === 'air', `digging layer y=${y} works (was ${before}, now ${after})`, failures);
  }
  console.log('  Alice after digging 4 layers:', JSON.stringify(alice.pos()), 'dug:', JSON.stringify(dug));
  check(alice.pos().y <= 27.4, 'Alice is allowed to drop below the arena floor while digging (y=' + alice.pos().y + ')', failures);
  check(!alice.since(digMark).some(x => x.m.includes('cannot leave the fighting arena')), 'no boundary warning while digging down', failures);
  check(!alice.since(digMark).some(x => x.m.includes('above the bedrock floor')), 'no protection warning for blocks inside the diggable circle', failures);

  // Clear the remaining layers down to the bedrock (admin fill; no journal entries) and try to break bedrock.
  bob.chat('/fill 700 20 700 700 26 700 air');
  await sleep(1400);
  check(Math.abs(alice.pos().y - 20) < 0.6, 'Alice fell to the bedrock layer and is standing on it at Y~20 (got ' + alice.pos().y + ')', failures);
  let bedrockDigError = null;
  try {
    await Promise.race([alice.bot.dig(alice.bot.blockAt(new Vec3(700, 19, 700)), true), sleep(1600)]);
  } catch (e) { bedrockDigError = e.message; }
  await sleep(600);
  check(blockName(alice, 700, 19, 700) === 'bedrock', 'fighter cannot break the bedrock layer (still bedrock)' + (bedrockDigError ? ' [' + bedrockDigError.slice(0, 60) + ']' : ''), failures);
  check(Math.abs(alice.pos().y - 20) < 0.8, 'Alice is not teleported away or stuck while standing on bedrock (y=' + alice.pos().y + ')', failures);

  // Protected rim: a breakable dirt block placed on the obsidian ring (radius 15.5 from centre) must stay intact.
  alice.chat('/setblock 716 31 700 dirt');
  await sleep(500);
  bob.chat('/tp Alice 715.2 31 700.5');
  await sleep(900);
  const rimMark = alice.mark();
  let rimDigError = null;
  try {
    await Promise.race([alice.bot.dig(alice.bot.blockAt(new Vec3(716, 31, 700)), true), sleep(2500)]);
  } catch (e) { rimDigError = e.message; }
  await sleep(700);
  const rimNow = blockName(alice, 716, 31, 700);
  check(rimNow === 'dirt', 'block on the obsidian rim cannot be broken (still ' + rimNow + ')' + (rimDigError ? ' [' + rimDigError.slice(0, 60) + ']' : ''), failures);
  check(alice.since(rimMark).some(x => x.m.includes('above the bedrock floor')), 'trying to break a rim block shows the protection message: ' + alice.since(rimMark).map(x => x.m).join(' | ').slice(0, 200), failures);
  alice.chat('/setblock 716 31 700 air');
  await sleep(400);

  // Forfeit -> rollback restores every journaled layer and Alice's inventory/position
  bob.chat('/ad forfeit');
  await sleep(3200);
  check(countItem(alice, 'diamond_pickaxe') === 1 && countItem(alice, 'cobblestone') === 16, 'Alice inventory restored after digging duel: ' + items(alice).map(i => i.name + 'x' + i.count).join(','), failures);
  check(Math.abs(alice.pos().x - aStart.x) < 3.5 && Math.abs(alice.pos().z - aStart.z) < 3.5, 'Alice restored to pre-duel location after digging duel: ' + JSON.stringify(alice.pos()), failures);
  check(await attr(alice, 'Alice', 'movement_speed') >= 0.1, 'movement_speed restored to vanilla after digging duel', failures);
  // Teleport back to reload the deep arena chunks through Alice's client, then verify the rollback.
  alice.chat('/tp Alice 700.5 31 700.5');
  await sleep(1800);
  const restored = dug.map(d => ({ y: d.y, now: blockName(alice, 700, d.y, 700) }));
  check(restored.every((r, i) => r.now === dug[i].before), 'forfeit rolls back every dug layer to its original block: ' + JSON.stringify(restored), failures);
  alice.chat(`/tp Alice ${aStart.x} ${aStart.y} ${aStart.z}`);
  await sleep(800);

  // cleanup arena registry for later test scripts
  await alice.cmd('/ad arena delete deep');
  await alice.cmd('/ad arena enable default');
  await alice.cmd('/clear Alice'); await alice.cmd('/clear Bob');
  await sleep(500);

  await alice.close(); await bob.close();
  await sleep(700);
  console.log('\nRESULT:', failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error('FATAL', e.stack); process.exit(1); });

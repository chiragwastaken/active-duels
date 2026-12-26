const { TBot, sleep, check } = require('./lib');
const Vec3 = require('vec3').Vec3;
const failures = [];
const env = { version: process.argv[2] || '1.21.11', hasSpear: true, floorY: -61, cx: 512.5, cz: 512.5 };

function plainName(item) {
  try {
    const v = item.customName.value;
    let out = v.text && v.text.value !== undefined ? v.text.value : '';
    if (v.extra && v.extra.value) for (const e of v.extra.value.value) { if (e.text) out += e.text.value || ''; }
    return out;
  } catch (e) { return ''; }
}
function enchCount(item) {
  try { return (item.enchants && item.enchants.enchantments ? item.enchants.enchantments.length : 0); } catch (e) { return 0; }
}
function names(bot) {
  const arr = bot.bot.inventory.items().map(i => i.name);
  try {
    for (let i = 5; i <= 8; i++) { const s = bot.bot.inventory.slots[i]; if (s && s.name) arr.push(s.name); }
  } catch (e) {}
  return arr;
}
function hasEvery(bot, expected) {
  const have = names(bot);
  return expected.filter(n => !have.includes(n));
}
function gearDebug(bot) {
  return bot.bot.inventory.items().map(i => `${i.name}x${i.count}@${i.slot} e${enchCount(i)}`).join(', ') + ' | armor: ' + [5,6,7,8].map(i => (bot.bot.inventory.slots[i] || {}).name || '-').join(',');
}
function distXZ(pos, x = env.cx, z = env.cz) { return Math.sqrt((pos.x - x) ** 2 + (pos.z - z) ** 2); }
function blockName(bot, x, y, z) { const b = bot.bot.blockAt(new Vec3(x, y, z)); return b ? b.name : null; }

async function main() {
  const alice = await new TBot('Alice', env.version).connect();
  const bob = await new TBot('Bob', env.version).connect();
  const cara = await new TBot('Cara', env.version).connect();
  await sleep(800);
  await alice.cmd('/difficulty peaceful');
  await alice.cmd('/time set day');
  await alice.cmd('/clear Alice');
  await alice.cmd('/clear Bob');
  await alice.cmd('/clear Cara');
  await sleep(700);
  alice.windows.length = bob.windows.length = cara.windows.length = 0;
  const aStart = alice.pos(), bStart = bob.pos(), cStart = cara.pos();
  console.log('START POS', aStart, bStart, cStart);

  // ---------------- 1) Enchanted Ladder via GUI + accept command + death + restore + stats
  console.log('\n=== 1. Premade enchanted ladder duel ===');
  let p = alice.waitWindow('Choose a Kit');
  alice.chat('/ad Bob');
  let win = await p;
  const icons = [10, 11, 12, 13, 14, 15].map(i => win.slots[i] && win.slots[i].name);
  check(JSON.stringify(icons) === JSON.stringify(['wooden_sword', 'copper_sword', 'iron_sword', 'golden_sword', 'diamond_sword', 'netherite_sword']),
    'kit selector lists all six ladder icons: ' + icons.join(', '), failures);
  let conf = await alice.clickOpen(10, 'Confirm');
  let toggleName = plainName(conf.slots[13]);
  check(toggleName.includes('OFF'), 'confirm defaults to unenchanted (toggle says OFF)', failures);
  alice.bot.clickWindow(13, 0, 0);
  await sleep(300);
  toggleName = plainName(conf.slots[13]);
  check(toggleName.includes('ON'), 'clicking the enchanted toggle changes it to ON', failures);
  let bobMark = bob.mark();
  alice.bot.clickWindow(15, 0, 0);
  await sleep(500);
  check(!!bob.findSince(bobMark, 'wants to duel you') && !!bob.findSince(bobMark, 'Ladder (Enchanted)'));
  bobMark = bob.mark();
  bob.chat('/ad accept Alice');
  await bob.waitChat('accepted', bobMark, 4000).catch(() => null);
  await sleep(1000);
  // mid-countdown checks
  check(Math.abs(alice.pos().y - (-60)) < 2 && Math.abs(alice.pos().z - 505.5) < 2.5, 'Alice teleported to spawn 1 at countdown: ' + JSON.stringify(alice.pos()), failures);
  check(Math.abs(bob.pos().z - 519.5) < 2.5, 'Bob teleported to spawn 2 at countdown: ' + JSON.stringify(bob.pos()), failures);
  // Frozen during countdown: Bob tries to walk
  const frozenBefore = bob.pos();
  bob.bot.setControlState('forward', true);
  await sleep(700);
  bob.bot.setControlState('forward', false);
  const frozenAfter = bob.pos();
  check(Math.abs(frozenAfter.z - frozenBefore.z) < 0.25, 'players are frozen during the countdown', failures);
  await sleep(3600);
  // Verify gear
  const ladderGear = names(alice);
  const expectedGear = env.hasSpear
    ? ['wooden_sword', 'wooden_pickaxe', 'wooden_axe', 'wooden_spear', 'leather_boots', 'leather_leggings', 'leather_chestplate', 'leather_helmet']
    : ['wooden_sword', 'wooden_pickaxe', 'wooden_axe', 'leather_boots', 'leather_leggings', 'leather_chestplate', 'leather_helmet'];
  let missing = expectedGear.filter(n => !ladderGear.includes(n));
  check(missing.length === 0, 'enchanted Ladder gear applied (' + ladderGear.join(', ') + ')', failures);
  if (missing.length) console.log('  missing', missing, 'debug', gearDebug(alice));
  const spear = alice.bot.inventory.items().find(i => i.name === (env.hasSpear ? 'wooden_spear' : 'wooden_sword'));
  const sword = alice.bot.inventory.items().find(i => i.name === 'wooden_sword');
  const helmetSlot = alice.bot.inventory.slots[5];
  console.log('  enchant counts: spear', spear && enchCount(spear), 'sword', sword && enchCount(sword), 'helmet', helmetSlot && enchCount(helmetSlot));
  check(spear && enchCount(spear) >= 10, 'spear has many enchantments (>=10)', failures);
  check(sword && enchCount(sword) >= 10, 'sword has many enchantments (>=10)', failures);
  check(helmetSlot && enchCount(helmetSlot) >= 10, 'helmet has many enchantments (>=10)', failures);
  check(JSON.stringify(names(bob)) === JSON.stringify(names(alice)) || (expectedGear.every(n => names(bob).includes(n))), 'both fighters receive the same kit', failures);

  // Arena blocks
  const checks = [
    ['center', 512, env.floorY, 512, ['chiseled_stone_bricks']],
    ['floor ring', 525, env.floorY, 513, ['cobblestone']],
    ['obsidian rim', 528, env.floorY, 512, ['obsidian']],
    ['red glass wall', 529, env.floorY + 3, 512, ['red_stained_glass']],
    ['spectator gallery top', 530, env.floorY + 2, 512, ['stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks', 'polished_andesite', 'stone', 'chiseled_stone_bricks', 'bricks', 'andesite']],
    ['outer wall', 532, env.floorY, 512, ['stone_bricks', 'deepslate_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks', 'polished_andesite', 'chiseled_stone_bricks', 'cobblestone', 'deepslate_tiles', 'bricks']]
  ];
  for (const [label, x, y, z, allowed] of checks) {
    const name = blockName(alice, x, y, z);
    check(!!name && allowed.includes(name), `arena ${label} at ${x},${y},${z} is ${name}`, failures);
  }

  // Boundary: OP teleport outside is cancelled for fighters
  const beforeTp = alice.pos();
  bob.chat('/tp Alice 900 -60 900');
  await sleep(700);
  check(distXZ(alice.pos()) < 15.5 && Math.abs(alice.pos().y - (-60)) < 2, 'fighter cannot teleport out of the fighting circle (OP /tp blocked): ' + JSON.stringify(alice.pos()), failures);

  // Kill Bob -> Alice wins
  let aliceMark = alice.mark();
  bob.chat('/kill Bob');
  await sleep(3000);
  check(!!alice.findSince(aliceMark, 'defeated Bob') || !!alice.findSince(aliceMark, 'VICTORY'), 'death ends duel and Alice is declared winner', failures);
  check(alice.pos().x > 300 || alice.pos().x < 100, 'Alice restored to pre-duel location: ' + JSON.stringify(alice.pos()) + ' vs ' + JSON.stringify(aStart), failures);
  const aAfter = alice.pos();
  check(Math.abs(aAfter.x - aStart.x) < 3 && Math.abs(aAfter.z - aStart.z) < 3, 'Alice restored near original spawn', failures);
  const bAfter = bob.pos();
  check(Math.abs(bAfter.x - bStart.x) < 3 && Math.abs(bAfter.z - bStart.z) < 3, 'Bob restored near original spawn: ' + JSON.stringify(bAfter), failures);
  check(names(alice).length === 0 && names(bob).length === 0, 'inventories restored empty for both after premade duel: A=' + names(alice) + ' B=' + names(bob), failures);
  // Bob can open /ad after dying (not stuck on death screen)
  bob.windows.length = 0;
  let bobHub = bob.waitWindow('Active Duels', 5000).catch(() => null);
  bob.chat('/ad');
  bobHub = await bobHub;
  check(!!bobHub, 'loser can use /ad after duel (alive and not stuck on death screen)', failures);
  if (bobHub) bob.bot.closeWindow(bobHub);
  await sleep(300);
  aliceMark = alice.mark();
  alice.chat('/ad stats Alice');
  await sleep(500);
  const statLines = alice.since(aliceMark).map(x => x.m).join(' | ');
  check(statLines.includes('Wins: 1') && statLines.includes('Losses: 0'), 'Alice stats updated to 1 win: ' + statLines, failures);
  bobMark = bob.mark();
  bob.chat('/ad stats Bob');
  await sleep(500);
  check(bob.since(bobMark).map(x => x.m).join(' | ').includes('Losses: 1'), 'Bob stats updated to 1 loss', failures);

  // ---------------- 2) Own inventory + spectator + boundary + rollback + forfeit
  console.log('\n=== 2. Own inventory / spectator / rollback / forfeit ===');
  await alice.cmd('/give Alice diamond_sword 1');
  await alice.cmd('/give Alice golden_apple 3');
  await alice.cmd('/give Bob iron_sword 1');
  await sleep(400);
  check(names(alice).includes('diamond_sword') && names(alice).includes('golden_apple') && names(bob).includes('iron_sword'), 'test items given', failures);
  alice.windows.length = 0;
  p = alice.waitWindow('Choose a Kit');
  alice.chat('/ad Bob');
  win = await p;
  conf = await alice.clickOpen(38, 'Confirm');
  check(plainName(conf.slots[11]).includes('Own Inventory'), 'own-inventory confirm shows the chest option', failures);
  bobMark = bob.mark();
  alice.bot.clickWindow(15, 0, 0);
  await sleep(500);
  check(!!bob.findSince(bobMark, 'Own Inventory'), 'Bob receives Own Inventory request', failures);
  bobMark = bob.mark();
  bob.chat('/ad accept Alice');
  await bob.waitChat('accepted', bobMark, 4000).catch(() => null);
  await sleep(4600);
  check(names(alice).includes('diamond_sword') && names(alice).filter(n => n === 'golden_apple').length >= 1, 'Alice keeps own inventory gear in BYOK: ' + names(alice), failures);
  check(names(bob).includes('iron_sword'), 'Bob keeps own iron sword in BYOK', failures);
  // Spectate
  cara.windows.length = 0;
  let caraMark = cara.mark();
  cara.chat('/ad spectate Alice');
  await cara.waitChat('now spectating', caraMark, 4000).catch(() => null);
  await sleep(600);
  const cSpec = cara.pos();
  console.log('  Cara spectator pos', cSpec, 'dist', distXZ(cSpec));
  check(Math.abs(cSpec.x - 531.0) < 2.0 && Math.abs(cSpec.y - (-58)) < 2.0 && Math.abs(cSpec.z - 512.5) < 2.0, 'spectator teleported to the gallery (531,-58,512.5): ' + JSON.stringify(cSpec), failures);
  // Spectator teleport into the fighting circle is blocked
  let cm = cara.mark();
  cara.chat('/tp Cara 512.5 -60 512.5');
  await sleep(700);
  check(distXZ(cara.pos()) >= 17.25, 'spectator teleport into the arena is blocked and returned outside the glass: dist=' + distXZ(cara.pos()).toFixed(2) + ' pos=' + JSON.stringify(cara.pos()), failures);
  // Spectator tries to dig red glass: must stay intact
  const glassPos = new Vec3(529, -58, 512);
  let digError = null;
  try {
    await Promise.race([cara.bot.dig(cara.bot.blockAt(glassPos), true), sleep(1800)]);
  } catch (e) { digError = e.message; }
  await sleep(400);
  // Read the block through Alice's client (same loaded chunk) and via a fresh server-authoritative check later.
  check(blockName(alice, 529, -58, 512) === 'red_stained_glass', 'spectator cannot break the red glass barrier (dig blocked)' + (digError ? ' [' + digError + ']' : ''), failures);
  // leave
  cm = cara.mark();
  cara.chat('/ad leave');
  await cara.waitChat('stopped spectating', cm, 4000).catch(() => null);
  await sleep(500);
  check(Math.abs(cara.pos().x - cStart.x) < 4 && Math.abs(cara.pos().z - cStart.z) < 4, 'spectator returns to original location after /ad leave: ' + JSON.stringify(cara.pos()) + ' vs ' + JSON.stringify(cStart), failures);
  const cOrigAfterLeave = cara.pos();
  // spectate again, should auto-return when duel ends
  cm = cara.mark();
  cara.chat('/ad spectate Alice');
  await cara.waitChat('now spectating', cm, 4000).catch(() => null);
  await sleep(600);
  check(distXZ(cara.pos()) > 15, 'spectator re-entered gallery', failures);

  // block break and rollback: teleport Alice inside the circle (allowed)
  bob.chat('/tp Alice 515.5 -60 512.5');
  await sleep(800);
  check(Math.abs(alice.pos().x - 515.5) < 0.8 && Math.abs(alice.pos().z - 512.5) < 0.8, 'in-bounds OP teleport works for fighter: ' + JSON.stringify(alice.pos()), failures);
  const bx = 515, by = env.floorY, bz = 512;
  const origBlock = blockName(alice, bx, by, bz);
  let broke = false;
  try {
    await Promise.race([alice.bot.dig(alice.bot.blockAt(new Vec3(bx, by, bz)), true), sleep(3000)]);
    await sleep(500);
    broke = blockName(alice, bx, by, bz) === 'air';
  } catch (e) { console.log('  dig error', e.message); }
  check(broke, `fighter can break a floor block during an active duel (was ${origBlock}, now ${blockName(alice, bx, by, bz)})`, failures);

  // Bob forfeits -> Alice wins, block restored, items restored, spectator returned
  const cBeforeSpectateReturn = cOrigAfterLeave;
  aliceMark = alice.mark();
  bobMark = bob.mark();
  bob.chat('/ad forfeit');
  await sleep(3000);
  check(!!alice.findSince(aliceMark, 'forfeit') && !!alice.findSince(aliceMark, 'defeated Bob'), 'forfeit ends duel with Alice as winner', failures);
  // Reload the arena chunk from the server so the rollback check does not depend on an unloaded client chunk.
  alice.chat('/tp Alice 531 -58 512.5'); await sleep(1600);
  check(blockName(alice, bx, by, bz) === origBlock, `broken floor block rolled back to ${origBlock} (now ${blockName(alice, bx, by, bz)})`, failures);
  alice.chat(`/tp Alice ${aStart.x} ${aStart.y} ${aStart.z}`); await sleep(900);
  check(names(alice).includes('diamond_sword') && names(alice).includes('golden_apple'), 'Alice BYOK inventory restored after forfeit win: ' + names(alice).join(','), failures);
  check(names(bob).includes('iron_sword') && names(bob).length === 1, 'Bob BYOK inventory restored after forfeit loss: ' + names(bob).join(','), failures);
  check(Math.abs(alice.pos().x - aStart.x) < 3 && Math.abs(alice.pos().z - aStart.z) < 3, 'Alice returned to original location after forfeit: ' + JSON.stringify(alice.pos()), failures);
  check(Math.abs(bob.pos().x - bStart.x) < 3 && Math.abs(bob.pos().z - bStart.z) < 3, 'Bob returned to original location after forfeit: ' + JSON.stringify(bob.pos()), failures);
  check(Math.abs(cara.pos().x - cBeforeSpectateReturn.x) < 4 && Math.abs(cara.pos().z - cBeforeSpectateReturn.z) < 4, 'spectator automatically returned when duel ended: ' + JSON.stringify(cara.pos()) + ' vs ' + JSON.stringify(cBeforeSpectateReturn), failures);

  // top leaderboard menu
  alice.windows.length = 0;
  let topWin = alice.waitWindow('Leaderboard', 4000).catch(() => null);
  alice.chat('/ad top');
  topWin = await topWin;
  check(!!topWin && topWin.slots.some(s => s && s.name === 'player_head'), 'leaderboard GUI opens with player heads', failures);
  if (topWin) alice.bot.closeWindow(topWin);

  await alice.close(); await bob.close(); await cara.close();
  await sleep(700);
  console.log('\nRESULT:', failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error('FATAL', e.stack); process.exit(1); });

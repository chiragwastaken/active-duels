const { TBot, sleep, check, extractChat } = require('./lib');
const Vec3 = require('vec3').Vec3;
const version = process.argv[2] || '1.13.2';
const failures = [];

function cmpVer(a, b) {
  const pa = a.split('.').map(Number), pb = b.split('.').map(Number);
  for (let i = 0; i < 3; i++) { const d = (pa[i] || 0) - (pb[i] || 0); if (d !== 0) return d; }
  return 0;
}
function plainName(item) {
  try {
    if (!item) return '';
    if (item.customName !== undefined) {
      // Newer mineflayer builds wrap text components differently (text.value / extra.value.value).
      const v = item.customName && item.customName.value !== undefined ? item.customName.value : item.customName;
      if (v && typeof v === 'object' && v.text) {
        let out = typeof v.text === 'string' ? v.text : (v.text.value !== undefined ? v.text.value : extractChat(v.text));
        if (v.extra && v.extra.value && Array.isArray(v.extra.value.value)) {
          for (const e of v.extra.value.value) if (e.text) out += e.text.value || '';
        } else if (Array.isArray(v.extra)) {
          out += v.extra.map(x => (x.text && x.text.value) || x.text || '').join('');
        }
        if (out) return out;
      }
      const viaExtract = extractChat(item.customName);
      if (viaExtract) return viaExtract.trim();
    }
    if (item.nbt && item.nbt.value && item.nbt.value.display) return extractChat(item.nbt.value.display).trim();
  } catch (e) {}
  return '';
}
function allGear(bot) {
  const names = [];
  try {
    for (const it of bot.bot.inventory.items()) if (it && it.name) names.push(it.name);
  } catch (e) {}
  try {
    for (const s of bot.bot.inventory.slots) if (s && s.name) names.push(s.name);
  } catch (e) {}
  return names;
}
function itemCount(bot, name) {
  let total = 0;
  try { for (const it of bot.bot.inventory.items()) if (it.name === name) total += it.count; } catch (e) {}
  return total;
}
function enchCount(item) {
  try {
    const e = item.enchants;
    if (!e) return 0;
    if (Array.isArray(e)) return e.length;
    if (Array.isArray(e.enchantments)) return e.enchantments.length;
    if (typeof e === 'object') return Object.keys(e).length;
  } catch (err) {}
  return 0;
}
function anyEnchanted(bot) {
  try {
    for (const it of bot.bot.inventory.items()) { if (enchCount(it) > 0) return true; }
    for (const s of bot.bot.inventory.slots) { if (s && enchCount(s) > 0) return true; }
  } catch (e) {}
  return false;
}
function blockName(bot, x, y, z) { const b = bot.bot.blockAt(new Vec3(x, y, z)); return b ? b.name : null; }
function distXZ(pos, cx, cz) { return Math.sqrt((pos.x - cx) ** 2 + (pos.z - cz) ** 2); }

async function main() {
  const hasSpear = cmpVer(version, '1.21.11') >= 0;
  const hasNetherite = cmpVer(version, '1.16') >= 0;
  const hasCopper = cmpVer(version, '1.21.9') >= 0;
  const a = await new TBot('Alice', version).connect();
  const b = await new TBot('Bob', version).connect();
  const c = await new TBot('Cara', version).connect();
  await sleep(1000);
  await a.cmd('/difficulty peaceful');
  await a.cmd('/time set day');
  await a.cmd('/clear Alice');
  await a.cmd('/clear Bob');
  await a.cmd('/clear Cara');
  await sleep(600);
  a.windows.length = b.windows.length = c.windows.length = 0;
  const aStart = a.pos(), bStart = b.pos(), cStart = c.pos();

  // Hub check
  let p = a.waitWindow('Active Duels', 5000).catch(() => null);
  a.chat('/ad');
  let hub = await p;
  check(!!hub, `[${version}] /ad opens the hub GUI`, failures);
  if (hub) { a.bot.closeWindow(hub); await sleep(350); }
  a.windows.length = 0;

  // Read auto-generated default arena info
  let m = a.mark();
  a.chat('/ad arena info default');
  await sleep(700);
  const infoText = a.since(m).map(x => x.m).join(' | ');
  const acm = infoText.match(/Center\/floor:\s*(-?\d+),\s*(-?\d+),\s*(-?\d+)/);
  if (!acm) { console.log('ARENA INFO RAW:', infoText.slice(0, 500)); throw new Error('could not parse arena center'); }
  const cx = Number(acm[1]), floorY = Number(acm[2]), cz = Number(acm[3]);
  console.log(`[${version}] arena center=${cx},${floorY},${cz}`);
  check(!!a.findSince(m, 'Arena default') && infoText.includes('Fight radius: 15.0'), `[${version}] default arena registered`, failures);
  // arena blocks (teleport Alice to gallery to load chunks if needed)
  await a.cmd(`/tp Alice ${cx + 18} ${floorY + 4} ${cz}`);
  await sleep(1500);
  check(blockName(a, cx, floorY, cz) === 'chiseled_stone_bricks', `[${version}] arena centre medallion: ${blockName(a, cx, floorY, cz)}`, failures);
  check(blockName(a, cx + 16, floorY, cz) === 'obsidian', `[${version}] obsidian border at radius 16: ${blockName(a, cx + 16, floorY, cz)}`, failures);
  check(blockName(a, cx + 17, floorY + 3, cz) === 'red_stained_glass', `[${version}] red glass barrier at radius 17: ${blockName(a, cx + 17, floorY + 3, cz)}`, failures);
  const wallName = blockName(a, cx + 20, floorY + 2, cz);
  check(!!wallName && wallName !== 'air', `[${version}] outer wall exists: ${wallName}`, failures);
  await a.cmd('/tp Alice ' + Math.round(aStart.x) + ' ' + Math.round(aStart.y) + ' ' + Math.round(aStart.z));
  await sleep(700);

  // ---------- enchanted Ladder duel
  a.windows.length = 0;
  p = a.waitWindow('Choose a Kit', 5000); a.chat('/ad Bob'); let choose = await p;
  const iconSlots = [10, 11, 12, 13, 14, 15].map(i => choose.slots[i] && choose.slots[i].name);
  console.log(`[${version}] kit icons:`, iconSlots.join(', '));
  const expectedIcons = ['wooden_sword', hasCopper ? 'copper_sword' : 'stone_sword', 'iron_sword', 'golden_sword', 'diamond_sword', hasNetherite ? 'netherite_sword' : 'diamond_sword'];
  check(JSON.stringify(iconSlots) === JSON.stringify(expectedIcons), `[${version}] six premade kits with version fallbacks (${iconSlots.join(', ')})`, failures);
  let conf = await a.clickOpen(10, 'Confirm', 0, 0, 5000);
  let offName = plainName(conf.slots[13]);
  check(/OFF|off/.test(offName), `[${version}] confirm starts unenchanted: "${offName}"`, failures);
  await a.click(13, 0, 0); await sleep(250);
  let onName = plainName(conf.slots[13]);
  check(/ON/.test(onName) && !/OFF/.test(onName.replace(/Variant:/, '')), `[${version}] confirm toggles enchanted ON: "${onName}"`, failures);
  let bm = b.mark(); await a.click(15, 0, 0); await sleep(500);
  check(!!b.findSince(bm, 'Ladder (Enchanted)'), `[${version}] Bob receives clickable Ladder (Enchanted) request`, failures);
  bm = b.mark(); b.chat('/ad accept Alice');
  await b.waitChat('accepted', bm, 5000).catch(() => null);
  await sleep(1200);
  const aPos1 = a.pos(), bPos1 = b.pos();
  check(Math.abs(aPos1.x - (cx + 0.5)) < 2.5 && Math.abs(aPos1.z - (cz + 0.5 - 7)) < 2.5 && Math.abs(aPos1.y - (floorY + 1)) < 2, `[${version}] Alice teleported to spawn 1: ${JSON.stringify(aPos1)}`, failures);
  check(Math.abs(bPos1.z - (cz + 0.5 + 7)) < 2.5, `[${version}] Bob teleported to spawn 2: ${JSON.stringify(bPos1)}`, failures);
  await sleep(3900);
  const gear = allGear(a);
  const required = ['wooden_sword', 'wooden_pickaxe', 'wooden_axe', 'leather_helmet', 'leather_chestplate', 'leather_leggings', 'leather_boots'];
  if (hasSpear) required.push('wooden_spear');
  const missing = required.filter(n => !gear.includes(n));
  check(missing.length === 0, `[${version}] Ladder kit applied (${missing.length ? 'missing ' + missing.join(',') + ' from ' + gear.filter((v,i,arr)=>arr.indexOf(v)===i).join(',') : 'all 8 pieces'})`, failures);
  if (!hasSpear) check(itemCount(a, 'wooden_sword') >= 2, `[${version}] spear slot falls back to a tier-matched sword (wooden_sword x${itemCount(a, 'wooden_sword')})`, failures);
  const enchOk = anyEnchanted(a);
  check(enchOk, `[${version}] enchanted variant actually has enchantments on kit items`, failures);
  if (hasSpear) {
    const spear = a.bot.inventory.items().find(i => i.name === 'wooden_spear');
    console.log(`[${version}] spear enchant count=${spear ? enchCount(spear) : 'n/a'}`);
  }
  // boundary
  b.chat(`/tp Alice ${cx + 300} ${floorY + 5} ${cz + 300}`);
  await sleep(800);
  check(distXZ(a.pos(), cx + 0.5, cz + 0.5) < 15.5, `[${version}] fighter cannot OP-teleport out of the circle: dist=${distXZ(a.pos(), cx + 0.5, cz + 0.5).toFixed(2)}`, failures);
  // kill Bob
  m = a.mark(); b.chat('/kill Bob');
  await sleep(3500);
  check(!!a.findSince(m, 'defeated Bob') || !!a.findSince(m, 'VICTORY'), `[${version}] /kill Bob ends duel, Alice wins`, failures);
  const aAfter = a.pos(), bAfter = b.pos();
  check(Math.abs(aAfter.x - aStart.x) < 3.5 && Math.abs(aAfter.z - aStart.z) < 3.5, `[${version}] Alice restored near original location: ${JSON.stringify(aAfter)} vs ${JSON.stringify(aStart)}`, failures);
  check(Math.abs(bAfter.x - bStart.x) < 3.5 && Math.abs(bAfter.z - bStart.z) < 3.5, `[${version}] Bob restored near original location: ${JSON.stringify(bAfter)} vs ${JSON.stringify(bStart)}`, failures);
  check(allGear(a).length === 0 && allGear(b).length === 0, `[${version}] premade duel inventories restored empty (A=${allGear(a)}, B=${allGear(b)})`, failures);
  // Bob can use /ad after dying?
  b.windows.length = 0;
  let bobHub = b.waitWindow('Active Duels', 5000).catch(() => null);
  b.chat('/ad'); bobHub = await bobHub;
  check(!!bobHub, `[${version}] Bob is alive after death and can open /ad`, failures);
  if (bobHub) { b.bot.closeWindow(bobHub); await sleep(300); }
  m = a.mark(); a.chat('/ad stats Alice'); await sleep(600);
  check(a.since(m).some(x => /Wins: 1/.test(x.m)), `[${version}] stats recorded (${a.since(m).map(x => x.m).filter(x => x.includes('Wins') || x.includes('stats')).join(' / ')})`, failures);

  // ---------- BYOK + spectator + rollback + forfeit
  a.windows.length = 0; b.windows.length = 0; c.windows.length = 0;
  await a.cmd('/give Alice diamond_sword 1');
  await a.cmd('/give Alice golden_apple 3');
  await a.cmd('/give Bob iron_sword 1');
  await sleep(500);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(a, 'golden_apple') === 3 && itemCount(b, 'iron_sword') === 1, `[${version}] BYOK test items present`, failures);
  p = a.waitWindow('Choose a Kit', 5000); a.chat('/ad Bob'); await p;
  conf = await a.clickOpen(38, 'Confirm');
  check(/Own Inventory/.test(plainName(conf.slots[11])), `[${version}] own-inventory confirm GUI: "${plainName(conf.slots[11])}"`, failures);
  bm = b.mark(); await a.click(15, 0, 0); await sleep(500);
  check(!!b.findSince(bm, 'Own Inventory'), `[${version}] Bob receives Own Inventory request`, failures);
  bm = b.mark(); b.chat('/ad accept Alice'); await b.waitChat('accepted', bm, 5000).catch(() => null);
  await sleep(4800);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(a, 'golden_apple') === 3 && itemCount(b, 'iron_sword') === 1, `[${version}] BYOK keeps own items (A sword=${itemCount(a, 'diamond_sword')} apples=${itemCount(a, 'golden_apple')} B sword=${itemCount(b, 'iron_sword')})`, failures);
  // spectator
  let cm = c.mark(); c.chat('/ad spectate Alice');
  await c.waitChat('now spectating', cm, 5000).catch(() => null);
  await sleep(800);
  const cSpec = c.pos();
  check(Math.abs(cSpec.x - (cx + 0.5 + 18.5)) < 2.5 && Math.abs(cSpec.y - (floorY + 3)) < 2.5 && Math.abs(cSpec.z - (cz + 0.5)) < 2.5, `[${version}] spectator teleported to gallery: ${JSON.stringify(cSpec)}`, failures);
  const cBeforeLeave = c.pos();
  let cm2 = c.mark(); c.chat('/ad leave');
  await c.waitChat('stopped spectating', cm2, 5000).catch(() => null);
  await sleep(700);
  const cLeft = c.pos();
  check(Math.abs(cLeft.x - cBeforeLeave.x) > 3 || Math.abs(cLeft.z - cBeforeLeave.z) > 3, `[${version}] spectator returned after /ad leave: ${JSON.stringify(cLeft)}`, failures);
  // re-spectate for auto-return
  const cOrig = c.pos();
  cm = c.mark(); c.chat('/ad spectate Alice'); await c.waitChat('now spectating', cm, 5000).catch(() => null); await sleep(700);
  // rollback test
  b.chat(`/tp Alice ${cx + 6.5} ${floorY + 1} ${cz + 0.5}`); await sleep(900);
  const bx = cx + 6, bz = cz;
  const orig = blockName(a, bx, floorY, bz);
  let broke = false;
  try {
    await Promise.race([a.bot.dig(a.bot.blockAt(new Vec3(bx, floorY, bz)), true), sleep(3500)]);
    await sleep(700);
    broke = blockName(a, bx, floorY, bz) === 'air';
  } catch (e) { console.log(`[${version}] dig error`, e.message); }
  check(broke, `[${version}] fighter broke floor block ${orig} during duel -> ${blockName(a, bx, floorY, bz)}`, failures);
  b.chat('/ad forfeit');
  await sleep(3500);
  check(itemCount(a, 'diamond_sword') === 1 && itemCount(a, 'golden_apple') === 3 && itemCount(b, 'iron_sword') === 1, `[${version}] BYOK inventories restored after forfeit (A s=${itemCount(a, 'diamond_sword')} a=${itemCount(a, 'golden_apple')} B s=${itemCount(b, 'iron_sword')})`, failures);
  // reload chunk near arena to verify rollback (bot may be back at spawn, chunk unloaded)
  await a.cmd(`/tp Alice ${cx + 18} ${floorY + 4} ${cz}`);
  await sleep(1500);
  const after = blockName(a, bx, floorY, bz);
  check(after === orig, `[${version}] block rollback restored ${orig}: ${after}`, failures);
  check(Math.abs(c.pos().x - cOrig.x) < 4 && Math.abs(c.pos().z - cOrig.z) < 4, `[${version}] spectator auto-returned when duel ended: ${JSON.stringify(c.pos())} vs ${JSON.stringify(cOrig)}`, failures);

  await a.close(); await b.close(); await c.close();
  await sleep(700);
  console.log(`\n[${version}] RESULT:`, failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error(`[${version}] FATAL`, e.stack); process.exit(1); });

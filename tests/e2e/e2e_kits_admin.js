const { TBot, sleep, check } = require('./lib');
const Vec3 = require('vec3').Vec3;
const failures = [];
function plainName(item) {
  try {
    const v = item.customName.value; let out = v.text && v.text.value !== undefined ? v.text.value : '';
    if (v.extra && v.extra.value) for (const e of v.extra.value.value) { if (e.text) out += e.text.value || ''; }
    return out;
  } catch (e) { return ''; }
}
function allItems(bot) {
  const arr = bot.bot.inventory.items().map(i => ({ name: i.name, count: i.count }));
  try { for (let i = 5; i <= 8; i++) { const s = bot.bot.inventory.slots[i]; if (s && s.name) arr.push({ name: s.name, count: s.count }); } } catch (e) {}
  return arr;
}
function countOf(bot, name) { return allItems(bot).filter(i => i.name === name).reduce((a, b) => a + b.count, 0); }
function findRawItemSlot(win, name, min = 54) {
  for (let i = min; i < win.slots.length; i++) { if (win.slots[i] && win.slots[i].name === name) return i; }
  return -1;
}
function blockName(bot, x, y, z) { const b = bot.bot.blockAt(new Vec3(x, y, z)); return b ? b.name : null; }

async function main() {
  const a = await new TBot('Alice').connect();
  const b = await new TBot('Bob').connect();
  await sleep(700);
  await a.cmd('/difficulty peaceful');
  await a.cmd('/time set day');
  await a.cmd('/clear Alice');
  await a.cmd('/clear Bob');
  await sleep(700);
  a.windows.length = b.windows.length = 0;
  const aStart = a.pos(), bStart = b.pos();
  console.log('CLEAN START inv A:', JSON.stringify(allItems(a)), 'B:', JSON.stringify(allItems(b)));

  // ---------------- personal kit + editor
  console.log('\n=== Personal kit editor ===');
  await a.cmd('/give Alice diamond_sword 1');
  await a.cmd('/give Alice golden_apple 3');
  await sleep(400);
  const beforeInv = { sword: countOf(a, 'diamond_sword'), apples: countOf(a, 'golden_apple') };
  check(beforeInv.sword === 1 && beforeInv.apples === 3, 'Alice has sword + 3 apples before editor: ' + JSON.stringify(beforeInv), failures);

  a.windows.length = 0;
  let p = a.waitWindow('Kit Editor', 5000);
  a.chat('/ad kit create swordkit');
  let ed = await p;
  await sleep(400);
  check(ed.slots[0] && ed.slots[0].name === 'diamond_sword' && ed.slots[1] && ed.slots[1].name === 'golden_apple', 'editor loads current inventory as the kit template', failures);
  check(ed.slots[45] && ed.slots[45].name === 'lime_wool' && ed.slots[53] && ed.slots[53].name === 'barrier', 'editor buttons present (save 45, cancel 53)', failures);

  // Remove both template slots.
  await a.click(0); await a.click(1);
  // Add one apple stack from own inventory into kit slot 10.
  let rawApple = findRawItemSlot(ed, 'golden_apple', 54);
  console.log('  raw apple slot in editor window:', rawApple);
  check(rawApple > 0, 'found player inventory apple slot', failures);
  await a.click(rawApple, 0, 0);
  await a.click(10, 0, 0);
  await sleep(300);
  // Add sword from own inventory into kit slot 11.
  rawApple = findRawItemSlot(ed, 'diamond_sword', 54);
  await a.click(rawApple, 0, 0);
  await a.click(11, 0, 0);
  await sleep(300);
  check(ed.slots[10] && ed.slots[10].name === 'golden_apple' && ed.slots[10].count === 3, 'editor slot 10 has the 3 apples', failures);
  check(ed.slots[11] && ed.slots[11].name === 'diamond_sword', 'editor slot 11 has the diamond sword', failures);
  // Attempt to shift-click a kit item out to the player inventory: must be blocked.
  await a.bot.clickWindow(10, 0, 1); await sleep(350);
  check(ed.slots[10] && ed.slots[10].name === 'golden_apple', 'shift-click cannot move kit items out of the editor', failures);

  p = a.waitWindow('My Kits', 5000);
  await a.click(45);
  let myKits = await p;
  await sleep(500);
  check(!!myKits, 'saving the editor opens My Kits', failures);
  check(myKits && myKits.slots[0] && myKits.slots[0].name === 'golden_apple', 'saved kit appears in My Kits with its first item as icon', failures);
  check(countOf(a, 'diamond_sword') === 1 && countOf(a, 'golden_apple') === 3, 'player inventory fully returned after editor save: sword=' + countOf(a, 'diamond_sword') + ' apples=' + countOf(a, 'golden_apple'), failures);
  // close My Kits (single page -> slot 53 close)
  await a.click(53); await sleep(300);

  // ---------------- custom kit duel
  console.log('\n=== Custom kit duel ===');
  a.windows.length = 0;
  p = a.waitWindow('Choose a Kit'); a.chat('/ad Bob'); let choose = await p;
  let saved = await a.clickOpen(40, 'Choose a Saved Kit');
  check(saved.slots[0] && saved.slots[0].name === 'golden_apple', 'saved-kit picker lists swordkit', failures);
  let conf = await a.clickOpen(0, 'Confirm');
  check(plainName(conf.slots[11]).includes('swordkit'), 'custom kit confirm shows the kit name: ' + plainName(conf.slots[11]), failures);
  let bMark = b.mark();
  a.bot.clickWindow(15, 0, 0); await sleep(500);
  check(!!b.findSince(bMark, 'swordkit') && !!b.findSince(bMark, 'personal kit'), 'Bob is challenged with swordkit (personal kit)', failures);
  bMark = b.mark(); b.chat('/ad accept Alice');
  await b.waitChat('accepted', bMark, 4000).catch(() => null);
  await sleep(4700);
  check(countOf(a, 'diamond_sword') === 1 && countOf(a, 'golden_apple') === 3, 'Alice receives custom kit (1 sword, 3 apples): ' + JSON.stringify(allItems(a)), failures);
  check(countOf(b, 'diamond_sword') === 1 && countOf(b, 'golden_apple') === 3, 'Bob receives a copy of the custom kit (1 sword, 3 apples): ' + JSON.stringify(allItems(b)), failures);
  aMark = a.mark(); b.chat('/ad forfeit'); await sleep(2600);
  check(countOf(a, 'diamond_sword') === 1 && countOf(a, 'golden_apple') === 3, 'Alice inventory restored after custom duel', failures);
  check(allItems(b).length === 0, 'Bob empty inventory restored after custom duel: ' + JSON.stringify(allItems(b)), failures);

  // delete kit via command
  aMark = a.mark(); a.chat('/ad kit delete swordkit'); await sleep(400);
  check(!!a.findSince(aMark, 'Deleted kit'), 'personal kit deletion command works', failures);

  // ---------------- kitadmin (premade management)
  console.log('\n=== Premade kit admin ===');
  a.windows.length = 0;
  p = a.waitWindow('Kit Editor', 6000);
  a.chat('/ad kitadmin create plustest &6Plus Test');
  let adminEd = await p;
  await sleep(400);
  let rawApple2 = findRawItemSlot(adminEd, 'golden_apple', 54);
  console.log('  admin editor rawApple2', rawApple2, 'items before', allItems(a).map(i => i.name + 'x' + i.count).join(','));
  await a.click(rawApple2, 0, 0);
  await a.click(0, 0, 0);
  await sleep(400);
  console.log('  admin editor slot0 after place:', adminEd.slots[0] && adminEd.slots[0].name, adminEd.slots[0] && adminEd.slots[0].count);
  aMark = a.mark();
  await a.click(45);
  await a.waitChat('saved', aMark, 4000).catch(() => null);
  await sleep(1000);
  console.log('  admin editor save logs:', a.since(aMark).map(x => x.m));
  check(!!a.findSince(aMark, 'saved') && countOf(a, 'golden_apple') === 3 && countOf(a, 'diamond_sword') === 1, 'admin editor saves premade kit and returns admin inventory: inv=' + JSON.stringify(allItems(a)), failures);
  a.chat('/ad kitadmin rename plustest &6Plus+ Test'); await sleep(350);
  a.chat('/ad kitadmin describe plustest &7Admin-made kit for testing.'); await sleep(350);
  try { await a.bot.setQuickBarSlot(0); } catch (e) {}
  await sleep(300);
  a.chat('/ad kitadmin icon plustest'); await sleep(400);
  aMark = a.mark(); a.chat('/ad kitadmin list'); await sleep(500);
  const listText = a.since(aMark).map(x => x.m).join(' | ');
  check(listText.includes('plustest') && listText.includes('Plus+ Test'), 'kitadmin list shows the new premade kit: ' + listText, failures);
  // challenge with the new premade (page 2)
  a.windows.length = 0;
  p = a.waitWindow('Choose a Kit'); a.chat('/ad Bob'); choose = await p;
  check(choose.slots[16] && plainName(choose.slots[16]).includes('Plus+ Test'), 'admin kit appears as the 7th premade kit: ' + (choose.slots[16] && plainName(choose.slots[16])), failures);
  conf = await a.clickOpen(16, 'Confirm');
  a.bot.clickWindow(13, 0, 0); await sleep(300);
  bMark = b.mark(); a.bot.clickWindow(15, 0, 0); await sleep(500);
  check(!!b.findSince(bMark, 'Plus+ Test (Enchanted)'), 'request uses admin kit name and enchanted flag: ' + JSON.stringify((b.findSince(bMark, 'duel you') || {}).m || ''), failures);
  bMark = b.mark(); b.chat('/ad deny Alice'); await sleep(400);
  check(!!b.findSince(bMark, 'denied') && !!a.findSince(bMark, 'denied'), 'deny command works for both sides', failures);
  a.chat('/ad kitadmin delete plustest'); await sleep(400);
  a.chat('/ad kitadmin list'); await sleep(400);
  check(!a.logs.slice(-10).some(x => x.m.includes(' - plustest ')), 'kitadmin delete removes premade kit', failures);

  // ---------------- arena admin
  console.log('\n=== Arena admin ===');
  aMark = a.mark(); a.chat('/ad arena info default'); await sleep(500);
  const infoDefault = a.since(aMark).map(x => x.m).join(' | ');
  check(infoDefault.includes('Arena default') && infoDefault.includes('512, -61, 512') && infoDefault.includes('Fight radius: 15.0'), 'arena info default shows generated arena data: ' + infoDefault.slice(0, 220), failures);

  aMark = a.mark();
  a.chat('/ad arena generate testarena 600 -61 600 24');
  await a.waitChat('Generated arena', aMark, 12000).catch(() => null);
  await sleep(700);
  check(!!a.findSince(aMark, 'Generated arena testarena'), 'generate arena with explicit coords works: ' + (a.findSince(aMark, 'testarena') || {}).m, failures);
  aMark = a.mark(); a.chat('/ad arena info testarena'); await sleep(500);
  const infoNew = a.since(aMark).map(x => x.m).join(' | ');
  check(infoNew.includes('600, -61, 600') && infoNew.includes('Template: testarena.adschem'), 'generated arena info reports correct centre and template', failures);
  aMark = a.mark(); a.chat('/ad arena generate testarena 600 -61 600 24'); await sleep(500);
  check(!!a.findSince(aMark, 'already exists'), 'duplicate arena generation is rejected', failures);
  aMark = a.mark(); a.chat('/ad arena tp testarena'); await sleep(1600);
  check(Math.abs(a.pos().x - 619.0) < 2 && Math.abs(a.pos().y - (-58)) < 2 && Math.abs(a.pos().z - 600.5) < 2, 'arena tp sends admin to gallery: ' + JSON.stringify(a.pos()), failures);
  check(blockName(a, 600, -61, 600) === 'chiseled_stone_bricks' && blockName(a, 617, -58, 600) === 'red_stained_glass', 'second arena built correctly at 600,-61,600 (centre=' + blockName(a, 600, -61, 600) + ', glass=' + blockName(a, 617, -58, 600) + ')', failures);
  aMark = a.mark(); a.chat('/ad arena setradius testarena 10 18 14'); await sleep(500);
  check(!!a.findSince(aMark, 'radii updated'), 'setradius works: ' + (a.findSince(aMark, 'radii') || {}).m, failures);
  aMark = a.mark(); a.chat('/ad arena resave testarena'); await sleep(1200);
  check(!!a.findSince(aMark, 'Refreshed schematic'), 'resave refreshes the arena template: ' + (a.findSince(aMark, 'Refreshed') || {}).m, failures);
  aMark = a.mark(); a.chat('/ad arena delete testarena'); await sleep(600);
  check(!!a.findSince(aMark, 'Deleted arena'), 'arena deletion works', failures);
  aMark = a.mark(); a.chat('/ad arena info testarena'); await sleep(400);
  check(!!a.findSince(aMark, 'was not found'), 'deleted arena is gone from registry', failures);

  // selection -> save custom arena
  a.chat('/tp Alice 699.5 -60 700.5'); await sleep(800);
  a.chat('/fill 700 -61 700 715 -61 715 stone'); await sleep(900);
  await a.bot.lookAt(new Vec3(700.5, -60.5, 700.5), true); await sleep(400);
  aMark = a.mark(); a.chat('/ad arena pos1'); await sleep(500);
  check(!!a.findSince(aMark, 'Position 1 set'), 'arena pos1 sets the first corner: ' + (a.findSince(aMark, 'Position') || {}).m, failures);
  a.chat('/tp Alice 716.5 -60 715.5'); await sleep(900);
  await a.bot.lookAt(new Vec3(715.5, -60.5, 715.5), true); await sleep(400);
  aMark = a.mark(); a.chat('/ad arena pos2'); await sleep(500);
  check(!!a.findSince(aMark, 'Position 2 set'), 'arena pos2 sets the second corner', failures);
  aMark = a.mark(); a.chat('/ad arena save selarena &6Selection Arena'); await sleep(1500);
  check(!!a.findSince(aMark, 'as arena selarena'), 'saving a selection creates a custom arena: ' + (a.findSince(aMark, 'Saved') || {}).m, failures);
  aMark = a.mark(); a.chat('/ad arena info selarena'); await sleep(500);
  const infoSel = a.since(aMark).map(x => x.m).join(' | ');
  check(infoSel.includes('16 x 1 x 16') && infoSel.includes('707, -61, 707'), 'custom selection arena has expected bounds/centre: ' + infoSel.slice(0, 260), failures);
  aMark = a.mark(); a.chat('/ad arena wand'); await sleep(500);
  check(allItems(a).some(i => i.name === 'golden_axe'), 'arena wand item is given', failures);
  a.chat('/ad arena delete selarena'); await sleep(500);

  await a.close(); await b.close();
  await sleep(600);
  console.log('\nRESULT:', failures.length === 0 ? 'ALL PASSED' : `${failures.length} FAILURE(S)`);
  failures.forEach(f => console.log(' -', f));
  process.exit(failures.length === 0 ? 0 : 2);
}
main().catch(e => { console.error('FATAL', e.stack); process.exit(1); });

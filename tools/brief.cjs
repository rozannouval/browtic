// No npm install or network access required to resume work.
const { readFileSync } = require('node:fs');
const { join } = require('node:path');

const read = file => readFileSync(join(__dirname, '..', file), 'utf8').replaceAll('\r\n', '\n');
const handoff = read('plan.md').split(/^## /m, 1)[0].trim();
const headings = read('spec.md').split(/^## /m).slice(1);
const sections = new Map(headings.map(section => {
  const id = section.match(/^([A-Z])\. /)?.[1];
  if (!id) throw new Error('Expected a section ID in ' + section.split('\n')[0]);
  return [id, section.trim()];
}));
if (!sections.size || sections.size !== headings.length) throw new Error('Check section IDs in spec.md');

const ids = new Set(process.argv.slice(2).map(id => id.toUpperCase()));
const unknown = [...ids].filter(id => !sections.has(id));
if (unknown.length) {
  console.error('ID tidak dikenal (' + unknown.join(', ') + '). Pilih ' + [...sections.keys()].join(', '));
  process.exitCode = 1;
} else {
  console.log(handoff);
  if (ids.size === 0) {
    for (const section of sections.values()) console.log('  ' + section.split('\n')[0]);
  }
  for (const id of ids) console.log('\n## ' + sections.get(id));
}

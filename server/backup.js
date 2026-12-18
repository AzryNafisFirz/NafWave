'use strict';
// Cadangan aman (VACUUM INTO) ke folder backups/, simpan 7 terakhir.
const fs = require('node:fs');
const path = require('node:path');
const { DatabaseSync } = require('node:sqlite');

const dataDir = process.env.DATA_DIR || path.join(__dirname, 'data');
const outDir = process.env.BACKUP_DIR || path.join(__dirname, 'backups');
fs.mkdirSync(outDir, { recursive: true });
const stamp = new Date().toISOString().replace(/[:T]/g, '-').slice(0, 19);
const file = path.join(outDir, `nafwave-${stamp}.db`);
const db = new DatabaseSync(path.join(dataDir, 'nafwave.db'));
db.exec(`VACUUM INTO '${file.replace(/'/g, "''")}'`);
db.close();
const all = fs.readdirSync(outDir).filter((f) => /^nafwave-.*\.db$/.test(f)).sort();
for (const f of all.slice(0, -7)) fs.unlinkSync(path.join(outDir, f));
console.log('Cadangan:', file);

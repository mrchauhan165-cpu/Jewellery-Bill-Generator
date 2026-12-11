#!/usr/bin/env node
'use strict';

const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const out = path.join(root, 'www');
const entries = ['index.html', 'css', 'js', 'assets'];

fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(out, { recursive: true });
for (const entry of entries) {
  fs.cpSync(path.join(root, entry), path.join(out, entry), { recursive: true });
}
fs.copyFileSync(
  path.join(root, 'node_modules/html2pdf.js/dist/html2pdf.bundle.min.js'),
  path.join(out, 'js/html2pdf.bundle.min.js')
);
console.log(`Copied ${entries.join(', ')} and bundled PDF generator to ${path.relative(root, out)}/`);

// Runs every test:* check from package.json one by one. Used by `npm run coverage`.
import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';

const { scripts } = JSON.parse(readFileSync(new URL('../package.json', import.meta.url), 'utf8'));
const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
for (const name of Object.keys(scripts).filter((script) => script.startsWith('test:'))) {
    console.log(`\n> ${name}`);
    execFileSync(npm, ['run', '--silent', name], { stdio: 'inherit', shell: process.platform === 'win32' });
}

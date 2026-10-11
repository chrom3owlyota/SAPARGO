const { spawnSync } = require('node:child_process');

const [mode, ...extra] = process.argv.slice(2);
if (!['demo', 'persistence'].includes(mode)) throw new Error('Ожидается demo или persistence');
if (mode === 'persistence' && !process.env.E2E_SAVED_RUN) {
    throw new Error('Укажите E2E_SAVED_RUN: каталог .runs успешного прогона перед перезапуском приложения.');
}
const args = ['test', '--project=desktop-ru'];
if (mode === 'demo') args.push('flows.spec.js');
const result = spawnSync(process.execPath, [require.resolve('@playwright/test/cli'), ...args, ...extra], {
    cwd: __dirname,
    stdio: 'inherit',
    env: { ...process.env, E2E_DEMO: mode === 'demo' ? '1' : '0', E2E_PERSISTENCE: mode === 'persistence' ? '1' : '0' }
});
if (result.error) throw result.error;
process.exit(result.status ?? 1);

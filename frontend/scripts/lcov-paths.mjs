// c8 writes paths relative to frontend/, SonarCloud reads them from the repository root.
import { readFileSync, writeFileSync } from 'node:fs';

const file = new URL('../coverage/lcov.info', import.meta.url);
writeFileSync(file, readFileSync(file, 'utf8').replace(/^SF:(?!frontend\/)/gm, 'SF:frontend/'));

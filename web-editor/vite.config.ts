import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';
import type { Plugin } from 'vite';

/**
 * Fixes an upstream CJS `require()` left inside `@willwade/aac-processors@0.4.2`
 * `dist/browser/processors/snapProcessor.js` (line 569) so TD Snap grammar handlers
 * work cleanly in ESM browsers without Node polyfills or mutating `node_modules`.
 */
function patchAacProcessorsBrowserRequire(): Plugin {
  const brokenRequire =
    "const { TDSnapLexiconParser, } = require('../utilities/analytics/morphology/tdsnapLexiconParser');";
  const esmImport =
    "import { TDSnapLexiconParser } from '../utilities/analytics/morphology/tdsnapLexiconParser';\n";
  return {
    name: 'patch-aac-processors-browser-require',
    enforce: 'pre',
    transform(code, id) {
      if (!id.replace(/\\/g, '/').includes('@willwade/aac-processors/dist/browser/processors/snapProcessor.js')) {
        return null;
      }
      if (!code.includes(brokenRequire)) return null;
      return {
        code: `${esmImport}${code.replace(brokenRequire, '')}`,
        map: null,
      };
    },
  };
}

function readPackageVersion(): string {
  try {
    const pkg = JSON.parse(readFileSync(resolve(import.meta.dirname, 'package.json'), 'utf8')) as {
      version?: string;
    };
    return pkg.version ? `v${pkg.version}` : 'v0.4.0';
  } catch {
    return 'v0.4.0';
  }
}

function readGitSha(): string {
  try {
    const sha = execSync('git rev-parse --short HEAD', {
      cwd: import.meta.dirname,
      stdio: ['ignore', 'pipe', 'ignore'],
    })
      .toString('utf8')
      .trim();
    return /^[0-9a-f]{4,12}$/i.test(sha) ? sha : 'dev';
  } catch {
    return 'dev';
  }
}

export default defineConfig({
  base: './',
  plugins: [patchAacProcessorsBrowserRequire(), react()],
  define: {
    __APP_VERSION__: JSON.stringify(readPackageVersion()),
    __GIT_SHA__: JSON.stringify(readGitSha()),
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
  test: {
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
});

import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

function readPackageVersion(): string {
  try {
    const pkg = JSON.parse(readFileSync(resolve(import.meta.dirname, 'package.json'), 'utf8')) as {
      version?: string;
    };
    return pkg.version ? `v${pkg.version}` : 'v0.2.0';
  } catch {
    return 'v0.2.0';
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
  plugins: [react()],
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

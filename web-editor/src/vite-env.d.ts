/// <reference types="vite/client" />

declare const __APP_VERSION__: string;
declare const __GIT_SHA__: string;

declare module 'sql.js/dist/sql-wasm-browser.js' {
  const initSqlJs: (config?: Record<string, unknown>) => Promise<unknown>;
  export default initSqlJs;
}

declare module 'sql.js/dist/sql-wasm-browser.wasm?url' {
  const wasmUrl: string;
  export default wasmUrl;
}

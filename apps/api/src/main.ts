import { createApp } from './app.js';
import { loadConfig } from './config.js';

const { port, host } = loadConfig();
const app = await createApp();
await app.listen(port, host);
console.log(`API disponible en http://${host}:${port}/api/health`);

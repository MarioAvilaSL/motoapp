import { createApp } from './app.js';
import { loadConfig } from './config.js';

try {
  const { port, host } = loadConfig();
  const app = await createApp();
  await app.listen(port, host);
  console.log(`API disponible en http://${host}:${port}/api/health`);
} catch (error) {
  console.error(`\nNo se pudo iniciar la API: ${(error as Error).message}`);
  process.exit(1);
}

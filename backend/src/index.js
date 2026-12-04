import http from 'node:http';
import { Server as SocketIOServer } from 'socket.io';
import { env, validateStartupEnv } from './config/env.js';
import { connectDatabase } from './config/db.js';
import { configureCloudinary } from './config/cloudinary.js';
import { createApp } from './app.js';
import { registerSocketServer } from './sockets/index.js';
import { startStatusCleanupScheduler } from './services/statusCleanup.js';

async function bootstrap() {
  const warnings = validateStartupEnv();
  for (const w of warnings) {
    console.warn(`[CHAT LANKA Config Warning] ${w}`);
  }

  configureCloudinary();
  await connectDatabase();

  const app = createApp();
  const server = http.createServer(app);

  const io = new SocketIOServer(server, {
    cors: {
      origin: env.clientUrl ? env.clientUrl.split(',').map((s) => s.trim()) : false,
      methods: ['GET', 'POST'],
    },
    pingInterval: 25000,
    pingTimeout: 20000,
  });

  app.set('io', io);
  registerSocketServer(io);
  startStatusCleanupScheduler();

  server.listen(env.port, () => {
    console.log(`CHAT LANKA Backend running on port ${env.port} (${env.nodeEnv})`);
  });
}

bootstrap().catch((err) => {
  console.error('Failed to start CHAT LANKA backend:', err.message);
  process.exit(1);
});

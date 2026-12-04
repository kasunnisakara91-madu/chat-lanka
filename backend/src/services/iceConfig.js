import { env } from '../config/env.js';

export function buildIceServers() {
  const iceServers = [
    { urls: 'stun:stun.l.google.com:19302' },
    { urls: 'stun:stun1.l.google.com:19302' },
  ];

  if (env.turnServerUrl) {
    const turnEntry = { urls: env.turnServerUrl };
    if (env.turnUsername) turnEntry.username = env.turnUsername;
    if (env.turnPassword) turnEntry.credential = env.turnPassword;
    iceServers.push(turnEntry);
  }

  return iceServers;
}

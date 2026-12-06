#!/usr/bin/env node
import { execFileSync, spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { resolve } from 'node:path';
import { createInterface } from 'node:readline/promises';
import process from 'node:process';

const ROOT_DIR = process.cwd();
const ADB_BIN = process.env.ADB_BIN || 'adb';
const ANDROID_SDK = process.env.ANDROID_SDK || process.env.ANDROID_HOME || '';
const ANDROID_APP_ID = process.env.ANDROID_APP_ID || 'space.bitos.pocketzap';
const JAVA_HOME = process.env.JAVA_HOME || '';
const REQUESTED_SERIAL = (process.env.ANDROID_SERIAL || '').trim();

function ensureAdb() {
  if (ADB_BIN.includes('/') && !existsSync(ADB_BIN)) {
    console.error('Error: adb not found. Install Android Platform-Tools or set ADB_BIN.');
    process.exit(1);
  }
}

function parseAdbDevices(output) {
  const lines = output.split(/\r?\n/);
  const devices = [];

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line.startsWith('List of devices') || line.startsWith('*')) continue;

    const parts = line.split(/\s+/);
    if (parts.length < 2) continue;

    const serial = parts[0];
    const state = parts[1];
    const attrs = {};
    for (const token of parts.slice(2)) {
      const sep = token.indexOf(':');
      if (sep > 0) {
        attrs[token.slice(0, sep)] = token.slice(sep + 1);
      }
    }

    const rawModel = attrs.model || attrs.device || '';
    const model = rawModel ? rawModel.replace(/_/g, ' ') : serial.startsWith('emulator-') ? 'Android Emulator' : 'Android Device';
    const kind = serial.startsWith('emulator-') ? 'Emulator' : 'Device';

    devices.push({
      serial,
      state,
      model,
      kind,
      ready: state === 'device',
    });
  }

  devices.sort((a, b) => {
    if (a.ready !== b.ready) return a.ready ? -1 : 1;
    if (a.kind !== b.kind) return a.kind === 'Device' ? -1 : 1;
    return a.serial.localeCompare(b.serial);
  });

  return devices;
}

function listConnectedDevices() {
  ensureAdb();
  let output = '';
  try {
    output = execFileSync(ADB_BIN, ['devices', '-l'], { encoding: 'utf8' });
  } catch (err) {
    console.error(`Error: failed to run ${ADB_BIN} devices -l: ${err?.message || err}`);
    process.exit(1);
  }
  return parseAdbDevices(output);
}

function printDevices(devices) {
  if (devices.length === 0) {
    console.log('  No connected Android devices or emulators found.');
    return;
  }
  devices.forEach((dev, idx) => {
    const status = dev.ready ? 'Online' : dev.state;
    console.log(`  ${idx + 1}) ${dev.model} (${dev.kind}) [${status}] — ${dev.serial}`);
  });
}

async function resolveDevice(allDevices) {
  const readyDevices = allDevices.filter((d) => d.ready);

  if (REQUESTED_SERIAL) {
    const match = allDevices.find((d) => d.serial === REQUESTED_SERIAL);
    if (!match) {
      console.error(`Error: Android device "${REQUESTED_SERIAL}" not found. Connected devices:`);
      printDevices(allDevices);
      process.exit(1);
    }
    if (!match.ready) {
      console.error(
        `Error: Android device "${match.serial}" is not ready (state: ${match.state}). Check USB debugging authorization.`,
      );
      process.exit(1);
    }
    return match;
  }

  if (readyDevices.length === 0) {
    console.error('Error: No ready Android devices or emulators found.');
    if (allDevices.length > 0) {
      console.error('Detected devices (not ready):');
      printDevices(allDevices);
    }
    process.exit(1);
  }

  if (readyDevices.length === 1) {
    const only = readyDevices[0];
    console.log(`==> Using Android device: ${only.model} (${only.kind}) [${only.serial}]`);
    return only;
  }

  console.log('Available Android devices:');
  printDevices(readyDevices);

  if (!process.stdin.isTTY) {
    console.error(
      '\nMultiple Android devices connected. Re-run with ANDROID_SERIAL="<serial>".',
    );
    process.exit(1);
  }

  const rl = createInterface({ input: process.stdin, output: process.stdout });
  try {
    while (true) {
      const answer = (
        await rl.question(`\nSelect Android device [1-${readyDevices.length}] (default 1): `)
      ).trim();

      if (answer === '') {
        return readyDevices[0];
      }

      const index = Number.parseInt(answer, 10);
      if (Number.isInteger(index) && index >= 1 && index <= readyDevices.length) {
        return readyDevices[index - 1];
      }

      console.log(`Please enter a number between 1 and ${readyDevices.length}.`);
    }
  } finally {
    rl.close();
  }
}

function runCommand(cmd, args, options = {}) {
  const result = spawnSync(cmd, args, {
    stdio: 'inherit',
    ...options,
  });
  if (result.error) {
    console.error(`Failed to run ${cmd}: ${result.error.message}`);
    process.exit(1);
  }
  if (result.status !== 0) {
    process.exit(result.status ?? 1);
  }
}

function installAndLaunch(dev) {
  const env = {
    ...process.env,
    ANDROID_SERIAL: dev.serial,
  };
  if (ANDROID_SDK) {
    env.ANDROID_HOME = ANDROID_SDK;
  }
  if (JAVA_HOME) {
    env.JAVA_HOME = JAVA_HOME;
  }

  runCommand('./gradlew', [':app:installDebug'], {
    cwd: resolve(ROOT_DIR, 'apps/android'),
    env,
  });

  runCommand(ADB_BIN, ['-s', dev.serial, 'shell', 'am', 'start', '-n', `${ANDROID_APP_ID}/.MainActivity`]);
}

async function main() {
  const action = process.argv[2] || 'list';
  const devices = listConnectedDevices();

  if (action === 'list') {
    printDevices(devices);
    return;
  }

  if (action === 'install' || action === 'run') {
    const dev = await resolveDevice(devices);
    console.log(`==> Target Android device: ${dev.model} (${dev.kind}) [${dev.serial}]`);
    installAndLaunch(dev);
    return;
  }

  console.error(`Unknown action: ${action}. Expected one of: list, install, run.`);
  process.exit(1);
}

main().catch((err) => {
  console.error(err?.message || err);
  process.exit(1);
});

#!/usr/bin/env node
import { execFileSync, spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { resolve } from 'node:path';
import { createInterface } from 'node:readline/promises';
import process from 'node:process';

const ROOT_DIR = process.cwd();
const IOS_DIR = process.env.IOS_DIR || 'apps/ios';
const IOS_PROJECT = process.env.IOS_PROJECT || `${IOS_DIR}/PocketZapApp.xcodeproj`;
const IOS_SCHEME = process.env.IOS_SCHEME || 'PocketZapApp';
const IOS_APP_ID = process.env.IOS_APP_ID || 'space.bitos.pocketzap';
const IOS_DERIVED_DATA = process.env.IOS_DERIVED_DATA || resolve(ROOT_DIR, IOS_DIR, 'DerivedData');
const IOS_APP_PATH =
  process.env.IOS_APP_PATH ||
  resolve(IOS_DERIVED_DATA, 'Build/Products/Debug-iphonesimulator', `${IOS_SCHEME}.app`);
const REQUESTED_SIMULATOR = (process.env.IOS_SIMULATOR || '').trim();

function formatRuntime(runtimeId) {
  const match = runtimeId.match(/iOS-(\d+)-(\d+)/);
  if (match) return `iOS ${match[1]}.${match[2]}`;
  return runtimeId.replace(/^com\.apple\.CoreSimulator\.SimRuntime\./, '').replace(/-/g, ' ');
}

function listAvailableSimulators() {
  const raw = execFileSync('xcrun', ['simctl', 'list', 'devices', 'available', '--json'], {
    encoding: 'utf8',
  });
  const parsed = JSON.parse(raw);
  const devicesByRuntime = parsed.devices || {};
  const simulators = [];

  for (const [runtimeId, devices] of Object.entries(devicesByRuntime)) {
    if (!runtimeId.includes('SimRuntime.iOS-')) continue;
    for (const device of devices) {
      if (!device.isAvailable) continue;
      simulators.push({
        name: device.name,
        udid: device.udid,
        state: device.state || 'Shutdown',
        runtime: formatRuntime(runtimeId),
        runtimeId,
        lastUsedAt: device.lastUsedAt || '',
      });
    }
  }

  simulators.sort((a, b) => {
    const aBooted = a.state === 'Booted' ? 0 : 1;
    const bBooted = b.state === 'Booted' ? 0 : 1;
    if (aBooted !== bBooted) return aBooted - bBooted;
    if (a.lastUsedAt !== b.lastUsedAt) return b.lastUsedAt.localeCompare(a.lastUsedAt);
    return a.name.localeCompare(b.name);
  });

  return simulators;
}

function printSimulators(simulators) {
  if (simulators.length === 0) {
    console.log('  No available iOS simulators found.');
    return;
  }
  simulators.forEach((sim, idx) => {
    console.log(`  ${idx + 1}) ${sim.name} (${sim.runtime}) [${sim.state}] — ${sim.udid}`);
  });
}

async function resolveSimulator(simulators) {
  if (simulators.length === 0) {
    console.error('Error: No available iOS simulators found. Install an iOS Simulator runtime in Xcode.');
    process.exit(1);
  }

  if (REQUESTED_SIMULATOR) {
    const byUdid = simulators.find(
      (s) => s.udid.toLowerCase() === REQUESTED_SIMULATOR.toLowerCase(),
    );
    if (byUdid) return byUdid;

    const byName = simulators.filter(
      (s) => s.name.toLowerCase() === REQUESTED_SIMULATOR.toLowerCase(),
    );
    if (byName.length === 1) return byName[0];
    if (byName.length > 1) {
      console.error(
        `Multiple simulators match "${REQUESTED_SIMULATOR}". Specify a UDID via IOS_SIMULATOR=<udid>:`,
      );
      printSimulators(byName);
      process.exit(1);
    }

    console.error(`Error: iOS simulator "${REQUESTED_SIMULATOR}" not found. Available simulators:`);
    printSimulators(simulators);
    process.exit(1);
  }

  if (simulators.length === 1) {
    const only = simulators[0];
    console.log(`==> Using iOS simulator: ${only.name} (${only.runtime}) [${only.udid}]`);
    return only;
  }

  console.log('Available iOS simulators:');
  printSimulators(simulators);

  if (!process.stdin.isTTY) {
    console.error(
      '\nMultiple iOS simulators available. Re-run with IOS_SIMULATOR="<name or udid>".',
    );
    process.exit(1);
  }

  const rl = createInterface({ input: process.stdin, output: process.stdout });
  try {
    while (true) {
      const answer = (
        await rl.question(`\nSelect iOS simulator [1-${simulators.length}] (default 1): `)
      ).trim();

      if (answer === '') {
        return simulators[0];
      }

      const index = Number.parseInt(answer, 10);
      if (Number.isInteger(index) && index >= 1 && index <= simulators.length) {
        return simulators[index - 1];
      }

      console.log(`Please enter a number between 1 and ${simulators.length}.`);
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

function prepareProjectAndCore() {
  runCommand('xcodegen', ['generate'], { cwd: resolve(ROOT_DIR, IOS_DIR) });
  runCommand('./scripts/build-rust-apple.sh', [], { cwd: ROOT_DIR });
}

function buildApp(sim) {
  prepareProjectAndCore();
  runCommand('xcodebuild', [
    '-project',
    IOS_PROJECT,
    '-scheme',
    IOS_SCHEME,
    '-configuration',
    'Debug',
    '-sdk',
    'iphonesimulator',
    '-destination',
    `platform=iOS Simulator,id=${sim.udid}`,
    '-derivedDataPath',
    IOS_DERIVED_DATA,
    'CODE_SIGNING_ALLOWED=NO',
    'build',
  ]);
}

function bootSimulator(sim) {
  spawnSync('xcrun', ['simctl', 'boot', sim.udid], { stdio: 'ignore' });
  try {
    const devDir = execFileSync('xcode-select', ['-p'], { encoding: 'utf8' }).trim();
    const simApp = `${devDir}/Applications/Simulator.app`;
    if (existsSync(simApp)) {
      spawnSync('open', ['-a', simApp], { stdio: 'ignore' });
    }
  } catch {
    // Ignore if Simulator.app path cannot be resolved
  }
  runCommand('xcrun', ['simctl', 'bootstatus', sim.udid, '-b']);
}

function installApp(sim) {
  runCommand('xcrun', ['simctl', 'install', sim.udid, IOS_APP_PATH]);
}

function launchApp(sim) {
  spawnSync('xcrun', ['simctl', 'terminate', sim.udid, IOS_APP_ID], { stdio: 'ignore' });
  runCommand('xcrun', ['simctl', 'launch', sim.udid, IOS_APP_ID]);
}

async function main() {
  const action = process.argv[2] || 'list';
  const simulators = listAvailableSimulators();

  if (action === 'list') {
    printSimulators(simulators);
    return;
  }

  const sim = await resolveSimulator(simulators);
  console.log(`==> Target iOS simulator: ${sim.name} (${sim.runtime}) [${sim.udid}]`);

  switch (action) {
    case 'build':
      buildApp(sim);
      break;
    case 'boot':
      bootSimulator(sim);
      break;
    case 'install':
      buildApp(sim);
      bootSimulator(sim);
      installApp(sim);
      break;
    case 'run':
      buildApp(sim);
      bootSimulator(sim);
      installApp(sim);
      launchApp(sim);
      break;
    default:
      console.error(`Unknown action: ${action}. Expected one of: list, build, boot, install, run.`);
      process.exit(1);
  }
}

main().catch((err) => {
  console.error(err?.message || err);
  process.exit(1);
});

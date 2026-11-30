#!/usr/bin/env node
/**
 * Mirrors branches, release tags, semantic-release notes refs, and compiled
 * .mpp release assets from the canonical Forgejo checkout to Codeberg.
 */

const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { parseRepositoryUrl } = require('./repo-url.js');
const {
  publishReleaseAsset,
  downloadReleaseAsset,
} = require('./semantic-release-forgejo.js');

const DEFAULT_CODEBERG_SERVER = 'https://codeberg.org';
const DEFAULT_FORGEJO_API = 'https://git.kvkdns.org/api/v1';

function parseCliArgs(argv) {
  const opts = {
    branchOnly: false,
    allBranches: false,
    dryRun: false,
    tags: [],
  };

  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg === '--branch-only') {
      opts.branchOnly = true;
    } else if (arg === '--all-branches') {
      opts.allBranches = true;
    } else if (arg === '--dry-run') {
      opts.dryRun = true;
    } else if (arg === '--tag') {
      const value = argv[i + 1];
      if (!value || value.startsWith('--')) {
        throw new Error('[Codeberg] --tag requires a tag name');
      }
      opts.tags.push(value);
      i += 1;
    } else {
      throw new Error(`[Codeberg] Unknown argument: ${arg}`);
    }
  }

  return opts;
}

function readTokenFile(filePath) {
  if (!filePath || !fs.existsSync(filePath)) {
    return '';
  }
  return fs.readFileSync(filePath, 'utf8').trim();
}

function resolveCodebergToken(env = process.env) {
  const direct = (env.CODEBERG_TOKEN || '').trim();
  if (direct) {
    return direct;
  }

  const tokenFile = env.CODEBERG_TOKEN_FILE || path.join(os.homedir(), '.config', 'codeberg', 'token');
  return readTokenFile(tokenFile);
}

function resolveForgejoToken(env = process.env) {
  const direct = (env.FORGEJO_TOKEN || '').trim();
  if (direct) {
    return direct;
  }

  const tokenFile = env.FORGEJO_TOKEN_FILE || path.join(os.homedir(), '.config', 'forgejo', 'token');
  return readTokenFile(tokenFile);
}

function resolveTargetConfig(cwd, env = process.env) {
  const pkgPath = path.join(cwd, 'package.json');
  const pkg = JSON.parse(fs.readFileSync(pkgPath, 'utf8'));
  const parsed = parseRepositoryUrl(pkg && pkg.repository && pkg.repository.url);

  const owner = (env.CODEBERG_OWNER || parsed.owner).trim();
  const repo = (env.CODEBERG_REPO || parsed.repo).trim();
  const serverUrl = (env.CODEBERG_SERVER_URL || DEFAULT_CODEBERG_SERVER).replace(/\/+$/, '');
  const apiUrl = (env.CODEBERG_API_URL || `${serverUrl}/api/v1`).replace(/\/+$/, '');

  return {
    owner,
    repo,
    sourceOwner: parsed.owner,
    sourceRepo: parsed.repo,
    serverUrl,
    apiUrl,
    remoteUrl: `${serverUrl}/${owner}/${repo}.git`,
  };
}

function gitOutput(cwd, args) {
  return execFileSync('git', args, { cwd, encoding: 'utf8' }).trim();
}

function refExists(cwd, refName) {
  try {
    execFileSync('git', ['show-ref', '--verify', '--quiet', refName], { cwd });
    return true;
  } catch {
    return false;
  }
}

function resolveCurrentBranch(cwd, env = process.env) {
  const headRef = gitOutput(cwd, ['rev-parse', '--abbrev-ref', 'HEAD']);
  if (headRef && headRef !== 'HEAD') {
    return headRef;
  }

  const fallback = (env.GITHUB_REF_NAME || env.CI_COMMIT_BRANCH || '').trim();
  if (fallback && fallback !== 'HEAD') {
    return fallback;
  }

  throw new Error('[Codeberg] Cannot resolve current branch from detached HEAD');
}

function collectBranchRefspecs(cwd, currentBranch, allBranches) {
  const refspecs = [`HEAD:refs/heads/${currentBranch}`];
  if (!allBranches) {
    return refspecs;
  }

  for (const candidate of ['main', 'dev']) {
    if (candidate === currentBranch) {
      continue;
    }
    if (refExists(cwd, `refs/heads/${candidate}`)) {
      refspecs.push(`refs/heads/${candidate}:refs/heads/${candidate}`);
    } else if (refExists(cwd, `refs/remotes/origin/${candidate}`)) {
      refspecs.push(`refs/remotes/origin/${candidate}:refs/heads/${candidate}`);
    }
  }
  return refspecs;
}

function collectReleaseTags(cwd, opts) {
  if (opts.branchOnly) {
    return [];
  }
  if (opts.tags.length > 0) {
    return opts.tags;
  }

  const raw = gitOutput(cwd, ['tag', '--points-at', 'HEAD']);
  if (!raw) {
    return [];
  }
  return raw
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((tag) => /^v\d/.test(tag));
}

function collectTagRefspecs(cwd, tags) {
  const refspecs = [];
  for (const tag of tags) {
    if (!refExists(cwd, `refs/tags/${tag}`)) {
      throw new Error(`[Codeberg] Git tag does not exist locally: ${tag}`);
    }
    refspecs.push(`refs/tags/${tag}:refs/tags/${tag}`);
    const notesRef = `refs/notes/semantic-release-${tag}`;
    if (refExists(cwd, notesRef)) {
      refspecs.push(`${notesRef}:${notesRef}`);
    }
  }
  return refspecs;
}

function pushToCodeberg({ cwd, remoteUrl, token, gitUser, refspecs, dryRun }) {
  if (refspecs.length === 0) {
    return;
  }
  if (dryRun) {
    console.log(`[Codeberg] Dry run: git push ${remoteUrl} ${refspecs.join(' ')}`);
    return;
  }

  const helper =
    '!f() { case "$1" in get) printf "username=%s\\npassword=%s\\n" ' +
    '"${CODEBERG_GIT_USER:-x-access-token}" "$CODEBERG_TOKEN" ;; esac; }; f';

  execFileSync(
    'git',
    ['-c', 'credential.helper=', '-c', `credential.helper=${helper}`, 'push', remoteUrl, ...refspecs],
    {
      cwd,
      env: {
        ...process.env,
        CODEBERG_TOKEN: token,
        CODEBERG_GIT_USER: gitUser || 'x-access-token',
        GIT_TERMINAL_PROMPT: '0',
      },
      stdio: 'inherit',
    }
  );
}

function resolveReleaseNotes(cwd, tag, version) {
  const bundlePath = path.join(cwd, 'patches-bundle.json');
  if (fs.existsSync(bundlePath)) {
    const bundle = JSON.parse(fs.readFileSync(bundlePath, 'utf8'));
    if (bundle && bundle.version === version && typeof bundle.description === 'string') {
      return bundle.description;
    }
  }

  return gitOutput(cwd, ['tag', '-l', '--format=%(contents)', tag]);
}

async function resolveArtifactPath({ cwd, version, tag, target, env }) {
  const artifactName = `patches-${version}.mpp`;
  const localPath = path.resolve(cwd, 'patches', 'build', 'libs', artifactName);
  if (fs.existsSync(localPath)) {
    return { artifactPath: localPath, cleanupDir: null };
  }

  const tempDir = fs.mkdtempSync(path.join(os.tmpdir(), 'codeberg-mirror-'));
  const downloadedPath = path.join(tempDir, artifactName);
  const forgejoApi = (env.FORGEJO_API_URL || DEFAULT_FORGEJO_API).replace(/\/+$/, '');
  const forgejoToken = resolveForgejoToken(env);

  try {
    await downloadReleaseAsset({
      apiUrl: forgejoApi,
      token: forgejoToken,
      owner: target.sourceOwner,
      repo: target.sourceRepo,
      tag,
      assetName: artifactName,
      destinationPath: downloadedPath,
    });
    return { artifactPath: downloadedPath, cleanupDir: tempDir };
  } catch (err) {
    fs.rmSync(tempDir, { recursive: true, force: true });
    throw new Error(
      `[Codeberg] Missing local ${localPath} and Forgejo fallback failed: ${err.message}`
    );
  }
}

async function mirrorSingleRelease({ cwd, target, token, tag, dryRun, env }) {
  const version = tag.replace(/^v/, '');
  if (dryRun) {
    console.log(`[Codeberg] Dry run: publish release ${tag} (patches-${version}.mpp) to ${target.apiUrl}`);
    return;
  }

  const notes = resolveReleaseNotes(cwd, tag, version);
  const { artifactPath, cleanupDir } = await resolveArtifactPath({
    cwd,
    version,
    tag,
    target,
    env,
  });

  try {
    await publishReleaseAsset({
      apiUrl: target.apiUrl,
      token,
      owner: target.owner,
      repo: target.repo,
      tag,
      notes,
      prerelease: version.includes('-'),
      artifactPath,
      logPrefix: '[Codeberg]',
    });
  } finally {
    if (cleanupDir) {
      fs.rmSync(cleanupDir, { recursive: true, force: true });
    }
  }
}

async function runMirror({ cwd = process.cwd(), argv = [], env = process.env } = {}) {
  const opts = parseCliArgs(argv);
  const token = resolveCodebergToken(env);

  if (!token) {
    if (env.CODEBERG_MIRROR_ENABLED === 'true') {
      throw new Error('[Codeberg] CODEBERG_MIRROR_ENABLED=true but CODEBERG_TOKEN is not set');
    }
    console.log('[Codeberg] Skipped: CODEBERG_TOKEN is not set');
    return { skipped: true };
  }

  const target = resolveTargetConfig(cwd, env);
  const currentBranch = resolveCurrentBranch(cwd, env);
  const tags = collectReleaseTags(cwd, opts);
  const refspecs = [
    ...collectBranchRefspecs(cwd, currentBranch, opts.allBranches),
    ...collectTagRefspecs(cwd, tags),
  ];

  pushToCodeberg({
    cwd,
    remoteUrl: target.remoteUrl,
    token,
    gitUser: env.CODEBERG_GIT_USER || target.owner,
    refspecs,
    dryRun: opts.dryRun,
  });

  for (const tag of tags) {
    await mirrorSingleRelease({ cwd, target, token, tag, dryRun: opts.dryRun, env });
  }

  return { skipped: false, target, currentBranch, tags };
}

if (require.main === module) {
  runMirror({ cwd: process.cwd(), argv: process.argv.slice(2), env: process.env }).catch((err) => {
    console.error(err.message || err);
    process.exit(1);
  });
}

module.exports = {
  parseCliArgs,
  resolveCodebergToken,
  resolveTargetConfig,
  collectBranchRefspecs,
  collectReleaseTags,
  resolveReleaseNotes,
  runMirror,
};

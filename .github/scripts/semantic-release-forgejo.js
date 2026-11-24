/**
 * Local semantic-release publish plugin for the self-hosted Forgejo instance.
 * Replaces @semantic-release/github because Forgejo is the canonical host.
 */

const fs = require('node:fs');
const path = require('node:path');
const { parseRepositoryUrl } = require('./repo-url.js');

function log(context, message) {
  if (context && context.logger && typeof context.logger.log === 'function') {
    context.logger.log(message);
  } else {
    console.log(message);
  }
}

async function publish(pluginConfig, context) {
  const { options, nextRelease } = context || {};
  const { version, gitTag, notes } = nextRelease || {};
  const tag = gitTag || (version ? `v${version}` : '');

  if (options && options.dryRun) {
    log(context, `[Forgejo] Dry run: skipping publish for ${tag}`);
    return;
  }

  const token = process.env.FORGEJO_TOKEN || process.env.CODEBERG_TOKEN;
  if (!token) {
    throw new Error('[Forgejo] FORGEJO_TOKEN is not set');
  }

  const api = (process.env.FORGEJO_API_URL || process.env.CODEBERG_API_URL || 'https://git.kvkdns.org/api/v1').replace(/\/+$/, '');
  const repositoryUrl = (context && context.repositoryUrl) || (options && options.repositoryUrl);
  const { owner, repo } = parseRepositoryUrl(repositoryUrl);

  const prerelease = Boolean(version && version.includes('-'));

  const relativeArtifact = path.join('patches', 'build', 'libs', `patches-${version}.mpp`);
  const artifactPath = path.resolve((context && context.cwd) || process.cwd(), relativeArtifact);
  if (!fs.existsSync(artifactPath)) {
    throw new Error(`[Forgejo] Missing release artifact: ${artifactPath}`);
  }

  const stats = fs.statSync(artifactPath);
  const localSize = stats.size;
  const buffer = fs.readFileSync(artifactPath);
  const artifactName = path.basename(artifactPath);

  // 1. Look up or create release
  let release;
  const getReleaseRes = await fetch(
    `${api}/repos/${owner}/${repo}/releases/tags/${encodeURIComponent(tag)}`,
    {
      headers: {
        Authorization: `token ${token}`,
      },
    }
  );

  if (getReleaseRes.status === 200) {
    release = await getReleaseRes.json();
    log(context, `[Forgejo] Release ${tag} already exists (id ${release.id})`);
  } else if (getReleaseRes.status === 404) {
    const createRes = await fetch(`${api}/repos/${owner}/${repo}/releases`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `token ${token}`,
      },
      body: JSON.stringify({
        tag_name: tag,
        name: tag,
        body: notes || '',
        draft: false,
        prerelease,
      }),
    });

    if (createRes.status !== 201 && createRes.status !== 200) {
      const errorText = await createRes.text();
      throw new Error(`[Forgejo] Failed to create release ${tag}: HTTP ${createRes.status} ${errorText}`);
    }
    release = await createRes.json();
    log(context, `[Forgejo] Created release ${tag} (id ${release.id})`);
  } else {
    const errorText = await getReleaseRes.text();
    throw new Error(`[Forgejo] Failed to look up release ${tag}: HTTP ${getReleaseRes.status} ${errorText}`);
  }

  // 2. Read asset list and upload if missing
  const assets = Array.isArray(release.assets) ? release.assets : [];
  const existingAsset = assets.find((asset) => asset.name === artifactName);

  if (existingAsset) {
    if (existingAsset.size === localSize) {
      log(context, `[Forgejo] Asset ${artifactName} already uploaded (${localSize} bytes)`);
      return;
    }
    throw new Error(
      `[Forgejo] Asset ${artifactName} exists with a different size (${existingAsset.size} != ${localSize})`
    );
  }

  const form = new FormData();
  form.append('attachment', new Blob([buffer]), artifactName);

  const uploadRes = await fetch(
    `${api}/repos/${owner}/${repo}/releases/${release.id}/assets?name=${encodeURIComponent(artifactName)}`,
    {
      method: 'POST',
      headers: {
        Authorization: `token ${token}`,
      },
      body: form,
    }
  );

  if (uploadRes.status !== 201 && uploadRes.status !== 200) {
    const errorText = await uploadRes.text();
    throw new Error(`[Forgejo] Failed to upload asset ${artifactName}: HTTP ${uploadRes.status} ${errorText}`);
  }

  const uploadedAsset = await uploadRes.json();
  if (uploadedAsset.size !== localSize) {
    throw new Error(
      `[Forgejo] Uploaded asset ${artifactName} size mismatch (${uploadedAsset.size} != ${localSize})`
    );
  }

  // 3. Final log line
  log(context, `[Forgejo] Published ${artifactName} (${localSize} bytes) to ${tag}`);
}

module.exports = { publish };

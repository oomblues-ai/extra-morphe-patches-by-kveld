/**
 * Local semantic-release publish plugin for Forgejo-compatible hosts
 * (self-hosted Forgejo and Codeberg).
 */

const fs = require('node:fs');
const path = require('node:path');
const { parseRepositoryUrl } = require('./repo-url.js');

function logMessage(logger, message) {
  if (logger && typeof logger.log === 'function') {
    logger.log(message);
  } else {
    console.log(message);
  }
}

function buildAuthHeaders(token, extra = {}) {
  const headers = { ...extra };
  if (token) {
    headers.Authorization = `token ${token}`;
  }
  return headers;
}

async function getReleaseByTag({ apiUrl, token, owner, repo, tag }) {
  const res = await fetch(
    `${apiUrl}/repos/${owner}/${repo}/releases/tags/${encodeURIComponent(tag)}`,
    { headers: buildAuthHeaders(token) }
  );

  if (res.status === 200) {
    return await res.json();
  }
  if (res.status === 404) {
    return null;
  }

  const errorText = await res.text();
  throw new Error(`Failed to look up release ${tag}: HTTP ${res.status} ${errorText}`);
}

async function findOrCreateRelease({
  apiUrl,
  token,
  owner,
  repo,
  tag,
  notes,
  prerelease,
  logPrefix,
  logger,
}) {
  const existing = await getReleaseByTag({ apiUrl, token, owner, repo, tag });
  if (existing) {
    logMessage(logger, `${logPrefix} Release ${tag} already exists (id ${existing.id})`);
    return existing;
  }

  const createRes = await fetch(`${apiUrl}/repos/${owner}/${repo}/releases`, {
    method: 'POST',
    headers: buildAuthHeaders(token, { 'Content-Type': 'application/json' }),
    body: JSON.stringify({
      tag_name: tag,
      name: tag,
      body: notes || '',
      draft: false,
      prerelease: Boolean(prerelease),
    }),
  });

  if (createRes.status !== 201 && createRes.status !== 200) {
    const errorText = await createRes.text();
    throw new Error(`${logPrefix} Failed to create release ${tag}: HTTP ${createRes.status} ${errorText}`);
  }

  const created = await createRes.json();
  logMessage(logger, `${logPrefix} Created release ${tag} (id ${created.id})`);
  return created;
}

async function uploadReleaseAssetIfMissing({
  apiUrl,
  token,
  owner,
  repo,
  release,
  tag,
  artifactPath,
  logPrefix,
  logger,
}) {
  const localSize = fs.statSync(artifactPath).size;
  const artifactName = path.basename(artifactPath);
  const assets = Array.isArray(release.assets) ? release.assets : [];
  const existingAsset = assets.find((asset) => asset.name === artifactName);

  if (existingAsset) {
    if (existingAsset.size === localSize) {
      logMessage(logger, `${logPrefix} Asset ${artifactName} already uploaded (${localSize} bytes)`);
      return existingAsset;
    }
    throw new Error(
      `${logPrefix} Asset ${artifactName} exists with a different size (${existingAsset.size} != ${localSize})`
    );
  }

  const form = new FormData();
  form.append('attachment', new Blob([fs.readFileSync(artifactPath)]), artifactName);

  const uploadRes = await fetch(
    `${apiUrl}/repos/${owner}/${repo}/releases/${release.id}/assets?name=${encodeURIComponent(artifactName)}`,
    {
      method: 'POST',
      headers: buildAuthHeaders(token),
      body: form,
    }
  );

  if (uploadRes.status !== 201 && uploadRes.status !== 200) {
    const errorText = await uploadRes.text();
    throw new Error(`${logPrefix} Failed to upload asset ${artifactName}: HTTP ${uploadRes.status} ${errorText}`);
  }

  const uploadedAsset = await uploadRes.json();
  if (uploadedAsset.size !== localSize) {
    throw new Error(
      `${logPrefix} Uploaded asset ${artifactName} size mismatch (${uploadedAsset.size} != ${localSize})`
    );
  }

  logMessage(logger, `${logPrefix} Published ${artifactName} (${localSize} bytes) to ${tag}`);
  return uploadedAsset;
}

async function publishReleaseAsset({
  apiUrl,
  token,
  owner,
  repo,
  tag,
  notes,
  prerelease,
  artifactPath,
  logPrefix = '[Forgejo]',
  logger = null,
}) {
  if (!token) {
    throw new Error(`${logPrefix} Access token is not set`);
  }
  if (!fs.existsSync(artifactPath)) {
    throw new Error(`${logPrefix} Missing release artifact: ${artifactPath}`);
  }

  const normalizedApi = apiUrl.replace(/\/+$/, '');
  const release = await findOrCreateRelease({
    apiUrl: normalizedApi,
    token,
    owner,
    repo,
    tag,
    notes,
    prerelease,
    logPrefix,
    logger,
  });

  return uploadReleaseAssetIfMissing({
    apiUrl: normalizedApi,
    token,
    owner,
    repo,
    release,
    tag,
    artifactPath,
    logPrefix,
    logger,
  });
}

async function downloadReleaseAsset({
  apiUrl,
  token,
  owner,
  repo,
  tag,
  assetName,
  destinationPath,
}) {
  const normalizedApi = apiUrl.replace(/\/+$/, '');
  const release = await getReleaseByTag({
    apiUrl: normalizedApi,
    token,
    owner,
    repo,
    tag,
  });
  if (!release) {
    throw new Error(`Release ${tag} not found at ${normalizedApi}`);
  }

  const assets = Array.isArray(release.assets) ? release.assets : [];
  const asset = assets.find((item) => item.name === assetName);
  if (!asset || !asset.browser_download_url) {
    throw new Error(`Asset ${assetName} not found in release ${tag} at ${normalizedApi}`);
  }

  const res = await fetch(asset.browser_download_url, {
    headers: buildAuthHeaders(token),
  });
  if (!res.ok) {
    throw new Error(`Failed to download ${assetName} (${tag}): HTTP ${res.status}`);
  }

  const buffer = Buffer.from(await res.arrayBuffer());
  fs.mkdirSync(path.dirname(destinationPath), { recursive: true });
  fs.writeFileSync(destinationPath, buffer);
  return destinationPath;
}

async function publish(pluginConfig, context) {
  const { options, nextRelease, logger } = context || {};
  const { version, gitTag, notes } = nextRelease || {};
  const tag = gitTag || (version ? `v${version}` : '');

  if (options && options.dryRun) {
    logMessage(logger, `[Forgejo] Dry run: skipping publish for ${tag}`);
    return;
  }

  const token = process.env.FORGEJO_TOKEN;
  if (!token) {
    throw new Error('[Forgejo] FORGEJO_TOKEN is not set');
  }

  const apiUrl = (
    process.env.FORGEJO_API_URL ||
    'https://git.kvkdns.org/api/v1'
  ).replace(/\/+$/, '');
  const repositoryUrl = (context && context.repositoryUrl) || (options && options.repositoryUrl);
  const { owner, repo } = parseRepositoryUrl(repositoryUrl);
  const artifactPath = path.resolve(
    (context && context.cwd) || process.cwd(),
    path.join('patches', 'build', 'libs', `patches-${version}.mpp`)
  );

  await publishReleaseAsset({
    apiUrl,
    token,
    owner,
    repo,
    tag,
    notes,
    prerelease: Boolean(version && version.includes('-')),
    artifactPath,
    logPrefix: '[Forgejo]',
    logger,
  });
}

module.exports = {
  publish,
  publishReleaseAsset,
  getReleaseByTag,
  downloadReleaseAsset,
};

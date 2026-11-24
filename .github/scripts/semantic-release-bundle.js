/**
 * Local semantic-release plugin replacing @MorpheApp/changelog.
 * Manages CHANGELOG.md and patches-bundle.json metadata with support for any git host.
 */

const fs = require('node:fs');
const path = require('node:path');
const { parseRepositoryUrl } = require('./repo-url.js');

const DEFAULT_DOWNLOAD_URL_TEMPLATE =
  'https://git.kvkdns.org/${owner}/${repo}/releases/download/v${version}/app-release-${version}.apk';
const DEFAULT_SIGNATURE_URL_TEMPLATE =
  'https://git.kvkdns.org/${owner}/${repo}/releases/download/v${version}/app-release-${version}.apk.asc';

function isNonEmptyString(value) {
  return typeof value === 'string' && value.trim().length > 0;
}

function resolveConfig(pluginConfig = {}) {
  const { changelogFile, changelogTitle, releaseJson = {} } = pluginConfig;

  return {
    changelogFile:
      changelogFile === undefined || changelogFile === null ? 'CHANGELOG.md' : changelogFile,
    changelogTitle:
      changelogTitle === undefined || changelogTitle === null ? undefined : changelogTitle,
    releaseJson: {
      enabled: releaseJson.enabled !== false,
      path: releaseJson.path === undefined || releaseJson.path === null ? 'release.json' : releaseJson.path,
      downloadUrlTemplate:
        releaseJson.downloadUrlTemplate === undefined || releaseJson.downloadUrlTemplate === null
          ? DEFAULT_DOWNLOAD_URL_TEMPLATE
          : releaseJson.downloadUrlTemplate,
      signatureUrlTemplate:
        releaseJson.signatureUrlTemplate === undefined || releaseJson.signatureUrlTemplate === null
          ? DEFAULT_SIGNATURE_URL_TEMPLATE
          : releaseJson.signatureUrlTemplate,
    },
  };
}

function log(context, message, ...args) {
  if (context && context.logger && typeof context.logger.log === 'function') {
    context.logger.log(message, ...args);
  }
}

let verified = false;

async function verifyConditions(pluginConfig = {}, context) {
  const { changelogFile, changelogTitle } = pluginConfig;

  if (changelogFile !== undefined && changelogFile !== null && !isNonEmptyString(changelogFile)) {
    throw new Error(`[Bundle] Invalid option changelogFile: ${changelogFile}`);
  }

  if (changelogTitle !== undefined && changelogTitle !== null && !isNonEmptyString(changelogTitle)) {
    throw new Error(`[Bundle] Invalid option changelogTitle: ${changelogTitle}`);
  }

  verified = true;
}

async function prepare(pluginConfig = {}, context = {}) {
  if (!verified) {
    await verifyConditions(pluginConfig, context);
  }

  const { cwd, nextRelease, options } = context;
  const { notes, version } = nextRelease || {};

  if (!notes) {
    return;
  }

  if (options && options.dryRun) {
    log(context, `[Bundle] Dry run: skipping changelog and bundle generation for ${version}`);
    return;
  }

  const { changelogFile, changelogTitle, releaseJson } = resolveConfig(pluginConfig);
  const changelogPath = path.resolve(cwd || process.cwd(), changelogFile);

  fs.mkdirSync(path.dirname(changelogPath), { recursive: true });
  if (!fs.existsSync(changelogPath)) {
    fs.writeFileSync(changelogPath, '');
  }

  const currentFile = fs.readFileSync(changelogPath, 'utf8').trim();

  if (currentFile) {
    log(context, 'Update %s', changelogPath);
  } else {
    log(context, 'Create %s', changelogPath);
  }

  const currentContent =
    changelogTitle && currentFile.startsWith(changelogTitle)
      ? currentFile.slice(changelogTitle.length).trim()
      : currentFile;
  const content = `${notes.trim()}\n${currentContent ? `\n${currentContent}\n` : ''}`;

  fs.writeFileSync(changelogPath, changelogTitle ? `${changelogTitle}\n\n${content}` : content);

  if (releaseJson.enabled) {
    const releaseJsonPath = path.resolve(cwd || process.cwd(), releaseJson.path);

    if (!options || !options.repositoryUrl) {
      throw new Error('[Bundle] options.repositoryUrl is not set');
    }

    const { owner, repo } = parseRepositoryUrl(options.repositoryUrl);
    if (!owner || !repo) {
      throw new Error(`[Bundle] Cannot derive owner/repo from repositoryUrl: ${options.repositoryUrl}`);
    }

    const applyTemplate = (template) => {
      if (typeof template !== 'string') {
        return '';
      }
      const substituted = template
        .replace(/\$\{version\}/g, version)
        .replace(/\$\{owner\}/g, owner)
        .replace(/\$\{repo\}/g, repo);

      if (
        substituted.includes('${owner}') ||
        substituted.includes('${repo}') ||
        substituted.includes('${version}')
      ) {
        throw new Error(`[Bundle] Failed to fully substitute template: ${template}`);
      }
      return substituted;
    };

    const releaseData = {
      created_at: new Date().toISOString().replace(/\.\d{3}Z$/, ''),
      description: notes.trim(),
      download_url: applyTemplate(releaseJson.downloadUrlTemplate),
      signature_download_url: applyTemplate(releaseJson.signatureUrlTemplate),
      version,
    };

    fs.mkdirSync(path.dirname(releaseJsonPath), { recursive: true });
    fs.writeFileSync(releaseJsonPath, `${JSON.stringify(releaseData, null, 2)}\n`);

    log(context, 'Create %s', releaseJsonPath);
  }
}

module.exports = { verifyConditions, prepare };

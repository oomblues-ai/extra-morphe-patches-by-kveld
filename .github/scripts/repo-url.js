/**
 * Shared helper for parsing repository URLs across hosts (Codeberg, GitHub, GitLab, etc.).
 */

function parseRepositoryUrl(repositoryUrl) {
  if (typeof repositoryUrl !== 'string' || !repositoryUrl.trim()) {
    throw new Error(`[Codeberg] Cannot derive owner/repo from repositoryUrl: ${repositoryUrl}`);
  }
  const clean = repositoryUrl.trim().replace(/\/+$/, '').replace(/\.git$/, '');

  // git@host:owner/repo
  const scpMatch = clean.match(/^(?:[^@/:]+@)?[^:/]+:([^/]+)\/([^/]+)$/);
  if (scpMatch) {
    return { owner: scpMatch[1], repo: scpMatch[2] };
  }

  // (proto)://(user@)?host(:port)?/owner/repo
  const urlMatch = clean.match(/^[a-zA-Z+]+:\/\/(?:[^@/:]+@)?[^:/]+(?::\d+)?\/([^/]+)\/([^/]+)$/);
  if (urlMatch) {
    return { owner: urlMatch[1], repo: urlMatch[2] };
  }

  throw new Error(`[Codeberg] Cannot derive owner/repo from repositoryUrl: ${repositoryUrl}`);
}

module.exports = { parseRepositoryUrl };

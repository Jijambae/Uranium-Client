/**
 * Public GitHub repository used by the Stable update channel.
 * Manifests are read from the main branch; no GitHub token is required.
 */
export const UPDATE_CONFIG = {
  githubOwner: "Jijambae",
  githubRepository: "Uranium-Client",
  manifestBranch: "main",
  channel: "stable" as const,
};

export function isUpdateRepositoryConfigured(): boolean {
  return Boolean(UPDATE_CONFIG.githubOwner && UPDATE_CONFIG.githubRepository);
}

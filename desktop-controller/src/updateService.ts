import { UPDATE_CONFIG, isUpdateRepositoryConfigured } from "./updateConfig";
import desktopPackage from "../package.json";

export type UpdateComponent = "desktop" | "mod";
export type UpdateManifest = {
  schemaVersion: 1;
  component: UpdateComponent;
  channel: "stable";
  version: string;
  publishedAt: string;
  notes: string;
  downloadUrl: string;
  sha256: string;
  // Required for the mod manifest; omitted for the desktop manifest.
  minecraftVersion?: string;
  fabricLoader?: string;
  modId?: string;
};

export type ComponentUpdate = {
  component: UpdateComponent;
  currentVersion: string;
  latestVersion: string;
  updateAvailable: boolean;
  comparison: -1 | 0 | 1;
  manifest: UpdateManifest;
};

const CURRENT_VERSIONS: Record<UpdateComponent, string> = {
  desktop: desktopPackage.version,
  // Keep this value synchronized with `version` in the root gradle.properties.
  mod: "1.0.0",
};

function compareVersions(left: string, right: string): number {
  const parse = (value: string) => {
    const match = /^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-([0-9A-Za-z.-]+))?$/.exec(value);
    if (!match) throw new Error(`Некорректный номер версии: ${value}`);
    return { parts: match.slice(1, 4).map(Number), pre: match[4] ?? null };
  };
  const a = parse(left);
  const b = parse(right);
  for (let i = 0; i < 3; i++) {
    if (a.parts[i] !== b.parts[i]) return a.parts[i] > b.parts[i] ? 1 : -1;
  }
  if (a.pre === b.pre) return 0;
  if (a.pre === null) return 1;
  if (b.pre === null) return -1;
  return a.pre.localeCompare(b.pre, undefined, { numeric: true });
}

function validateManifest(value: unknown, component: UpdateComponent): UpdateManifest {
  if (!value || typeof value !== "object") throw new Error("Манифест имеет неверный формат.");
  const item = value as Partial<UpdateManifest>;
  if (item.schemaVersion !== 1 || item.component !== component || item.channel !== "stable") {
    throw new Error(`Манифест ${component} не соответствует схеме Stable v1.`);
  }
  if (typeof item.version !== "string" || !/^\d+\.\d+\.\d+$/.test(item.version)) {
    throw new Error("Stable-манифест должен содержать версию в формате MAJOR.MINOR.PATCH без prerelease.");
  }
  compareVersions(item.version, item.version);
  if (typeof item.publishedAt !== "string" || Number.isNaN(Date.parse(item.publishedAt))) {
    throw new Error("В манифесте некорректная дата публикации.");
  }
  if (typeof item.notes !== "string" || typeof item.downloadUrl !== "string" ||
      typeof item.sha256 !== "string" || !/^[a-f0-9]{64}$/i.test(item.sha256)) {
    throw new Error("В манифесте отсутствуют заметки, ссылка или SHA-256.");
  }
  const url = new URL(item.downloadUrl);
  if (url.protocol !== "https:" || !["github.com", "objects.githubusercontent.com"].includes(url.hostname)) {
    throw new Error("Ссылка на файл должна вести на HTTPS GitHub.");
  }
  if (component === "mod" && (!item.minecraftVersion || !item.fabricLoader || !item.modId)) {
    throw new Error("В манифесте мода должны быть указаны Minecraft, Fabric Loader и mod ID.");
  }
  return item as UpdateManifest;
}

async function fetchManifest(component: UpdateComponent): Promise<UpdateManifest> {
  const { githubOwner, githubRepository, manifestBranch, channel } = UPDATE_CONFIG;
  const url = `https://raw.githubusercontent.com/${encodeURIComponent(githubOwner)}/${encodeURIComponent(githubRepository)}/${encodeURIComponent(manifestBranch)}/updates/${channel}/${component}.json`;
  const response = await fetch(url, { headers: { Accept: "application/json" }, cache: "no-store" });
  if (!response.ok) {
    if (response.status === 404) throw new Error(`Манифест ${component} не найден (HTTP 404).`);
    throw new Error(`GitHub вернул HTTP ${response.status} при проверке ${component}.`);
  }
  return validateManifest(await response.json(), component);
}

export async function checkForUpdates(): Promise<ComponentUpdate[]> {
  if (!isUpdateRepositoryConfigured()) {
    throw new Error("GitHub-репозиторий обновлений не настроен. Укажи владельца и имя репозитория в src/updateConfig.ts.");
  }
  const [desktop, mod] = await Promise.all([
    fetchManifest("desktop"),
    fetchManifest("mod"),
  ]);
  return [desktop, mod].map((manifest) => {
    const currentVersion = CURRENT_VERSIONS[manifest.component];
    const comparison = compareVersions(manifest.version, currentVersion) as -1 | 0 | 1;
    return {
      component: manifest.component,
      currentVersion,
      latestVersion: manifest.version,
      updateAvailable: comparison > 0,
      comparison,
      manifest,
    };
  });
}

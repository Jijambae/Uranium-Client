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
    const match =
      /^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-([0-9A-Za-z.-]+))?$/.exec(value);

    if (!match) {
      throw new Error(`Некорректный номер версии: ${value}`);
    }

    return {
      parts: match.slice(1, 4).map(Number),
      pre: match[4] ?? null,
    };
  };

  const a = parse(left);
  const b = parse(right);

  for (let i = 0; i < 3; i++) {
    if (a.parts[i] !== b.parts[i]) {
      return a.parts[i] > b.parts[i] ? 1 : -1;
    }
  }

  if (a.pre === b.pre) return 0;
  if (a.pre === null) return 1;
  if (b.pre === null) return -1;

  return a.pre.localeCompare(b.pre, undefined, { numeric: true });
}

function validateManifest(
  value: unknown,
  component: UpdateComponent,
): UpdateManifest {
  if (!value || typeof value !== "object" || Array.isArray(value)) {
    throw new Error("Манифест имеет неверный формат.");
  }

  const item = value as Partial<UpdateManifest>;

  if (
    item.schemaVersion !== 1 ||
    item.component !== component ||
    item.channel !== "stable"
  ) {
    throw new Error(`Манифест ${component} не соответствует схеме Stable v1.`);
  }

  if (
    typeof item.version !== "string" ||
    !/^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/.test(item.version)
  ) {
    throw new Error(
      "Stable-манифест должен содержать версию MAJOR.MINOR.PATCH без prerelease.",
    );
  }

  compareVersions(item.version, item.version);

  if (
    typeof item.publishedAt !== "string" ||
    Number.isNaN(Date.parse(item.publishedAt))
  ) {
    throw new Error("В манифесте некорректная дата публикации.");
  }

  if (
    typeof item.notes !== "string" ||
    typeof item.downloadUrl !== "string" ||
    typeof item.sha256 !== "string" ||
    !/^[a-f0-9]{64}$/i.test(item.sha256)
  ) {
    throw new Error("В манифесте отсутствуют заметки, ссылка или SHA-256.");
  }

  let url: URL;
  try {
    url = new URL(item.downloadUrl);
  } catch {
    throw new Error("В манифесте указана некорректная ссылка.");
  }

  if (
    url.protocol !== "https:" ||
    !["github.com", "objects.githubusercontent.com"].includes(url.hostname)
  ) {
    throw new Error("Ссылка на файл должна вести на HTTPS GitHub.");
  }

  if (
    component === "mod" &&
    (
      typeof item.minecraftVersion !== "string" ||
      !item.minecraftVersion.trim() ||
      typeof item.fabricLoader !== "string" ||
      !item.fabricLoader.trim() ||
      typeof item.modId !== "string" ||
      !item.modId.trim()
    )
  ) {
    throw new Error(
      "В манифесте мода должны быть указаны Minecraft, Fabric Loader и mod ID.",
    );
  }

  return item as UpdateManifest;
}

async function fetchManifest(
  component: UpdateComponent,
): Promise<UpdateManifest> {
  const {
    githubOwner,
    githubRepository,
    manifestBranch,
    channel,
  } = UPDATE_CONFIG;

  const url =
    `https://raw.githubusercontent.com/` +
    `${encodeURIComponent(githubOwner)}/` +
    `${encodeURIComponent(githubRepository)}/` +
    `${encodeURIComponent(manifestBranch)}/` +
    `updates/${channel}/${component}.json`;

  const response = await fetch(url, {
    headers: { Accept: "application/json" },
    cache: "no-store",
  });

  if (!response.ok) {
    if (response.status === 404) {
      throw new Error(`Манифест ${component} не опубликован (HTTP 404).`);
    }

    throw new Error(
      `GitHub вернул HTTP ${response.status} при проверке ${component}.`,
    );
  }

  let payload: unknown;
  try {
    payload = await response.json();
  } catch {
    throw new Error(`Манифест ${component} содержит некорректный JSON.`);
  }

  return validateManifest(payload, component);
}

function toComponentUpdate(
  manifest: UpdateManifest,
  currentVersions: Partial<Record<UpdateComponent, string>> = {},
): ComponentUpdate {
  const currentVersion = currentVersions[manifest.component] ?? CURRENT_VERSIONS[manifest.component];
  const comparison = compareVersions(
    manifest.version,
    currentVersion,
  ) as -1 | 0 | 1;

  return {
    component: manifest.component,
    currentVersion,
    latestVersion: manifest.version,
    updateAvailable: comparison > 0,
    comparison,
    manifest,
  };
}

/**
 * Checks the Desktop Client and Fabric mod independently.
 *
 * A missing or invalid manifest for one component does not prevent the other
 * component from being checked. The function throws only when neither
 * component could be checked successfully.
 */
export async function checkForUpdates(currentVersions: Partial<Record<UpdateComponent, string>> = {}): Promise<ComponentUpdate[]> {
  if (!isUpdateRepositoryConfigured()) {
    throw new Error(
      "GitHub-репозиторий обновлений не настроен. " +
      "Проверь владельца и имя репозитория в src/updateConfig.ts.",
    );
  }

  const components: UpdateComponent[] = ["mod"];

  const checks = await Promise.all(
    components.map(async (component) => {
      try {
        const manifest = await fetchManifest(component);
        return {
          component,
          update: toComponentUpdate(manifest, currentVersions),
          error: null as string | null,
        };
      } catch (error) {
        const message =
          error instanceof Error ? error.message : "Неизвестная ошибка проверки.";

        return {
          component,
          update: null,
          error: message,
        };
      }
    }),
  );

  const updates = checks
    .map((check) => check.update)
    .filter((update): update is ComponentUpdate => update !== null);

  const failures = checks.filter((check) => check.error !== null);

  if (failures.length > 0) {
    console.warn(
      "[Uranium Update] Некоторые компоненты не удалось проверить:",
      failures.map((failure) => `${failure.component}: ${failure.error}`),
    );
  }

  if (updates.length === 0) {
    throw new Error(
      failures
        .map((failure) => `${failure.component}: ${failure.error}`)
        .join("\n"),
    );
  }

  return updates;
}

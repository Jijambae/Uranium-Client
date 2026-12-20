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

const MANIFEST_TIMEOUT_MS = 15_000;
const MAX_MANIFEST_BYTES = 64 * 1024;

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

  if (component === "mod") {
    const expectedPath =
      `/${UPDATE_CONFIG.githubOwner}/${UPDATE_CONFIG.githubRepository}` +
      `/releases/download/mod-v${item.version}` +
      `/uranium-client-${item.version}.jar`;

    if (
      url.protocol !== "https:" ||
      url.origin !== "https://github.com" ||
      url.pathname !== expectedPath ||
      url.search !== "" ||
      url.hash !== "" ||
      url.username !== "" ||
      url.password !== ""
    ) {
      throw new Error(
        "Ссылка на мод должна вести на соответствующий официальный GitHub Release Uranium Client.",
      );
    }
  } else if (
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
      item.modId !== "uranium-client"
    )
  ) {
    throw new Error(
      "В манифесте мода должны быть указаны Minecraft, Fabric Loader и корректный mod ID.",
    );
  }

  return item as UpdateManifest;
}

async function readLimitedResponseText(
  response: Response,
  maximumBytes: number,
): Promise<string> {
  const declaredLength = Number(response.headers.get("content-length"));
  if (Number.isFinite(declaredLength) && declaredLength > maximumBytes) {
    throw new Error("Размер манифеста превышает допустимый лимит 64 КБ.");
  }

  if (!response.body) {
    const text = await response.text();
    if (new TextEncoder().encode(text).byteLength > maximumBytes) {
      throw new Error("Размер манифеста превышает допустимый лимит 64 КБ.");
    }
    return text;
  }

  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let totalBytes = 0;

  try {
    while (true) {
      const result = await reader.read();
      if (result.done) break;
      totalBytes += result.value.byteLength;

      if (totalBytes > maximumBytes) {
        await reader.cancel();
        throw new Error("Размер манифеста превышает допустимый лимит 64 КБ.");
      }

      chunks.push(result.value);
    }
  } finally {
    reader.releaseLock();
  }

  const combined = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    combined.set(chunk, offset);
    offset += chunk.byteLength;
  }

  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(combined);
  } catch {
    throw new Error("Манифест содержит некорректную кодировку UTF-8.");
  }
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

  const controller = new AbortController();
  const timeout = window.setTimeout(
    () => controller.abort(),
    MANIFEST_TIMEOUT_MS,
  );

  try {
    const response = await fetch(url, {
      headers: { Accept: "application/json" },
      cache: "no-store",
      signal: controller.signal,
    });

    if (!response.ok) {
      if (response.status === 404) {
        throw new Error(`Манифест ${component} не опубликован (HTTP 404).`);
      }

      throw new Error(
        `GitHub вернул HTTP ${response.status} при проверке ${component}.`,
      );
    }

    const raw = await readLimitedResponseText(response, MAX_MANIFEST_BYTES);
    let payload: unknown;
    try {
      payload = JSON.parse(raw);
    } catch {
      throw new Error(`Манифест ${component} содержит некорректный JSON.`);
    }

    return validateManifest(payload, component);
  } catch (error) {
    if (controller.signal.aborted) {
      throw new Error(
        `Время ожидания ответа GitHub истекло (${MANIFEST_TIMEOUT_MS / 1000} с). Проверь интернет и повтори проверку.`,
      );
    }

    if (error instanceof Error) {
      if (
        error.message.startsWith("Манифест ") ||
        error.message.startsWith("GitHub вернул HTTP") ||
        error.message.startsWith("Размер манифеста") ||
        error.message.startsWith("Ссылка на мод") ||
        error.message.startsWith("Ссылка на файл") ||
        error.message.startsWith("В манифесте") ||
        error.message.startsWith("Stable-манифест")
      ) {
        throw error;
      }

      throw new Error(
        `Не удалось получить манифест ${component}: ${error.message}`,
      );
    }

    throw new Error(`Не удалось получить манифест ${component}.`);
  } finally {
    window.clearTimeout(timeout);
  }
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

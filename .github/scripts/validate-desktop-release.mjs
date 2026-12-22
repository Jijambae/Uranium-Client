import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const repositoryRoot = resolve(dirname(fileURLToPath(import.meta.url)), "../..");

function readJson(relativePath) {
  try {
    return JSON.parse(readFileSync(resolve(repositoryRoot, relativePath), "utf8"));
  } catch (error) {
    throw new Error(`Cannot read valid JSON from ${relativePath}: ${error.message}`);
  }
}

function readText(relativePath) {
  try {
    return readFileSync(resolve(repositoryRoot, relativePath), "utf8");
  } catch (error) {
    throw new Error(`Cannot read ${relativePath}: ${error.message}`);
  }
}

function fail(message) {
  throw new Error(`[Desktop Release Validation] ${message}`);
}

function parseStableSemver(value, label) {
  if (typeof value !== "string" || !/^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/.test(value)) {
    fail(`${label} must be a stable MAJOR.MINOR.PATCH version.`);
  }
  return value.split(".").map(Number);
}

function compareSemver(left, right) {
  for (let index = 0; index < 3; index += 1) {
    if (left[index] !== right[index]) return left[index] < right[index] ? -1 : 1;
  }
  return 0;
}

const packageJson = readJson("desktop-controller/package.json");
const packageLock = readJson("desktop-controller/package-lock.json");
const tauriConfig = readJson("desktop-controller/src-tauri/tauri.conf.json");
const modManifest = readJson("updates/stable/mod.json");

const cargoToml = readText("desktop-controller/src-tauri/Cargo.toml");
const cargoLock = readText("desktop-controller/src-tauri/Cargo.lock");
const gradleProperties = readText("gradle.properties");

const desktopVersion = packageJson.version;
parseStableSemver(desktopVersion, "package.json version");

if (packageLock.version !== desktopVersion) {
  fail(`package-lock.json top-level version (${packageLock.version}) does not match package.json (${desktopVersion}).`);
}

if (packageLock.packages?.[""]?.version !== desktopVersion) {
  fail(`package-lock.json root package version does not match ${desktopVersion}.`);
}

if (tauriConfig.version !== desktopVersion) {
  fail(`tauri.conf.json version (${tauriConfig.version}) does not match package.json (${desktopVersion}).`);
}

const cargoTomlMatch = /^\[package\]\s*[\s\S]*?^version\s*=\s*"([^"]+)"/m.exec(cargoToml);
if (!cargoTomlMatch || cargoTomlMatch[1] !== desktopVersion) {
  fail("Cargo.toml package version does not match package.json.");
}

const cargoLockMatches = [
  ...cargoLock.matchAll(/\[\[package\]\]\r?\nname = "uranium-control"\r?\nversion = "([^"]+)"/g),
];
if (cargoLockMatches.length !== 1 || cargoLockMatches[0][1] !== desktopVersion) {
  fail("Cargo.lock must contain exactly one uranium-control package at the Desktop version.");
}

if (tauriConfig.productName !== "Uranium Control") {
  fail("Unexpected Tauri productName.");
}

if (tauriConfig.bundle?.createUpdaterArtifacts !== true) {
  fail("Tauri updater artifacts must remain enabled.");
}

const updaterEndpoints = tauriConfig.plugins?.updater?.endpoints ?? [];
if (!updaterEndpoints.includes("https://github.com/Jijambae/Uranium-Client/releases/latest/download/latest.json")) {
  fail("Tauri updater endpoint must point to the GitHub latest.json release asset.");
}

const modVersionMatch = /^version=(.+)$/m.exec(gradleProperties);
const minecraftVersionMatch = /^minecraft_version=(.+)$/m.exec(gradleProperties);
const loaderVersionMatch = /^loader_version=(.+)$/m.exec(gradleProperties);

if (!modVersionMatch || !minecraftVersionMatch || !loaderVersionMatch) {
  fail("gradle.properties is missing version, minecraft_version or loader_version.");
}

const sourceModVersion = parseStableSemver(modVersionMatch[1], "gradle.properties version");
const publishedModVersion = parseStableSemver(modManifest.version, "Stable mod manifest version");

if (
  modManifest.schemaVersion !== 1 ||
  modManifest.component !== "mod" ||
  modManifest.channel !== "stable" ||
  modManifest.modId !== "uranium-client"
) {
  fail("updates/stable/mod.json has an unexpected schema, component, channel or mod ID.");
}

// The source tree may intentionally be ahead of the latest published release.
// The stable manifest must never point to a version newer than the source.
if (compareSemver(publishedModVersion, sourceModVersion) > 0) {
  fail(`Stable mod manifest version (${modManifest.version}) is newer than gradle.properties (${modVersionMatch[1]}).`);
}

if (modManifest.minecraftVersion !== minecraftVersionMatch[1]) {
  fail("Stable mod manifest Minecraft version does not match gradle.properties.");
}

if (modManifest.fabricLoader !== loaderVersionMatch[1]) {
  fail("Stable mod manifest Fabric Loader version does not match gradle.properties.");
}

if (!/^[a-f0-9]{64}$/i.test(modManifest.sha256 ?? "")) {
  fail("Stable mod manifest must contain a 64-character SHA-256 digest.");
}

const expectedModUrl =
  `https://github.com/Jijambae/Uranium-Client/releases/download/mod-v${modManifest.version}` +
  `/uranium-client-${modManifest.version}.jar`;

if (modManifest.downloadUrl !== expectedModUrl) {
  fail("Stable mod manifest download URL does not match the official versioned release asset.");
}

if (Number.isNaN(Date.parse(modManifest.publishedAt))) {
  fail("Stable mod manifest publishedAt is not a valid date.");
}

console.log(
  `[Desktop Release Validation] OK: Desktop ${desktopVersion}; source Fabric mod ${modVersionMatch[1]}; latest published Fabric mod ${modManifest.version}; Minecraft ${modManifest.minecraftVersion}; Fabric Loader ${modManifest.fabricLoader}.`,
);

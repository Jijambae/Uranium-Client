import { invoke } from "@tauri-apps/api/core";

export type ModInstallerManifest = {
  version: string;
  downloadUrl: string;
  sha256: string;
  minecraftVersion: string;
  fabricLoader: string;
  modId: string;
};

export type MinecraftDirectoryStatus = {
  minecraftDir: string;
  modsDir: string;
  modsDirectoryExists: boolean;
  existingModFiles: string[];
};

export type ModInstallResult = {
  version: string;
  installedFile: string;
  minecraftDir: string;
  modsDir: string;
  backupDir: string | null;
  sha256: string;
};

export type ModBackupInfo = {
  backupDir: string;
  label: string;
  createdAt: number | null;
  minecraftDir: string | null;
  files: string[];
};

export type ModRestoreResult = {
  minecraftDir: string;
  modsDir: string;
  restoredFiles: string[];
  rollbackBackupDir: string | null;
};

export function getDefaultMinecraftDirectory(): Promise<string> {
  return invoke<string>("get_default_minecraft_dir");
}

export function inspectMinecraftDirectory(
  minecraftDir: string,
): Promise<MinecraftDirectoryStatus> {
  return invoke<MinecraftDirectoryStatus>("inspect_minecraft_directory", {
    minecraftDir,
  });
}

export function installMinecraftMod(
  minecraftDir: string,
  manifest: ModInstallerManifest,
): Promise<ModInstallResult> {
  return invoke<ModInstallResult>("install_minecraft_mod", {
    minecraftDir,
    manifest,
  });
}

export function getModBackups(): Promise<ModBackupInfo[]> {
  return invoke<ModBackupInfo[]>("list_mod_backups");
}

export function restoreModBackupFiles(
  minecraftDir: string,
  backupDir: string,
): Promise<ModRestoreResult> {
  return invoke<ModRestoreResult>("restore_mod_backup", {
    minecraftDir,
    backupDir,
  });
}

import { useCallback, useEffect, useRef, useState } from "react";
import { check, type Update } from "@tauri-apps/plugin-updater";
import { relaunch } from "@tauri-apps/plugin-process";
import { AlertCircle, CheckCircle2, Download, RefreshCw, ShieldCheck } from "lucide-react";
import appPackage from "../package.json";
import "./desktopUpdater.css";

type Phase =
  | "checking"
  | "current"
  | "available"
  | "confirm"
  | "downloading"
  | "restarting"
  | "error";

type Props = {
  onLog?: (message: string) => void;
};

type UpdateInfo = {
  version: string;
  currentVersion: string;
  notes: string;
  date: string;
};

function getUpdaterErrorMessage(reason: unknown): string {
  const raw =
    reason instanceof Error
      ? reason.message
      : typeof reason === "string"
        ? reason
        : "Неизвестная ошибка обновления.";

  const safeDetail = raw
    .replace(/https?:\/\/\S+/gi, "[адрес сервера]")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 360);

  if (/signature|minisign|verify|verification/i.test(raw)) {
    return "Проверка цифровой подписи обновления не пройдена. Установка отменена. Не устанавливай этот файл вручную; сообщи об ошибке разработчику.";
  }

  if (/timeout|timed out|dns|network|connection|fetch failed|failed to connect|offline/i.test(raw)) {
    return "Не удалось связаться с сервером обновлений GitHub. Проверь интернет-соединение и нажми «Проверить снова».";
  }

  if (/404|not found/i.test(raw)) {
    return "GitHub не нашёл опубликованный пакет обновления. Возможно, релиз ещё не опубликован или его файлы недоступны.";
  }

  if (/permission denied|access is denied|拒绝访问/i.test(raw)) {
    return "Windows запретила доступ к файлам обновления. Закрой другие экземпляры Uranium Control и повтори попытку.";
  }

  return safeDetail
    ? `Не удалось выполнить обновление: ${safeDetail}`
    : "Не удалось выполнить обновление. Повтори проверку.";
}

export default function DesktopUpdater({ onLog }: Props) {
  const [phase, setPhase] = useState<Phase>("checking");
  const [info, setInfo] = useState<UpdateInfo | null>(null);
  const [error, setError] = useState("");
  const [downloadedBytes, setDownloadedBytes] = useState(0);
  const [contentLength, setContentLength] = useState<number | null>(null);
  const pendingUpdate = useRef<Update | null>(null);
  const checkInFlight = useRef(false);
  const installInFlight = useRef(false);
  const logRef = useRef(onLog);

  useEffect(() => {
    logRef.current = onLog;
  }, [onLog]);

  const checkNow = useCallback(async () => {
    if (checkInFlight.current || installInFlight.current) return;
    checkInFlight.current = true;
    pendingUpdate.current?.close();
    pendingUpdate.current = null;
    setError("");
    setInfo(null);
    setDownloadedBytes(0);
    setContentLength(null);
    setPhase("checking");

    try {
      const update = await check({ timeout: 30_000 });

      if (!update) {
        setPhase("current");
        logRef.current?.("Uranium Control: установлена последняя версия.");
        return;
      }

      pendingUpdate.current = update;
      setInfo({
        version: update.version,
        currentVersion: update.currentVersion,
        notes: update.body ?? "",
        date: update.date ?? "",
      });
      setPhase("available");
      logRef.current?.(`Uranium Control: доступно обновление ${update.version}.`);
    } catch (reason) {
      const message = getUpdaterErrorMessage(reason);
      setError(message);
      setPhase("error");
      logRef.current?.(`Ошибка проверки Desktop Updater: ${message}`);
    } finally {
      checkInFlight.current = false;
    }
  }, []);

  useEffect(() => {
    void checkNow();
    return () => {
      pendingUpdate.current?.close();
      pendingUpdate.current = null;
    };
  }, [checkNow]);

  const installConfirmed = async () => {
    if (installInFlight.current) return;
    const update = pendingUpdate.current;
    if (!update) {
      setError("Нет подготовленного обновления. Выполни проверку ещё раз.");
      setPhase("error");
      return;
    }

    installInFlight.current = true;
    setError("");
    setDownloadedBytes(0);
    setContentLength(null);
    setPhase("downloading");

    let received = 0;

    try {
      await update.downloadAndInstall((event) => {
        if (event.event === "Started") {
          setContentLength(event.data.contentLength ?? null);
          setDownloadedBytes(0);
        } else if (event.event === "Progress") {
          received += event.data.chunkLength;
          setDownloadedBytes(received);
        } else if (event.event === "Finished") {
          setDownloadedBytes(received);
        }
      });

      setPhase("restarting");
      logRef.current?.("Uranium Control: обновление установлено, выполняется перезапуск.");
      await relaunch();
    } catch (reason) {
      const message = getUpdaterErrorMessage(reason);
      pendingUpdate.current?.close();
      pendingUpdate.current = null;
      setError(message);
      setPhase("error");
      logRef.current?.(`Ошибка установки Desktop Updater: ${message}`);
    } finally {
      installInFlight.current = false;
    }
  };

  const percent =
    contentLength && contentLength > 0
      ? Math.min(100, Math.round((downloadedBytes / contentLength) * 100))
      : null;

  const formatBytes = (value: number) => {
    if (value < 1024 * 1024) return `${(value / 1024).toFixed(0)} КБ`;
    return `${(value / (1024 * 1024)).toFixed(1)} МБ`;
  };

  return (
    <div className="desktop-updater-panel">
      <div className="desktop-updater-top">
        <div className="desktop-updater-title">
          <span className="desktop-updater-icon"><ShieldCheck size={16} /></span>
          <div>
            <b>Uranium Control</b>
            <small>Подписанные обновления · Stable</small>
          </div>
        </div>
        <span className={`desktop-updater-badge ${phase}`}>
          {phase === "checking" && "ПРОВЕРКА"}
          {phase === "current" && "АКТУАЛЬНО"}
          {phase === "available" && "ДОСТУПНО"}
          {phase === "confirm" && "ОЖИДАЕТ"}
          {phase === "downloading" && "ЗАГРУЗКА"}
          {phase === "restarting" && "ПЕРЕЗАПУСК"}
          {phase === "error" && "ОШИБКА"}
        </span>
      </div>

      <div className="desktop-updater-versions">
        <span>Установлена: <b>{info?.currentVersion ?? appPackage.version}</b></span>
        {info && <span>Новая: <b>{info.version}</b></span>}
      </div>

      {phase === "checking" && (
        <div className="desktop-updater-message">
          <RefreshCw size={14} className="spin" /> Проверяем GitHub Releases…
        </div>
      )}

      {phase === "current" && (
        <div className="desktop-updater-message success">
          <CheckCircle2 size={14} /> Установлена последняя опубликованная версия.
        </div>
      )}

      {phase === "available" && info && (
        <>
          <div className="desktop-updater-message available">
            <Download size={14} /> Доступна версия {info.version}.
          </div>
          {info.notes && <p className="desktop-updater-notes">{info.notes}</p>}
          <button className="update-check-button" onClick={() => setPhase("confirm")}>
            <Download size={14} /> Скачать обновление
          </button>
        </>
      )}

      {phase === "confirm" && info && (
        <div className="desktop-updater-confirm">
          <p>Установщик заменит текущую версию Uranium Control. Приложение будет закрыто для установки.</p>
          <div>
            <button
              className="desktop-updater-install"
              onClick={() => void installConfirmed()}
              disabled={installInFlight.current}
            >
              Установить {info.version}
            </button>
            <button className="desktop-updater-later" onClick={() => setPhase("available")}>
              Позже
            </button>
          </div>
        </div>
      )}

      {phase === "downloading" && (
        <div className="desktop-updater-progress">
          <div className="desktop-updater-progress-label">
            <span>Загрузка и проверка подписи</span>
            <b>{percent === null ? formatBytes(downloadedBytes) : `${percent}%`}</b>
          </div>
          <div className="desktop-updater-progress-track">
            <div style={{ width: `${percent ?? 4}%` }} />
          </div>
          {contentLength !== null && (
            <small>{formatBytes(downloadedBytes)} из {formatBytes(contentLength)}</small>
          )}
        </div>
      )}

      {phase === "restarting" && (
        <div className="desktop-updater-message success">
          <CheckCircle2 size={14} /> Обновление установлено. Перезапускаем приложение…
        </div>
      )}

      {phase === "error" && (
        <div className="desktop-updater-error">
          <AlertCircle size={14} />
          <span>
            {error}
            <small>Подпись проверяется Tauri Updater. При сетевой ошибке можно безопасно повторить проверку.</small>
          </span>
        </div>
      )}

      <div className="desktop-updater-actions">
        <button
          className="desktop-updater-check"
          onClick={() => void checkNow()}
          disabled={phase === "checking" || phase === "downloading" || phase === "restarting"}
        >
          <RefreshCw size={13} className={phase === "checking" ? "spin" : ""} />
          Проверить снова
        </button>
        <span>Установка только после подтверждения</span>
      </div>
    </div>
  );
}

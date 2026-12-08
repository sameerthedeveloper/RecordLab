"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { RecordEditorPanel } from "@/components/RecordEditorPanel";
import { PreviewPanel } from "@/components/PreviewPanel";
import { MobileModeBar } from "@/components/MobileModeBar";
import { AiAssistantModal } from "@/components/AiAssistantModal";
import { DashboardModal } from "@/components/DashboardModal";
import { SettingsModal } from "@/components/SettingsModal";
import { Onboarding } from "@/components/Onboarding";
import { ToastViewport, useToast } from "@/components/Toast";
import { usePaginatedPages } from "@/lib/usePaginatedPages";
import { useVerification } from "@/lib/verification";
import { buildPrintDocumentHTML } from "@/lib/buildPrintHtml";
import { buildRecordDocx } from "@/lib/buildDocx";
import type { TerminalImageOptions } from "@/lib/terminalImage";
import { saveDocument, updateDocument } from "@/lib/firestoreService";
import { RecordLimitError } from "@/lib/billing";
import { UpgradeModal } from "@/components/UpgradeModal";
import { AuthModal } from "@/components/AuthModal";
import { createFolder, setFolderTemplate, useFolders } from "@/lib/folderService";
import { applyTemplate, effectiveLayout, isCustomLayout, pairCount, pairIds, pairTitles } from "@/lib/sections";
import type { AiContext } from "@/lib/aiAssistant";
import { RunCodeModal } from "@/components/RunCodeModal";
import { hashCode, outputTarget } from "@/lib/runner/source";
import { DEFAULT_REMOTE_URL, runCode, type RunResult } from "@/lib/runner";
import { detectLanguage, languageInfo } from "@/lib/runner/languages";
import { CONSENT_KEY, REMOTE_KEY } from "@/components/RunCodeModal";
import { loadIdentity, suggestCommands } from "@/components/TerminalImageModal";
import { renderTerminalImage } from "@/lib/terminalImage";
import type { RlabPayload } from "@/lib/firestoreService";
import { track } from "@/lib/analytics";
import { useAuthUser } from "@/lib/authService";
import { getFirebaseAuth } from "@/lib/firebaseConfig";
import { hasDriveToken, isDriveLinked, uploadPdfToDrive } from "@/lib/googleDrive";
import { getUserSettings, saveUserSettings } from "@/lib/userProfile";
import { collegeGeometry, formatPatch } from "@/lib/recordFormat";
import { createShareLink, loadSharedRecord } from "@/lib/shareLink";
import { applyUiStyle, DEFAULT_SETTINGS, loadSettings, normalizeSettings, saveSettings } from "@/lib/settings";
import type { AppSettings } from "@/lib/settings";
import { DEFAULT_PAGE_BORDER, DEFAULT_RECORD, DEFAULT_WATERMARK } from "@/lib/types";
import type { DownloadFormat, OutputImage, OutputRun, PdfEngine, RecordState, WatermarkOptions } from "@/lib/types";
import type { ParsedLabRecord } from "@/lib/aiAssistant";
import { stampAiText } from "@/lib/aiMark";
import { clearDraft, hasContent, loadDraft, saveDraft } from "@/lib/editorDraft";

function buildFilename(record: RecordState, extension: string): string {
  const title = record.title.trim();
  const rrn = record.rrn.trim();
  let filename = "record-lab";
  if (title) {
    filename += "-" + title.replace(/[<>:"/\\|?*]+/g, "").replace(/\s+/g, "-").toLowerCase();
  }
  if (rrn) {
    filename += "-" + rrn.replace(/[<>:"/\\|?*]+/g, "").replace(/\s+/g, "-").toLowerCase();
  }
  return `${filename}.${extension}`;
}

function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

export default function Home() {
  const { toast, showToast } = useToast();
  // Start from the neutral defaults, matching what the server/static render
  // has no choice but to use (it never sees this browser's localStorage) —
  // then apply the saved settings once mounted. Reading localStorage in a
  // useState initializer instead would make the client's *first* render
  // differ from the server-rendered HTML whenever a real saved value (e.g.
  // watermark.opacity) differs from the default, which React's hydration
  // then flags as a text mismatch.
  const [settings, setSettings] = useState<AppSettings>(DEFAULT_SETTINGS);
  const [record, setRecord] = useState<RecordState>(DEFAULT_RECORD);
  const [watermark, setWatermark] = useState<WatermarkOptions>(DEFAULT_WATERMARK);
  const [mobilePanel, setMobilePanel] = useState<"inputs" | "preview">("inputs");
  const [aiModalOpen, setAiModalOpen] = useState(false);
  const [dashboardOpen, setDashboardOpen] = useState(false);
  const [upgradeOpen, setUpgradeOpen] = useState(false);
  const [upgradeReason, setUpgradeReason] = useState<"full" | "browse">("full");
  const [authOpen, setAuthOpen] = useState(false);
  // A download asked for while signed out; it runs once sign-in completes.
  const [saveAfterAuth, setSaveAfterAuth] = useState(false);
  const [runOpen, setRunOpen] = useState(false);
  // True when the person ticked "run after importing": the dialog starts running by itself.
  const [runAuto, setRunAuto] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [isSavingPdf, setIsSavingPdf] = useState(false);
  const [isSavingCloud, setIsSavingCloud] = useState(false);
  const [isSharing, setIsSharing] = useState(false);
  // Firestore id of the cloud file being edited; null = not saved yet, so the next save creates it.
  const [cloudDocId, setCloudDocId] = useState<string | null>(null);
  // Subject folder the cloud file is saved into (null = none).
  const [cloudFolderId, setCloudFolderId] = useState<string | null>(null);
  const folders = useFolders();
  const [downloadFormat, setDownloadFormat] = useState<DownloadFormat>("pdf");
  // Bumped to remount the editor and preview, so every field (including rich-text ones) starts clean.
  const [editorKey, setEditorKey] = useState(0);
  const [pdfEngine, setPdfEngine] = useState<PdfEngine>("html2pdf");

  const authUser = useAuthUser();
  const printFrameRef = useRef<HTMLIFrameElement>(null);

  // Arrived from a "Choose Basic/Pro" link (/editor?plans=1): open the plan sheet, signing in first if needed.
  const [wantPlans, setWantPlans] = useState(false);
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    if (params.get("plans") !== "1") return;
    params.delete("plans");
    const rest = params.toString();
    window.history.replaceState(null, "", window.location.pathname + (rest ? `?${rest}` : ""));
    setWantPlans(true);
  }, []);
  useEffect(() => {
    if (!wantPlans) return;
    let live = true;
    getFirebaseAuth()
      .authStateReady()
      .then(() => {
        if (!live) return;
        if (getFirebaseAuth().currentUser) {
          setWantPlans(false);
          setUpgradeReason("browse");
          setUpgradeOpen(true);
        } else {
          setAuthOpen(true);
        }
      })
      .catch(() => {});
    return () => {
      live = false;
    };
  }, [wantPlans, authUser]);

  const pages = usePaginatedPages(record);
  // True once the mount effect has had its chance to restore a draft; autosave waits for it so it never overwrites one.
  const [draftArmed, setDraftArmed] = useState(false);
  const recordRef = useRef(record);
  recordRef.current = record;
  // Set once the faculty has verified this record's subject; drawn bottom-right of the last page in every output.
  const verified = useVerification(cloudFolderId);

  // Keep <html data-ui> in step with the saved interface style.
  useEffect(() => {
    applyUiStyle(settings.uiStyle);
  }, [settings.uiStyle]);

  // Drop a folder id that no longer exists (subject deleted from the dashboard).
  useEffect(() => {
    if (cloudFolderId && folders && !folders.some((f) => f.id === cloudFolderId)) setCloudFolderId(null);
  }, [cloudFolderId, folders]);

  // Changing the open subject's layout in Settings reaches the open record if it is still on that subject's old layout.
  const subjectLayout = effectiveLayout(
    cloudFolderId ? folders?.find((f) => f.id === cloudFolderId) : undefined,
    settings.defaultLayout
  );
  const subjectLayoutKey = JSON.stringify(subjectLayout?.sections ?? null) + (subjectLayout?.resultTitle ?? "");
  const lastLayoutRef = useRef<{ folder: string | null; layout: typeof subjectLayout; key: string } | null>(null);
  useEffect(() => {
    const prev = lastLayoutRef.current;
    lastLayoutRef.current = { folder: cloudFolderId, layout: subjectLayout, key: subjectLayoutKey };
    if (!prev || prev.folder !== cloudFolderId || prev.key === subjectLayoutKey) return;
    setRecord((r) =>
      JSON.stringify(r.sections ?? null) === JSON.stringify(prev.layout?.sections ?? null) ? applyTemplate(r, subjectLayout) : r
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cloudFolderId, subjectLayoutKey]);

  // A record opened or restored without a layout (loaded from cloud, draft, or before the subject's folders arrived)
  // takes its subject's template, as long as nothing is typed into the original fields yet.
  useEffect(() => {
    if (!cloudFolderId || !folders || !subjectLayout) return;
    setRecord((r) => {
      if (isCustomLayout(r)) return r;
      const untouched = ![r.aim, r.algorithm, r.source_code, r.output, r.review_questions].some((v) => v.trim()) && r.output_images.length === 0;
      return untouched ? applyTemplate(r, subjectLayout) : r;
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cloudFolderId, folders, subjectLayoutKey]);

  // A cloud file belongs to one account: forget it if the user signs out or switches accounts.
  const lastUidRef = useRef<string | null>(null);
  useEffect(() => {
    const uid = authUser?.uid ?? null;
    if (lastUidRef.current && lastUidRef.current !== uid) {
      setCloudDocId(null);
      setCloudFolderId(null);
    }
    lastUidRef.current = uid;
  }, [authUser]);

  // Runs once after the initial (hydration-safe) render — see the comment
  // on the state above. record/watermark are still exactly DEFAULT_RECORD/
  // DEFAULT_WATERMARK at this point (nothing else can have changed them
  // yet), so seeding them directly here is safe.
  useEffect(() => {
    const s = loadSettings();
    setSettings(s);
    setRecord((prev) =>
      applyTemplate(
        {
          ...prev,
          rrn: s.rrn,
          headerLayout: s.headerLayout,
          pageBorder: s.pageBorder,
          ...(s.recordFormat !== "standard" ? formatPatch(s.recordFormat, s.headerLayout, s.pageBorder) : {}),
        },
        s.defaultLayout
      )
    );
    setWatermark(() => ({ ...DEFAULT_WATERMARK, ...s.watermark }));

    // Opened from a share link: load the shared snapshot as a fresh, unsaved copy.
    const params = new URLSearchParams(window.location.search);
    const shareId = params.get("share");
    // "New record" from Home (or the app shortcut): start clean instead of bringing back the last draft.
    const startFresh = params.get("new") === "1";
    if (startFresh) {
      clearDraft();
      window.history.replaceState(null, "", window.location.pathname);
    }
    let restoring = !shareId && !startFresh;
    if (shareId) {
      window.history.replaceState(null, "", window.location.pathname);
      loadSharedRecord(shareId)
        .then((payload) => {
          if (!payload) return showToast("This share link is invalid or was removed.");
          setRecord({ ...DEFAULT_RECORD, ...payload.record });
          if (payload.watermark) setWatermark({ ...DEFAULT_WATERMARK, ...payload.watermark });
          showToast("Opened a shared record. Edit freely, your changes stay with you.");
        })
        .catch(() => showToast("Unable to open the share link."));
    }

    // A file opened from /dashboard is handed over through sessionStorage,
    // since the editor's state lives in this page's memory only.
    try {
      const pending = sessionStorage.getItem("recordlab.pendingLoad");
      if (pending) {
        sessionStorage.removeItem("recordlab.pendingLoad");
        setCloudDocId(sessionStorage.getItem("recordlab.pendingLoadId"));
        sessionStorage.removeItem("recordlab.pendingLoadId");
        setCloudFolderId(sessionStorage.getItem("recordlab.pendingLoadFolder"));
        sessionStorage.removeItem("recordlab.pendingLoadFolder");
        const payload = JSON.parse(pending) as RlabPayload;
        setRecord({ ...DEFAULT_RECORD, ...payload.record });
        if (payload.watermark) setWatermark({ ...DEFAULT_WATERMARK, ...payload.watermark });
        showToast("Loaded from cloud.");
        restoring = false;
      }
    } catch {}

    // Nothing was opened on purpose: bring back what was being edited when the page last closed.
    if (restoring) {
      const draft = loadDraft();
      if (draft) {
        setRecord({ ...DEFAULT_RECORD, ...draft.record });
        setWatermark({ ...DEFAULT_WATERMARK, ...draft.watermark });
        setCloudDocId(draft.cloudDocId);
        setCloudFolderId(draft.cloudFolderId);
        showToast("Restored your unsaved work from this device.");
      }
    }
    setDraftArmed(true);
    // showToast is a stable callback, so this still runs once, on mount.
  }, [showToast]);

  // Copy the open record to this device a moment after the last change, so closing the tab never loses it.
  const draftFailedRef = useRef(false);
  useEffect(() => {
    if (!draftArmed) return;
    const t = window.setTimeout(() => {
      draftFailedRef.current = !saveDraft({ record, watermark, cloudDocId, cloudFolderId });
    }, 800);
    return () => window.clearTimeout(t);
  }, [draftArmed, record, watermark, cloudDocId, cloudFolderId]);

  // Only when the device refused the copy (storage full) does leaving risk the work: then ask first.
  useEffect(() => {
    const onLeave = (e: BeforeUnloadEvent) => {
      if (draftFailedRef.current && hasContent(recordRef.current)) {
        e.preventDefault();
        e.returnValue = "";
      }
    };
    window.addEventListener("beforeunload", onLeave);
    return () => window.removeEventListener("beforeunload", onLeave);
  }, []);

  // Settings as of the latest render, for effects that must not re-run when they change.
  const settingsRef = useRef(settings);
  settingsRef.current = settings;

  /**
   * Carries changed defaults into the record and watermark that are open right
   * now, but only where they still equal the old default: never clobbers
   * something the user already typed or dragged.
   */
  const carryDefaults = useCallback((prevSettings: AppSettings, next: AppSettings) => {
    setRecord((prev) => ({
      ...prev,
      rrn: prev.rrn.trim() ? prev.rrn : next.rrn,
      headerLayout:
        JSON.stringify(prev.headerLayout) === JSON.stringify(prevSettings.headerLayout)
          ? next.headerLayout
          : prev.headerLayout,
      pageBorder:
        JSON.stringify(prev.pageBorder ?? DEFAULT_PAGE_BORDER) === JSON.stringify(prevSettings.pageBorder)
          ? next.pageBorder
          : prev.pageBorder,
    }));
    // The college heading block hugs the page border, so a new default border moves it too.
    if (JSON.stringify(next.pageBorder) !== JSON.stringify(prevSettings.pageBorder)) {
      setRecord((prev) =>
        prev.format === "college" && JSON.stringify(prev.pageBorder ?? DEFAULT_PAGE_BORDER) === JSON.stringify(next.pageBorder)
          ? { ...prev, headerLayout: { ...prev.headerLayout, ...collegeGeometry(next.pageBorder) } }
          : prev
      );
    }
    setWatermark((prev) =>
      JSON.stringify(prev) === JSON.stringify(prevSettings.watermark) ? next.watermark : prev
    );
    // A changed default layout reaches the open record only if it is still on the old default layout.
    if (JSON.stringify(next.defaultLayout) !== JSON.stringify(prevSettings.defaultLayout)) {
      setRecord((prev) =>
        JSON.stringify(prev.sections ?? null) === JSON.stringify(prevSettings.defaultLayout?.sections ?? null)
          ? applyTemplate(prev, next.defaultLayout)
          : prev
      );
    }
    // A changed default format reaches the open record only if it is still on the old default.
    if (next.recordFormat !== prevSettings.recordFormat) {
      setRecord((prev) =>
        (prev.format ?? "standard") === prevSettings.recordFormat ? { ...prev, ...formatPatch(next.recordFormat, prev.headerLayout, prev.pageBorder) } : prev
      );
    }
  }, []);

  // Once signed in, the account's saved preferences (see lib/userProfile.ts) win over
  // whatever this browser's localStorage has, so they follow the user across devices.
  // A brand-new account has none yet, so this browser's settings are uploaded instead.
  useEffect(() => {
    if (!authUser) return;
    let cancelled = false;
    getUserSettings(authUser.uid)
      .then((cloud) => {
        if (cancelled) return;
        const local = settingsRef.current;
        const next = cloud?.kind === "full" ? normalizeSettings(cloud.settings) : normalizeSettings({ ...local, ...cloud?.settings });
        if (cloud?.kind !== "full") saveUserSettings(authUser.uid, next).catch(() => {});
        if (JSON.stringify(next) === JSON.stringify(local)) return;
        setSettings(next);
        saveSettings(next);
        carryDefaults(local, next);
      })
      .catch((err) => console.error("Failed to load saved settings:", err));
    return () => {
      cancelled = true;
    };
  }, [authUser, carryDefaults]);

  function handleSaveSettings(next: AppSettings) {
    const prevSettings = settings;
    setSettings(next);
    saveSettings(next);
    carryDefaults(prevSettings, next);

    if (authUser) {
      saveUserSettings(authUser.uid, next).catch((err) => {
        console.error("Saving settings to the cloud failed:", err);
        showToast("Settings saved on this device, but couldn't sync to your account.");
      });
      showToast("Settings saved.");
    } else {
      showToast("Settings saved on this device. Sign in to keep them with your account.");
    }
    track("save_settings");
  }

  function handleLoadFromDashboard(payload: RlabPayload, docId: string, folderId: string | null) {
    setCloudDocId(docId);
    setCloudFolderId(folderId);
    setRecord({ ...DEFAULT_RECORD, ...payload.record });
    if (payload.watermark) {
      setWatermark({ ...DEFAULT_WATERMARK, ...payload.watermark });
    }
    showToast("Loaded from cloud.");
  }

  const handleFieldChange = useCallback(
    <K extends keyof RecordState>(field: K, value: RecordState[K]) => {
      setRecord((prev) => ({ ...prev, [field]: value }));
    },
    []
  );

  const handleImageUpload = useCallback((files: FileList, section?: string) => {
    Array.from(files).forEach((file) => {
      if (!file.type.startsWith("image/")) return;
      const reader = new FileReader();
      reader.onload = (e) => {
        const src = e.target?.result;
        if (typeof src !== "string") return;
        const image: OutputImage = { id: Date.now() + Math.random(), src, name: file.name, ...(section ? { section } : {}) };
        setRecord((prev) => ({ ...prev, output_images: [...prev.output_images, image] }));
      };
      reader.readAsDataURL(file);
    });
  }, []);

  const handleUpdateOutputImage = useCallback((id: number, src: string, terminal: TerminalImageOptions) => {
    setRecord((prev) => ({
      ...prev,
      output_images: prev.output_images.map((img) => (img.id === id ? { ...img, src, terminal } : img)),
    }));
  }, []);

  const handleAddOutputImage = useCallback((src: string, name: string, clearText: boolean, terminal: TerminalImageOptions, section?: string) => {
    const image: OutputImage = { id: Date.now() + Math.random(), src, name, terminal, ...(section ? { section } : {}) };
    setRecord((prev) => ({
      ...prev,
      output: clearText && !section ? "" : prev.output,
      section_values: clearText && section ? { ...(prev.section_values ?? {}), [section]: "" } : prev.section_values,
      output_images: [...prev.output_images, image],
    }));
  }, []);

  const handleRemoveImage = useCallback((id: number) => {
    setRecord((prev) => ({ ...prev, output_images: prev.output_images.filter((img) => img.id !== id) }));
  }, []);

  function handleSaveWork() {
    const payload = { version: 1, record, watermark };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });

    const title = record.title.trim();
    let filename = "record-lab";
    if (title) {
      filename += "-" + title.replace(/[<>:"/\\|?*]+/g, "").replace(/\s+/g, "-").toLowerCase();
    }
    filename += ".rlab.json";

    downloadBlob(blob, filename);
    track("save_work_local");
  }

  function handleLoadWork(file: File) {
    const reader = new FileReader();
    reader.onload = (e) => {
      try {
        const text = e.target?.result;
        if (typeof text !== "string") throw new Error("Unable to read file.");
        const data = JSON.parse(text);
        const loadedRecord = data && typeof data === "object" && data.record ? data.record : data;
        if (!loadedRecord || typeof loadedRecord !== "object" || typeof loadedRecord.title !== "string") {
          throw new Error("This doesn't look like a Record Lab work file.");
        }
        setRecord({ ...DEFAULT_RECORD, ...loadedRecord });
        setCloudDocId(null);
        setCloudFolderId(null);
        if (data.watermark && typeof data.watermark === "object") {
          setWatermark({ ...DEFAULT_WATERMARK, ...data.watermark });
        }
        track("load_work_local");
      } catch (error) {
        console.error("Load work failed:", error);
        alert("Unable to load this file. Please choose a valid Record Lab work file.");
      }
    };
    reader.readAsText(file);
  }

  /** Publishes a snapshot and hands the person a link: native share sheet when there is one, else clipboard. */
  async function handleShare() {
    if (isSharing) return;
    setIsSharing(true);
    try {
      const title = record.title.trim() || "Lab record";
      const url = await createShareLink({ version: 1, record, watermark }, title);
      let via = "copied";
      if (typeof navigator.share === "function") {
        try {
          await navigator.share({ title, url });
          via = "shared";
        } catch (err) {
          if ((err as { name?: string })?.name === "AbortError") return;
        }
      }
      if (via === "copied") {
        await navigator.clipboard.writeText(url);
        showToast("Link copied. Anyone with it can open an editable copy.");
      }
      track("share_record", { kind: "link", via });
    } catch (error) {
      console.error("Share failed:", error);
      const msg = error instanceof Error ? error.message : "";
      showToast(msg.startsWith("Sign in") ? msg : "Unable to create the share link.");
    } finally {
      setIsSharing(false);
    }
  }

  /** Picking a subject also switches the record to that subject's layout. */
  function handleFolderChange(id: string | null) {
    setCloudFolderId(id);
    const folder = id ? folders?.find((f) => f.id === id) : undefined;
    if (!folder) return;
    const layout = effectiveLayout(folder, settingsRef.current.defaultLayout);
    setRecord((prev) => applyTemplate(prev, layout));
    if (folder.layoutMode === "custom") showToast(`Using the ${folder.name} layout.`);
  }

  /** Runs every program of a Code + output section and fills each pair: output text becomes a terminal screenshot under its own program. */
  const [generating, setGenerating] = useState<{ id: string; done: number; total: number } | null>(null);
  async function handleGenerateAll(sectionId: string) {
    const def = record.sections?.find((s) => s.id === sectionId);
    if (!def || def.kind !== "codeoutput" || generating) return;
    const count = pairCount(def);
    const pairs = Array.from({ length: count }, (_, i) => pairIds(sectionId, i)).map((ids) => ({ ids, code: record.section_values?.[ids.code] ?? "" }));
    const todo = pairs.filter((p) => p.code.trim());
    if (!todo.length) return showToast("Add a program first.");
    let consent = false;
    let remoteUrl = DEFAULT_REMOTE_URL;
    try {
      consent = localStorage.getItem(CONSENT_KEY) === "1";
      remoteUrl = localStorage.getItem(REMOTE_KEY) || DEFAULT_REMOTE_URL;
    } catch {}
    if (todo.some((p) => languageInfo(detectLanguage(p.code)).where === "remote") && !consent) {
      return showToast("C, C++ and Java run on an online runner. Use Run the code once to allow it, then try again.");
    }
    track("run_all_programs", { count: todo.length });
    setGenerating({ id: sectionId, done: 0, total: todo.length });
    const identity = loadIdentity();
    const outputs = new Map<string, string>();
    const made = new Map<string, OutputImage[]>();
    let firstRun: OutputRun | null = null;
    let failed = 0;
    for (const p of todo) {
      const language = detectLanguage(p.code);
      try {
        const r = await runCode({ language, code: p.code, stdin: record.program_input ?? "", remoteUrl });
        const text = (r.ok ? r.stdout : [r.stdout, r.stderr].filter((t) => t.trim()).join("\n")).replace(/\s+$/, "");
        if (!r.ok) failed += 1;
        const terminal: TerminalImageOptions = {
          ...identity,
          platform: "macos",
          symbol: "%",
          commands: suggestCommands(language, p.code),
          output: text,
          theme: "dark",
          windowBar: false,
          endPrompt: true,
        };
        const list: OutputImage[] = [];
        if (text || !r.images.length) {
          const src = renderTerminalImage(terminal);
          if (src) list.push({ id: Date.now() + Math.random(), src, name: "terminal-output.png", terminal, section: p.ids.out });
        }
        for (const img of r.images) list.push({ id: Date.now() + Math.random(), src: img.dataUrl, name: img.name, captured: true, section: p.ids.out });
        outputs.set(p.ids.out, text);
        made.set(p.ids.out, list);
        if (!firstRun && p.ids.code === sectionId) firstRun = { language: r.language, engine: r.engine, ranAt: Date.now(), codeHash: hashCode(p.code), ok: r.ok };
      } catch (err) {
        failed += 1;
        showToast(err instanceof Error ? err.message : "A program could not be run.");
      }
      setGenerating((g) => (g ? { ...g, done: g.done + 1 } : g));
    }
    setRecord((prev) => ({
      ...prev,
      // Text lives in the screenshot now; earlier terminal screenshots of these outputs are replaced, uploads stay.
      section_values: { ...(prev.section_values ?? {}), ...Object.fromEntries([...made].map(([out]) => [out, ""])) },
      output_images: [...prev.output_images.filter((img) => !(img.terminal && img.section && made.has(img.section))), ...[...made.values()].flat()],
      ...(firstRun ? { output_run: firstRun } : {}),
    }));
    setGenerating(null);
    showToast(failed ? `Output made for ${made.size} of ${todo.length} programs. ${failed} had errors.` : `Output screenshots made for ${made.size} program${made.size === 1 ? "" : "s"}.`);
  }

  /** Puts what a real run produced into the OUTPUT section and marks it as verified. */
  function handleUseRun(result: RunResult, code: string, opts: { replace: boolean; text: boolean; images: boolean }) {
    track("run_code_used", { language: result.language, engine: result.engine });
    setRecord((prev) => {
      const target = outputTarget(prev);
      if (!target) return prev;
      const text = opts.text ? result.stdout.replace(/\s+$/, "") : null;
      const newImages: OutputImage[] = opts.images
        ? result.images.map((img, i) => ({ id: Date.now() + i + Math.random(), src: img.dataUrl, name: img.name, captured: true }))
        : [];
      const run = { language: result.language, engine: result.engine, ranAt: Date.now(), codeHash: hashCode(code), ok: result.ok };
      const merge = (old: string) => (text === null ? old : opts.replace || !old.trim() ? text : `${old.replace(/\s+$/, "")}\n${text}`);
      const images = opts.replace ? newImages : [...prev.output_images, ...newImages];
      if (target.kind === "legacy") return { ...prev, output: merge(prev.output), output_images: opts.images || opts.replace ? images : prev.output_images, output_run: run };
      return {
        ...prev,
        section_values: { ...(prev.section_values ?? {}), [target.id]: merge(prev.section_values?.[target.id] ?? "") },
        output_images: opts.images || opts.replace ? images : prev.output_images,
        output_run: run,
      };
    });
    showToast("Output captured from the real run.");
  }

  /** A clean record seeded from the saved defaults, like a first visit. Confirms first when edits would be lost. */
  function handleNewRecord() {
    const s = settingsRef.current;
    const fresh: RecordState = applyTemplate(
      {
        ...DEFAULT_RECORD,
        rrn: s.rrn,
        headerLayout: s.headerLayout,
        pageBorder: s.pageBorder,
        ...(s.recordFormat !== "standard" ? formatPatch(s.recordFormat, s.headerLayout, s.pageBorder) : {}),
      },
      s.defaultLayout
    );
    const dirty = JSON.stringify(record) !== JSON.stringify(fresh);
    if (dirty && !window.confirm("Start a new record? Changes you haven't saved to the cloud or downloaded will be lost.")) return;
    clearDraft();
    setRecord(fresh);
    setWatermark({ ...DEFAULT_WATERMARK, ...s.watermark });
    setCloudDocId(null);
    setCloudFolderId(null);
    setDashboardOpen(false);
    setMobilePanel("inputs");
    setEditorKey((k) => k + 1);
    showToast("New record started.");
    track("new_record");
  }

  /** Saves (or updates) the cloud copy. Returns whether it worked; `quiet` skips the success toast. */
  async function handleSaveCloud(quiet = false): Promise<boolean> {
    setIsSavingCloud(true);
    try {
      const payload = { version: 1, record, watermark };
      const title = record.title || "Untitled";
      if (cloudDocId) {
        try {
          await updateDocument(cloudDocId, payload, title, cloudFolderId);
          if (!quiet) showToast("Cloud file updated.");
          track("update_cloud");
          return true;
        } catch (error) {
          // File was deleted elsewhere: fall through and recreate it. Anything else is a real failure.
          if ((error as { code?: string })?.code !== "not-found") throw error;
        }
      }
      setCloudDocId(await saveDocument(payload, title, cloudFolderId));
      if (!quiet) showToast("Saved to cloud.");
      track("save_cloud");
      return true;
    } catch (error) {
      if (error instanceof RecordLimitError) {
        setUpgradeReason("full");
        setUpgradeOpen(true);
        return false;
      }
      console.error("Cloud save failed:", error);
      const message = error instanceof Error ? error.message : "Unable to save to the cloud. Please try again.";
      showToast(message);
      return false;
    } finally {
      setIsSavingCloud(false);
    }
  }

  // Ctrl/Cmd+S saves instead of opening the browser's "save page" dialog: to the cloud when signed in, else as a .rlab file.
  const saveShortcutRef = useRef<() => void>(() => {});
  saveShortcutRef.current = () => {
    if (authUser) {
      if (!isSavingCloud) void handleSaveCloud();
    } else {
      handleSaveWork();
      showToast("Downloaded your work file. Sign in to save to the cloud with Ctrl+S.");
    }
  };
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && !e.altKey && !e.shiftKey && e.key.toLowerCase() === "s") {
        e.preventDefault();
        saveShortcutRef.current();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  function writePrintDocument(): Document | null {
    const iframe = printFrameRef.current;
    if (!iframe) return null;
    const iframeDocument = iframe.contentDocument || iframe.contentWindow?.document;
    if (!iframeDocument) return null;

    iframeDocument.open();
    iframeDocument.write(buildPrintDocumentHTML(pages, record.rrn, watermark, settings.font, record.format, record.pageBorder, verified));
    iframeDocument.close();
    return iframeDocument;
  }

  function handlePrint() {
    writePrintDocument();
    window.setTimeout(() => {
      const iframe = printFrameRef.current;
      if (!iframe?.contentWindow) return;
      iframe.contentWindow.focus();
      iframe.contentWindow.print();
    }, 500);
    track("print_record");
  }

  /** With Drive linked, the PDF just downloaded also goes to Drive: same blob, same filename. */
  async function copyToDrive(blob: Blob, filename: string) {
    if (!authUser || !isDriveLinked(authUser.uid)) return;
    if (!hasDriveToken()) {
      showToast("PDF saved. Reconnect Google Drive in your files to copy it there.");
      return;
    }
    try {
      const subject = (folders ?? []).find((f) => f.id === cloudFolderId)?.name ?? null;
      await uploadPdfToDrive(blob, filename, subject);
      showToast("PDF saved, and copied to Google Drive.");
    } catch (error) {
      console.error("Drive copy failed:", error);
      showToast("PDF saved, but the Google Drive copy failed.");
    }
  }

  async function handleSaveCanvasPdf() {
    setIsSavingPdf(true);
    try {
      // Lazily imported: canvas2pdf pulls in a ~1.8MB bundled PDFKit build
      // (standard-font metrics included), so it shouldn't weigh down the
      // initial page load for users who never pick this engine.
      const { buildCanvasPdf } = await import("@/lib/buildCanvasPdf");
      const blob = await buildCanvasPdf(record, watermark, settings.font);
      const filename = buildFilename(record, "pdf");
      downloadBlob(blob, filename);
      track("export_pdf", { engine: "canvas2pdf" });
      await copyToDrive(blob, filename);
    } catch (error) {
      console.error("Canvas PDF generation failed:", error);
      alert("Unable to generate the PDF.");
    } finally {
      setIsSavingPdf(false);
    }
  }

  async function handleSaveHtml2Pdf() {
    setIsSavingPdf(true);
    try {
      const iframeDocument = writePrintDocument();
      await new Promise((resolve) => window.setTimeout(resolve, 500));

      const pdfContent = iframeDocument?.querySelector(".print-document") as HTMLElement | null;
      if (!pdfContent) {
        throw new Error("PDF content not found.");
      }

      const filename = buildFilename(record, "pdf");

      if (!window.html2pdf) {
        throw new Error("PDF engine failed to load.");
      }

      const blob = await window
        .html2pdf()
        .set({
          margin: 0,
          filename,
          image: { type: "jpeg", quality: 0.98 },
          html2canvas: {
            scale: 2,
            useCORS: true,
            backgroundColor: "#ffffff",
            logging: false,
          },
          jsPDF: {
            unit: "mm",
            format: "a4",
            orientation: "portrait",
            compress: true,
          },
          // "legacy" mode adds its own heuristic page breaks on top of the
          // explicit ones from .a4-page{page-break-after:always}, which we
          // already set precisely to match the pagination engine's output.
          // Combining both caused content to shift off page 1 and a blank
          // trailing page to appear — "css" alone respects our breaks as-is.
          pagebreak: { mode: ["css"] },
        })
        .from(pdfContent)
        .toPdf()
        .get("pdf")
        .then((pdf) => {
          // html2pdf slices one tall canvas into pages, so a fraction of a pixel of rounding over
          // N x 297mm spills a blank page after the last real one. Drop anything beyond the
          // A4 pages we actually rendered.
          const realPages = pdfContent.querySelectorAll(".a4-page").length;
          while (realPages > 0 && pdf.internal.getNumberOfPages() > realPages) {
            pdf.deletePage(pdf.internal.getNumberOfPages());
          }
        })
        .outputPdf("blob");
      downloadBlob(blob, filename);
      track("export_pdf", { engine: "html2pdf" });
      await copyToDrive(blob, filename);
    } catch (error) {
      console.error("PDF generation failed:", error);
      alert("Unable to generate the PDF.");
    } finally {
      setIsSavingPdf(false);
    }
  }

  async function handleSaveDocx() {
    setIsSavingPdf(true);
    try {
      const blob = await buildRecordDocx(record, watermark, settings.font, verified);
      downloadBlob(blob, buildFilename(record, "docx"));
      track("export_docx");
    } catch (error) {
      console.error("DOCX generation failed:", error);
      alert("Unable to generate the DOCX file.");
    } finally {
      setIsSavingPdf(false);
    }
  }

  /** Downloading always saves the record to the cloud first, so the file and the cloud copy never drift apart. */
  async function handleSave() {
    if (!authUser) {
      setSaveAfterAuth(true);
      setAuthOpen(true);
      showToast("Sign in to download your copy. It is saved to your cloud files too.");
      return;
    }
    setIsSavingPdf(true);
    const saved = await handleSaveCloud(true);
    setIsSavingPdf(false);
    if (!saved) {
      showToast("Not downloaded: the record could not be saved to the cloud first.");
      return;
    }
    if (downloadFormat === "docx") {
      handleSaveDocx();
    } else if (pdfEngine === "canvas2pdf") {
      handleSaveCanvasPdf();
    } else {
      handleSaveHtml2Pdf();
    }
  }

  useEffect(() => {
    if (saveAfterAuth && authUser) {
      setSaveAfterAuth(false);
      handleSave();
    }
    // handleSave closes over current render state; only the sign-in transition should fire it.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [authUser, saveAfterAuth]);

  const aiContext: AiContext = {
    department: settings.department,
    layout: isCustomLayout(record)
      ? (record.sections ?? []).flatMap((s) =>
          s.kind === "codeoutput"
            ? Array.from({ length: pairCount(s) }, (_, i) => {
                const ids = pairIds(s.id, i);
                const t = pairTitles(s.title, pairCount(s), i);
                return [
                  { id: ids.code, title: t.code, kind: "code" as const },
                  { id: ids.out, title: t.out, kind: "output" as const },
                ];
              }).flat()
            : [{ id: s.id, title: s.title, kind: s.kind }]
        )
      : null,
    resultTitle: record.result_title ?? "Result",
  };

  function handleAiImport(parsed: ParsedLabRecord, experimentTitle: string, runAfter?: boolean) {
    track("ai_assist_used");
    if (runAfter && !parsed.custom) {
      setRunAuto(true);
      setRunOpen(true);
    }
    setRecord((prev) => {
      const newTitle = experimentTitle.trim() || prev.title.trim();
      if (parsed.custom && isCustomLayout(prev)) {
        // Custom layout: fill each section by id; sections not in the answer (blank-line ones) are left alone.
        const { result, ...bySection } = parsed.custom;
        // Prose sections get the hidden AI mark; code and output sections are left exactly as written.
        const kindOf = (id: string) => prev.sections?.find((s) => s.id === id)?.kind;
        const mark = (id: string, v: string) => (kindOf(id) === "text" ? stampAiText(v) : v);
        return {
          ...prev,
          title: newTitle ? newTitle.toUpperCase() : prev.title,
          section_values: { ...(prev.section_values ?? {}), ...Object.fromEntries(Object.entries(bySection).map(([k, v]) => [k, mark(k, (v || "").trim())])) },
          result: stampAiText((result || "").trim()),
          output_images: [],
          ai_generated: { at: Date.now(), fields: [...Object.keys(bySection), "result"] },
        };
      }
      return {
        ...prev,
        title: newTitle ? newTitle.toUpperCase() : prev.title,
        aim: stampAiText((parsed.aim || "").trim()),
        algorithm: stampAiText((parsed.algorithm || "").trim()),
        source_code: (parsed.sourceCode || "").trim(),
        output: (parsed.output || "").trim(),
        review_questions: stampAiText((parsed.viva || "").trim()),
        review_questions_enabled: true,
        result: stampAiText((parsed.result || "").trim()),
        output_images: [],
        program_input: (parsed.input || "").replace(/\s+$/, ""),
        ai_generated: { at: Date.now(), fields: ["aim", "algorithm", "source_code", "output", "review_questions", "result"] },
      };
    });
  }

  return (
    <>
      <div className="app-layout app-canvas flex h-full w-full gap-3.5 md:gap-4 p-3.5 md:p-4 overflow-hidden">
        <MobileModeBar activePanel={mobilePanel} onSelect={setMobilePanel} />
        <RecordEditorPanel
          key={`editor-${editorKey}`}
          record={record}
          watermark={watermark}
          onFieldChange={handleFieldChange}
          onWatermarkChange={setWatermark}
          onImageUpload={handleImageUpload}
          onRemoveImage={handleRemoveImage}
          onAddOutputImage={handleAddOutputImage}
          onGenerateAll={handleGenerateAll}
          generating={generating}
          signedIn={Boolean(authUser)}
          folders={folders ?? []}
          folderId={cloudFolderId}
          onFolderChange={handleFolderChange}
          onCreateFolder={async (name) => {
            if (!authUser) return null;
            try {
              return (await createFolder(authUser.uid, name)).id;
            } catch (error) {
              showToast(error instanceof Error ? error.message : "Unable to create the subject.");
              return null;
            }
          }}
          onUpdateOutputImage={handleUpdateOutputImage}
          onShare={handleShare}
          onFormatChange={(format) => setRecord((prev) => ({ ...prev, ...formatPatch(format, prev.headerLayout, prev.pageBorder) }))}
          onOpenAiModal={() => setAiModalOpen(true)}
          onSaveWork={handleSaveWork}
          onLoadWork={handleLoadWork}
          onSaveCloud={() => void handleSaveCloud()}
          onNewRecord={handleNewRecord}
          onRunCode={() => {
            setRunAuto(false);
            setRunOpen(true);
          }}
          onOpenDashboard={() => setDashboardOpen(true)}
          onOpenSettings={() => setSettingsOpen(true)}
          isSavingCloud={isSavingCloud}
          pageCount={pages.length}
          visible={mobilePanel === "inputs"}
        />

        <PreviewPanel
          key={`preview-${editorKey}`}
          onShare={handleShare}
          isSharing={isSharing}
          verified={verified}
          record={record}
          pages={pages}
          rrn={record.rrn}
          watermark={watermark}
          onFieldChange={handleFieldChange}
          onSave={handleSave}
          onToast={showToast}
          docFont={settings.font}
          isSaving={isSavingPdf}
          downloadFormat={downloadFormat}
          onDownloadFormatChange={setDownloadFormat}
          pdfEngine={pdfEngine}
          onPdfEngineChange={setPdfEngine}
          visible={mobilePanel === "preview"}
        />
      </div>

      <iframe
        ref={printFrameRef}
        title="Print Frame"
        style={{
          position: "fixed",
          width: 0,
          height: 0,
          border: 0,
          opacity: 0,
          pointerEvents: "none",
          left: "-10000px",
          top: "-10000px",
        }}
      />

      <AiAssistantModal
        open={aiModalOpen}
        onClose={() => setAiModalOpen(false)}
        onImport={handleAiImport}
        context={aiContext}
        start={settings.aiStart}
      />

      <DashboardModal
        open={dashboardOpen}
        onClose={() => setDashboardOpen(false)}
        onLoad={handleLoadFromDashboard}
        onNewRecord={handleNewRecord}
        onToast={showToast}
      />

      <AuthModal
        open={authOpen}
        onClose={() => setAuthOpen(false)}
        onToast={showToast}
      />

      <UpgradeModal open={upgradeOpen} reason={upgradeReason} onClose={() => setUpgradeOpen(false)} onToast={showToast} />

      <RunCodeModal
        open={runOpen}
        onClose={() => setRunOpen(false)}
        record={record}
        autoRun={runAuto}
        onUse={handleUseRun}
        onInputChange={(v) => setRecord((prev) => ({ ...prev, program_input: v }))}
      />

      <SettingsModal
        open={settingsOpen}
        settings={settings}
        onClose={() => setSettingsOpen(false)}
        onSave={handleSaveSettings}
        onToast={showToast}
      />

      <Onboarding activePanel={mobilePanel} onRequestPanel={setMobilePanel} />

      <ToastViewport toast={toast} />
    </>
  );
}

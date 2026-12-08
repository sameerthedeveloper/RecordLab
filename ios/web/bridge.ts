// Entry for the iOS app's web bridge: the web app's own record logic, bundled into
// ios/RecordLab/Resources/bridge.js (see ios/web/build.sh) and run in a hidden WKWebView,
// so pages, PDFs, DOCX files, AI prompts and code runs come out exactly as on the web.
import { paginateRecord } from "../../lib/paginate";
import { buildPrintDocumentHTML } from "../../lib/buildPrintHtml";
import { PRINT_CSS } from "../../lib/printCss";
import * as ai from "../../lib/aiAssistant";
import { stampAiText } from "../../lib/aiMark";
import * as sections from "../../lib/sections";
import * as types from "../../lib/types";
import * as recordFormat from "../../lib/recordFormat";
import { renderTerminalImage, PLATFORMS } from "../../lib/terminalImage";
import { buildRecordDocx } from "../../lib/buildDocx";
import { runCode, javaMainClass } from "../../lib/runner";
import { LANGUAGES, detectLanguage, languageFromText, languageInfo, type RunLanguage } from "../../lib/runner/languages";
import { hashCode, runnableSource, outputTarget, outputStatus } from "../../lib/runner/source";
import { DEFAULT_REMOTE_URL } from "../../lib/runner";
import type { RunResult } from "../../lib/runner";
import type { TerminalImageOptions } from "../../lib/terminalImage";

declare global {
  interface Window {
    RL: unknown;
  }
}

/** A full record with every default filled in, as the web editor holds it. */
function normalize(record: Partial<types.RecordState>): types.RecordState {
  return { ...types.DEFAULT_RECORD, ...record } as types.RecordState;
}

/** The record's print document: the same HTML the web prints and turns into a PDF. */
function printDocument(record: Partial<types.RecordState>, watermark: types.WatermarkOptions, font: string): { html: string; pages: number } {
  const r = normalize(record);
  ensureCss();
  const pages = paginateRecord(r);
  const html = buildPrintDocumentHTML(pages, r.rrn, { ...types.DEFAULT_WATERMARK, ...watermark }, font, r.format, r.pageBorder);
  return { html, pages: pages.length };
}

/** paginate measures a hidden .a4-page in this document, so the page rules must be here too. */
function ensureCss() {
  if (document.getElementById("rl-print-css")) return;
  const style = document.createElement("style");
  style.id = "rl-print-css";
  style.textContent = PRINT_CSS;
  document.head.appendChild(style);
}

async function docxBase64(record: Partial<types.RecordState>, watermark: types.WatermarkOptions, font: string): Promise<string> {
  const blob = await buildRecordDocx(normalize(record), { ...types.DEFAULT_WATERMARK, ...watermark }, font);
  const buf = new Uint8Array(await blob.arrayBuffer());
  let s = "";
  for (let i = 0; i < buf.length; i += 0x8000) s += String.fromCharCode(...buf.subarray(i, i + 0x8000));
  return btoa(s);
}

/** components/TerminalImageModal suggestCommands: what a student would type to build and run the program. */
function suggestCommands(language: RunLanguage, code: string): string {
  switch (language) {
    case "python": return "python3 main.py";
    case "javascript": return "node main.js";
    case "c": return "gcc main.c -o main\n./main";
    case "cpp": return "g++ main.cpp -o main\n./main";
    case "java": { const name = javaMainClass(code) ?? "Main"; return `javac ${name}.java\njava ${name}`; }
    default: return "";
  }
}

/** app/editor/page.tsx handleUseRun: puts what a real run produced into the OUTPUT section. */
function useRun(record: types.RecordState, result: RunResult, code: string, opts: { replace: boolean; text: boolean; images: boolean }): types.RecordState {
  const prev = normalize(record);
  const target = outputTarget(prev);
  if (!target) return prev;
  const text = opts.text ? result.stdout.replace(/\s+$/, "") : null;
  const newImages: types.OutputImage[] = opts.images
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
}

type Identity = Pick<TerminalImageOptions, "user" | "host" | "dir">;

/** app/editor/page.tsx handleGenerateAll: runs every program of a code + output section and makes a terminal screenshot of each. */
async function generateAll(record: types.RecordState, sectionId: string, remoteUrl: string, identity: Identity) {
  const prev = normalize(record);
  const def = prev.sections?.find((s) => s.id === sectionId);
  if (!def || def.kind !== "codeoutput") return { record: prev, made: 0, failed: 0, total: 0, errors: [] as string[] };
  const count = sections.pairCount(def);
  const todo = Array.from({ length: count }, (_, i) => sections.pairIds(sectionId, i))
    .map((ids) => ({ ids, code: prev.section_values?.[ids.code] ?? "" }))
    .filter((p) => p.code.trim());
  const made = new Map<string, types.OutputImage[]>();
  const errors: string[] = [];
  let firstRun: types.OutputRun | null = null;
  let failed = 0;
  for (const p of todo) {
    const language = detectLanguage(p.code);
    try {
      const r = await runCode({ language, code: p.code, stdin: prev.program_input ?? "", remoteUrl });
      const text = (r.ok ? r.stdout : [r.stdout, r.stderr].filter((t) => t.trim()).join("\n")).replace(/\s+$/, "");
      if (!r.ok) failed += 1;
      const terminal: TerminalImageOptions = { ...identity, platform: "macos", symbol: "%", commands: suggestCommands(language, p.code), output: text, theme: "dark", windowBar: false, endPrompt: true };
      const list: types.OutputImage[] = [];
      if (text || !r.images.length) {
        const src = renderTerminalImage(terminal);
        if (src) list.push({ id: Date.now() + Math.random(), src, name: "terminal-output.png", terminal, section: p.ids.out });
      }
      for (const img of r.images) list.push({ id: Date.now() + Math.random(), src: img.dataUrl, name: img.name, captured: true, section: p.ids.out });
      made.set(p.ids.out, list);
      if (!firstRun && p.ids.code === sectionId) firstRun = { language: r.language, engine: r.engine, ranAt: Date.now(), codeHash: hashCode(p.code), ok: r.ok };
    } catch (err) {
      failed += 1;
      errors.push(err instanceof Error ? err.message : "A program could not be run.");
    }
  }
  const next: types.RecordState = {
    ...prev,
    section_values: { ...(prev.section_values ?? {}), ...Object.fromEntries([...made].map(([out]) => [out, ""])) },
    output_images: [...prev.output_images.filter((img) => !(img.terminal && img.section && made.has(img.section))), ...[...made.values()].flat()],
    ...(firstRun ? { output_run: firstRun } : {}),
  };
  return { record: next, made: made.size, failed, total: todo.length, errors };
}

/** Runs one program; Python and JavaScript load the site's runner workers, C / C++ / Java go to the Judge0 runner. */
async function run(language: RunLanguage | "auto", code: string, stdin: string, remoteUrl: string): Promise<RunResult> {
  const lang = language === "auto" ? detectLanguage(code) : language;
  return runCode({ language: lang, code, stdin, remoteUrl: remoteUrl || DEFAULT_REMOTE_URL });
}

window.RL = {
  suggestCommands, useRun, generateAll, run, hashCode, runnableSource, outputTarget, outputStatus, languageInfo, DEFAULT_REMOTE_URL,
  normalize, printDocument, docxBase64,
  ai, stampAiText, sections, types, recordFormat,
  renderTerminalImage, PLATFORMS,
  runCode, javaMainClass, LANGUAGES, detectLanguage, languageFromText,
};

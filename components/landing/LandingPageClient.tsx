"use client";

import { FAQS as faqs } from "@/lib/landingContent";
import Image from "next/image";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { gsap } from "gsap";
import { useInstallPrompt } from "@/lib/useInstallPrompt";
import { ContainerScroll } from "@/components/ui/container-scroll-animation";
import { ScrollTrigger } from "gsap/ScrollTrigger";
import {
  ArrowRight,
  BadgeCheck,
  Check,
  ChevronDown,
  Cloud,
  Download,
  ExternalLink,
  FileDown,
  Folder,
  FolderOpen,
  GraduationCap,
  Globe,
  Layers,
  LayoutTemplate,
  Mail,
  Play,
  Share2,
  ShieldCheck,
  Frame,
  Rows3,
  Ruler,
  Save,
  Sparkles,
  Stamp,
  TerminalSquare,
  UserCheck,
} from "lucide-react";
import { FACULTY_WIRED } from "@/lib/facultyFlag";
import { AppStoreBadge } from "./AppStoreBadge";
import { PricingSection } from "./PricingSection";

const index = [
  {
    icon: GraduationCap,
    title: "A layout for every department",
    body: "Programming, Physics, Chemistry, Electronics, Mechanical, Civil, or your own. Each subject keeps its own list of sections: apparatus, theory, observations, calculations, anything.",
  },
  {
    icon: Play,
    title: "Run the code, keep the real output",
    body: "Run Python or JavaScript right in the browser, and C, C++ or Java on a runner. The console output and any graph go into the record, marked as verified.",
  },
  {
    icon: Sparkles,
    title: "AI drafts it for your department",
    body: "Say which department you study. The prompt is written for it, lists your own sections, and brings back the program's input too.",
  },
  {
    icon: Ruler,
    title: "True-to-scale A4 layout",
    body: "Every section is measured against real A4 dimensions, so the preview on screen is the page you hand in. Zoom, fit and page-by-page controls included.",
  },
  {
    icon: LayoutTemplate,
    title: "Standard or college sheet",
    body: "Switch to the college format: the heading block runs edge to edge, with the EX / DATE column and the title, like a printed lab sheet.",
  },
  {
    icon: Frame,
    title: "Page border and heading table",
    body: "Style, thickness, colour, distance and rounded corners for the page border. Word-style lines for the heading table, and move the title or the whole table where you want it.",
  },
  {
    icon: TerminalSquare,
    title: "Terminal-style output screenshots",
    body: "Turn program output into a macOS, Linux, CMD or PowerShell screenshot in one click. Edit it again any time.",
  },
  {
    icon: Stamp,
    title: "Manual calculation space",
    body: "Switch on 35 blank lines before the result for working you write by hand. It flows onto the next page if it needs to.",
  },
  {
    icon: FileDown,
    title: "PDF, Word or print",
    body: "Export a print-ready PDF (picture-perfect or selectable-text), a Word file, or send it straight to the printer. A saved record downloads as a PDF from Files.",
  },
  {
    icon: Share2,
    title: "Share a link",
    body: "Send a link anyone can open as an editable copy. Revoke it any time from Settings.",
  },
  {
    icon: Folder,
    title: "Subject folders",
    body: "Keep every record under its subject, each with its own layout. Drag files between folders, rename them, search across all of it.",
  },
  {
    icon: Cloud,
    title: "Cloud sync, any sign-in",
    body: "Sign in with email or Google. Records save to your account and pick up where you left off on any device.",
  },
  {
    icon: Save,
    title: "Install it, use it offline",
    body: "Add Record Lab to your phone's home screen. It opens on your Home screen and keeps working without a connection.",
  },
  {
    icon: Layers,
    title: "Automatic pagination",
    body: "Long code listings and multi-image outputs split across pages on their own, never mid-line or mid-image.",
  },
];

type Person = {
  name: string;
  role: string;
  bio: string;
  /** What they gave to Record Lab, in their own line each. */
  gave: string[];
  links: { label: string; href: string; icon: typeof Globe }[];
};

const lead: Person = {
  name: "Mohamed Sameer S",
  role: "Creator and lead developer",
  bio: "Frontend and full-stack developer from Chennai, building React and Next.js apps with a focus on offline-first PWAs, real-time sync and accessible interfaces.",
  gave: ["Conceived, designed and built Record Lab from the first page to the last", "Pagination, exports, the editor, the app on your phone", "Built the HTML, CSS and JavaScript output record from Imran's idea"],
  links: [
    { label: "Portfolio", href: "https://mohamedsameer.tech", icon: Globe },
    { label: "GitHub", href: "https://github.com/sameerthedeveloper", icon: ExternalLink },
    { label: "LinkedIn", href: "https://linkedin.com/in/mdsameers/", icon: ExternalLink },
  ],
};

const contributors: Person[] = [
  {
    name: "Mohammed Ridhwan S Y",
    role: "Idea contributor",
    bio: "Shaped what Record Lab became beyond a computer science tool.",
    gave: ["Manual Calculation: blank hand-written lines before the result", "Layouts for every department", "Running the code to capture real output"],
    links: [],
  },
  {
    name: "Mohammed Imran A",
    role: "Idea contributor",
    bio: "Suggested taking Record Lab beyond code listings to web work. Reach out on LinkedIn or by email.",
    gave: ["The idea of records for HTML, CSS and JavaScript work, with the page itself as the output"],
    links: [
      { label: "Portfolio", href: "https://portfolio1-wheat-two.vercel.app", icon: Globe },
      { label: "Email", href: "mailto:mohammed2007imran@gmail.com", icon: Mail },
      {
        label: "LinkedIn",
        href: "https://www.linkedin.com/in/mohamed-imran-a-b18aaa375?utm_source=share_via&utm_content=profile&utm_medium=member_android",
        icon: ExternalLink,
      },
    ],
  },
];

/** Two-letter monogram for a name: "Mohamed Sameer S" -> "MS". */
const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter((w) => w.length > 1)
    .slice(0, 2)
    .map((w) => w[0])
    .join("")
    .toUpperCase();

function Monogram({ name, size }: { name: string; size: "lg" | "md" }) {
  return (
    <span
      aria-hidden
      className={`flex shrink-0 items-center justify-center rounded-full border border-ink/15 bg-gradient-to-br from-white to-accent-soft/60 font-serif font-bold text-ink shadow-[0_6px_16px_-8px_rgba(28,43,51,0.35)] ${
        size === "lg" ? "h-20 w-20 text-3xl" : "h-14 w-14 text-xl"
      }`}
    >
      {initials(name)}
    </span>
  );
}

function PersonLinks({ links }: { links: Person["links"] }) {
  if (links.length === 0) return null;
  return (
    <ul className="mt-5 flex flex-wrap items-center gap-x-5 gap-y-2">
      {links.map(({ label, href, icon: Icon }) => (
        <li key={label}>
          <a
            href={href}
            target={href.startsWith("mailto:") ? undefined : "_blank"}
            rel={href.startsWith("mailto:") ? undefined : "noopener noreferrer"}
            className="inline-flex min-h-9 items-center gap-1.5 border-b border-ink/20 pb-0.5 text-[13px] font-semibold text-ink-soft transition-colors hover:border-accent hover:text-accent-ink"
          >
            <Icon className="h-3.5 w-3.5" strokeWidth={2} />
            {label}
          </a>
        </li>
      ))}
    </ul>
  );
}

function Gave({ items }: { items: string[] }) {
  if (items.length === 0) return null;
  return (
    <ul className="mt-4 space-y-2 border-t border-line pt-4">
      {items.map((g) => (
        <li key={g} className="flex gap-2.5 text-sm leading-relaxed text-ink">
          <span aria-hidden className="mt-[0.6em] h-1.5 w-1.5 shrink-0 rotate-45 bg-accent" />
          {g}
        </li>
      ))}
    </ul>
  );
}

const steps = [
  { n: "01", t: "Pick your layout", d: "Choose your department or build your own sections once. Every record in a subject starts from it." },
  { n: "02", t: "Write it, or let AI draft it, then run it", d: "Type the sections, or generate them for your department. Run the code to capture the real output and graphs." },
  { n: "03", t: "Check the pages, then export", d: "The live preview lays out real A4 pages. Save a PDF or Word file, print it, or share a link." },
];

/** Parent brand shown in the footer. Swap the name/URL here when the branding is final. */
const BRAND = { name: "Cogniheim", url: "https://cogniheim.com" };

const TOTAL_PAGES = 8;

/* ------------------------------------------------------------------ */
/* Interactive demos                                                  */
/* ------------------------------------------------------------------ */

type TermId = "macos" | "linux" | "cmd" | "powershell";

const TERMS: Record<TermId, { label: string; bg: string; fg: string; user: string; dir: string; bar: string }> = {
  macos: { label: "macOS", bg: "#1e1e1e", fg: "#ececec", user: "#7be0a2", dir: "#6ea8fe", bar: "#2b2b2b" },
  linux: { label: "Linux", bg: "#300a24", fg: "#eeeeec", user: "#8ae234", dir: "#729fcf", bar: "#3c3b37" },
  cmd: { label: "CMD", bg: "#0c0c0c", fg: "#cccccc", user: "#cccccc", dir: "#cccccc", bar: "#1f1f1f" },
  powershell: { label: "PowerShell", bg: "#012456", fg: "#eeedf0", user: "#eeedf0", dir: "#eeedf0", bar: "#1f1f1f" },
};

function Prompt({ id }: { id: TermId }) {
  const t = TERMS[id];
  if (id === "macos")
    return (
      <>
        <span style={{ color: t.user }}>student@lab-pc</span> <span style={{ color: t.dir }}>record</span> %{" "}
      </>
    );
  if (id === "linux")
    return (
      <>
        <span style={{ color: t.user }}>student@lab-pc</span>:<span style={{ color: t.dir }}>~/record</span>${" "}
      </>
    );
  if (id === "cmd") return <>C:\Users\student\record&gt;</>;
  return <>PS C:\Users\student\record&gt; </>;
}

/** The terminal-screenshot feature, switchable between the four prompt styles it can generate. */
function TerminalDemo() {
  const [id, setId] = useState<TermId>("macos");
  const t = TERMS[id];
  return (
    <div>
      <div className="mb-3 flex flex-wrap gap-1 rounded-full bg-black/[0.05] p-1" role="tablist" aria-label="Terminal style">
        {(Object.keys(TERMS) as TermId[]).map((k) => (
          <button
            key={k}
            role="tab"
            aria-selected={id === k}
            onClick={() => setId(k)}
            className={`flex-1 rounded-full px-2 py-1.5 text-[11px] font-semibold transition-colors ${
              id === k ? "bg-accent text-white shadow-sm" : "text-ink-soft hover:bg-ink/5"
            }`}
          >
            {TERMS[k].label}
          </button>
        ))}
      </div>
      <div
        className="overflow-hidden rounded-lg font-mono text-[11px] leading-[1.7] shadow-[0_14px_30px_-14px_rgba(28,43,51,0.55)] transition-colors"
        style={{ background: t.bg, color: t.fg }}
      >
        <div className="flex items-center gap-1.5 px-3 py-2" style={{ background: t.bar }}>
          {id === "macos" ? (
            <>
              <span className="h-2 w-2 rounded-full bg-[#ff5f57]" />
              <span className="h-2 w-2 rounded-full bg-[#febc2e]" />
              <span className="h-2 w-2 rounded-full bg-[#28c840]" />
            </>
          ) : (
            <span className="text-[10px] opacity-70">
              {id === "linux" ? "student@lab-pc: ~/record" : id === "cmd" ? "Command Prompt" : "Windows PowerShell"}
            </span>
          )}
        </div>
        <div className="space-y-0.5 overflow-x-auto px-3.5 py-3 whitespace-pre">
          <div><Prompt id={id} />python gen.py</div>
          <div>Name: Sameer   Register no: 24CS118</div>
          <div>Password: Sam@8452kR!</div>
          <div>Strength: Strong</div>
          <div>
            <Prompt id={id} />
            <span className="lp-caret inline-block h-[1.05em] w-[0.55em] translate-y-[2px]" style={{ background: t.fg, opacity: 0.7 }} />
          </div>
        </div>
      </div>
    </div>
  );
}

type HeadMode = "box" | "open" | "double";

/** The heading table with its borders and the optional rule underneath. */
function HeaderDemo() {
  const [mode, setMode] = useState<HeadMode>("open");
  const line = (m: HeadMode) => (m === "box" ? "1px solid #111827" : m === "double" ? "3px double #111827" : "none");
  const edge = line(mode);
  return (
    <div>
      <div className="mb-3 grid grid-cols-3 gap-1 rounded-full bg-black/[0.05] p-1" role="tablist" aria-label="Heading style">
        {([
          ["open", "Open + rule"],
          ["box", "Box"],
          ["double", "Double"],
        ] as const).map(([k, label]) => (
          <button
            key={k}
            role="tab"
            aria-selected={mode === k}
            onClick={() => setMode(k)}
            className={`rounded-full px-2 py-1.5 text-[11px] font-semibold transition-colors ${
              mode === k ? "bg-accent text-white shadow-sm" : "text-ink-soft hover:bg-ink/5"
            }`}
          >
            {label}
          </button>
        ))}
      </div>
      <div className="rounded-lg border border-line bg-white p-4 shadow-[0_14px_30px_-14px_rgba(28,43,51,0.3)]">
        <div className="grid grid-cols-[30%_1fr] text-[11px] transition-all" style={{ border: edge }}>
          <div className="px-2.5 py-2 font-semibold" style={{ borderRight: edge }}>
            <div className="pb-1" style={{ borderBottom: mode === "open" ? "none" : mode === "double" ? "1px solid #111827" : edge }}>
              EX NO : 01
            </div>
            <div className="pt-1">DATE : 24.07.26</div>
          </div>
          <div className="flex items-center justify-center px-2 py-2 text-center text-[12px] font-bold">PASSWORD GENERATOR</div>
        </div>
        <div
          className="mt-2.5 transition-all"
          style={{ borderTop: mode === "open" ? "1px solid #9ca3af" : "1px solid transparent" }}
        />
        <p className="mt-2 font-mono text-[9px] font-semibold uppercase tracking-[0.16em] text-[#b3261e]">Aim</p>
        <div className="mt-1 space-y-1">
          <div className="h-1 rounded bg-ink/10" />
          <div className="h-1 w-4/5 rounded bg-ink/10" />
        </div>
      </div>
    </div>
  );
}

const SUBJECTS = [
  { name: "Data Structures", n: 8 },
  { name: "Python Programming", n: 12 },
  { name: "Digital Logic", n: 5 },
  { name: "Operating Systems", n: 3 },
];

/** Subject folders, drawn like the dashboard's folder cards. */
function SubjectsDemo() {
  const [active, setActive] = useState(0);
  return (
    <div>
      <div className="grid grid-cols-2 gap-2">
        {SUBJECTS.map((f, i) => (
          <button
            key={f.name}
            onClick={() => setActive(i)}
            aria-pressed={active === i}
            className={`flex items-center gap-2.5 rounded-2xl border px-3 py-2.5 text-left transition-colors ${
              active === i ? "border-accent bg-accent-soft/50" : "border-line bg-paper hover:border-accent/40"
            }`}
          >
            <Folder className="h-5 w-5 shrink-0 fill-accent-soft text-accent" strokeWidth={1.75} />
            <span className="min-w-0">
              <span className="block truncate text-[12px] font-semibold text-ink">{f.name}</span>
              <span className="block text-[10px] text-ink-soft/70">{f.n} files</span>
            </span>
          </button>
        ))}
      </div>
      <ul className="mt-3 divide-y divide-line overflow-hidden rounded-lg border border-line bg-white text-[12px]">
        {["Ex 1  Stack using arrays", "Ex 2  Queue operations", "Ex 3  Binary search tree"].map((f, i) => (
          <li key={f} className="flex items-center justify-between gap-2 px-3 py-2">
            <span className="truncate font-medium text-ink">{f}</span>
            <span className="shrink-0 font-mono text-[10px] text-ink-soft/60">{i + 1}d ago</span>
          </li>
        ))}
      </ul>
      <p className="mt-2 text-[11px] text-ink-soft/70">
        in <span className="font-semibold text-ink">{SUBJECTS[active].name}</span>
      </p>
    </div>
  );
}


const LAYOUTS = [
  { id: "programming", label: "Programming", sections: ["Aim", "Algorithm", "Source code", "Output", "Review questions"], close: "Result" },
  { id: "science", label: "Physics / Chem", sections: ["Aim", "Apparatus required", "Theory", "Procedure", "Observations", "Calculations"], close: "Result" },
  { id: "electronics", label: "Electronics", sections: ["Aim", "Components required", "Circuit diagram", "Procedure", "Tabulation", "Model calculation"], close: "Result" },
  { id: "mechanical", label: "Mechanical / Civil", sections: ["Aim", "Apparatus", "Procedure", "Observation table", "Calculations", "Precautions"], close: "Conclusion" },
];

/** Department layouts: the section list changes with the department, like the real section editor. */
function DepartmentDemo() {
  const [id, setId] = useState(LAYOUTS[1].id);
  const layout = LAYOUTS.find((l) => l.id === id) ?? LAYOUTS[0];
  return (
    <div>
      <div className="mb-3 grid grid-cols-2 gap-1 rounded-2xl bg-black/[0.05] p-1" role="tablist" aria-label="Department">
        {LAYOUTS.map((l) => (
          <button
            key={l.id}
            role="tab"
            aria-selected={id === l.id}
            onClick={() => setId(l.id)}
            className={`rounded-xl px-2 py-1.5 text-[11px] font-semibold transition-colors ${
              id === l.id ? "bg-accent text-white shadow-sm" : "text-ink-soft hover:bg-ink/5"
            }`}
          >
            {l.label}
          </button>
        ))}
      </div>
      <ol className="divide-y divide-line overflow-hidden rounded-lg border border-line bg-white text-[12px] shadow-[0_14px_30px_-14px_rgba(28,43,51,0.3)]">
        {[...layout.sections, layout.close].map((t, i) => (
          <li key={t} className="flex items-center gap-2.5 px-3 py-2">
            <span className="w-5 font-mono text-[10px] font-semibold text-[#b3261e]/80">{String(i + 1).padStart(2, "0")}</span>
            <span className="font-semibold text-ink">{t.toUpperCase()}:</span>
          </li>
        ))}
      </ol>
      <p className="mt-2 text-[11px] text-ink-soft/70">Rename, reorder or add your own. Each subject remembers its layout.</p>
    </div>
  );
}

/** Run the code: press Run, get console output and a graph, marked as verified. */
function RunDemo() {
  const [ran, setRan] = useState(false);
  return (
    <div>
      <pre className="overflow-x-auto rounded-lg border border-line bg-[#faf7f0] p-3 font-mono text-[11px] leading-[1.6] text-ink">{`import matplotlib.pyplot as plt
v = [1, 2, 3, 4]
i = [0.2, 0.41, 0.59, 0.8]
print("R =", round(v[-1]/i[-1], 2), "ohm")
plt.plot(v, i, marker="o")
plt.show()`}</pre>
      <button
        type="button"
        onClick={() => setRan((r) => !r)}
        className="ui-primary mt-3 flex min-h-10 w-full items-center justify-center gap-2 px-4 py-2 text-[12px] font-semibold"
      >
        <Play className="h-3.5 w-3.5" strokeWidth={2.5} /> {ran ? "Reset" : "Run the code"}
      </button>
      <div className="mt-3 min-h-[8.5rem]">
        {ran ? (
          <div className="space-y-2">
            <p className="flex items-center gap-1.5 text-[11px] font-semibold text-emerald-700">
              <ShieldCheck className="h-3.5 w-3.5" strokeWidth={2.2} /> Verified: ran on this device
            </p>
            <div className="rounded-md bg-[#1f1f1f] px-3 py-2 font-mono text-[11px] text-[#e8e8e8]">R = 5.0 ohm</div>
            <svg viewBox="0 0 160 70" role="img" aria-label="Graph of current against voltage" className="w-full rounded-md border border-line bg-white">
              <line x1="14" y1="58" x2="150" y2="58" stroke="#9ca3af" strokeWidth="1" />
              <line x1="14" y1="8" x2="14" y2="58" stroke="#9ca3af" strokeWidth="1" />
              <polyline points="28,50 68,38 108,26 146,12" fill="none" stroke="#c2410c" strokeWidth="2" />
              {[[28, 50], [68, 38], [108, 26], [146, 12]].map(([x, y]) => (
                <circle key={x} cx={x} cy={y} r="3" fill="#c2410c" />
              ))}
            </svg>
          </div>
        ) : (
          <p className="rounded-lg border border-dashed border-line bg-paper/60 p-3 text-[11px] text-ink-soft">
            Press Run. The real output and the graph appear here, ready to go into your record.
          </p>
        )}
      </div>
    </div>
  );
}

type SheetFormat = "standard" | "college";
type SheetBorder = "solid" | "double" | "rounded";

/** Format + page border, drawn as a small A4 sheet that changes with each choice. */
function SheetDemo() {
  const [format, setFormat] = useState<SheetFormat>("college");
  const [border, setBorder] = useState<SheetBorder>("double");
  const rule = border === "double" ? "3px double #111827" : "1px solid #111827";
  const seg = (on: boolean) =>
    `flex-1 rounded-full px-2 py-1.5 text-[11px] font-semibold transition-colors ${on ? "bg-accent text-white shadow-sm" : "text-ink-soft hover:bg-ink/5"}`;
  return (
    <div>
      <div className="mb-2 flex gap-1 rounded-full bg-black/[0.05] p-1" role="group" aria-label="Sheet format">
        {(["standard", "college"] as const).map((f) => (
          <button key={f} type="button" aria-pressed={format === f} onClick={() => setFormat(f)} className={seg(format === f)}>
            {f === "standard" ? "Standard" : "College sheet"}
          </button>
        ))}
      </div>
      <div className="mb-3 flex gap-1 rounded-full bg-black/[0.05] p-1" role="group" aria-label="Page border">
        {(["solid", "double", "rounded"] as const).map((b) => (
          <button key={b} type="button" aria-pressed={border === b} onClick={() => setBorder(b)} className={seg(border === b)}>
            {b === "solid" ? "Solid" : b === "double" ? "Double" : "Rounded"}
          </button>
        ))}
      </div>
      <div className="mx-auto aspect-[210/250] w-full max-w-[15rem] rounded-sm bg-white p-2 shadow-[0_14px_30px_-14px_rgba(28,43,51,0.35)]">
        <div className="relative h-full w-full overflow-hidden transition-all" style={{ border: rule, borderRadius: border === "rounded" ? 14 : 0 }}>
          {format === "college" ? (
            <div className="grid grid-cols-[34%_1fr] border-b border-ink text-[9px] font-bold">
              <div className="space-y-1 border-r border-ink px-2 py-2">
                <div>EX : 07</div>
                <div>DATE : 18/10</div>
              </div>
              <div className="flex items-center px-2">BINARY SEARCH</div>
            </div>
          ) : (
            <div className="m-2.5 grid grid-cols-[34%_1fr] border border-ink text-[9px] font-bold">
              <div className="space-y-1 border-r border-ink px-2 py-1.5">
                <div>EX NO : 07</div>
                <div>DATE : 18-10</div>
              </div>
              <div className="flex items-center justify-center px-2 text-center">BINARY SEARCH</div>
            </div>
          )}
          <div className="space-y-1.5 px-3 pt-3">
            <p className="font-mono text-[8px] font-bold tracking-wider text-[#b3261e]">AIM</p>
            <div className="h-1 rounded bg-ink/10" />
            <div className="h-1 w-4/5 rounded bg-ink/10" />
            <p className="pt-2 font-mono text-[8px] font-bold tracking-wider text-[#b3261e]">ALGORITHM</p>
            <div className="h-1 rounded bg-ink/10" />
            <div className="h-1 w-3/5 rounded bg-ink/10" />
          </div>
        </div>
      </div>
    </div>
  );
}

const DEPARTMENTS_STRIP = [
  "Computer Science",
  "Information Technology",
  "AI & Data Science",
  "Electronics & Communication",
  "Electrical & Electronics",
  "Mechanical",
  "Civil",
  "Chemical",
  "Biotechnology",
  "Physics",
  "Chemistry",
  "Mathematics",
];

const MARQUEE = ["Every department", ...(FACULTY_WIRED ? ["Faculty verification"] : []), "Run the code", "Real output", "Graphs", "College sheet", "Page border", "Heading table", "Manual calculation", "Share a link", "Works offline", "A4 pagination"];


/** Small "PAGE 0N / 06" mono label — the landing page's own section counter,
 * echoing the "PAGE 01 / 03" caption the product prints under every preview
 * page (see PreviewPanel.tsx) rather than a decorative eyebrow. */
function PageLabel({ n, children }: { n: number; children?: React.ReactNode }) {
  return (
    <p className="font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-ink-soft/60">
      Page {String(n).padStart(2, "0")} / {String(TOTAL_PAGES).padStart(2, "0")}
      {children ? <span className="text-ink-soft/40"> — {children}</span> : null}
    </p>
  );
}

export function LandingPageClient() {
  const rootRef = useRef<HTMLDivElement>(null);
  const { canInstall, install } = useInstallPrompt();

  useEffect(() => {
    gsap.registerPlugin(ScrollTrigger);
    const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    const ctx = gsap.context(() => {
      if (reduceMotion) {
        gsap.set("[data-reveal]", { opacity: 1, y: 0, scale: 1 });
        return;
      }

      // One orchestrated entrance for the hero: text rises in first, the
      // notebook-page mockup settles into place after, like a page being
      // laid down on the desk.
      gsap
        .timeline({ defaults: { ease: "power2.out", duration: 0.6 } })
        .from("[data-hero-text] > *", { opacity: 0, y: 16, stagger: 0.08 });

      // `<main>` (not the window) is the actual scroll container — it's
      // `fixed inset-0 overflow-y-auto` so the page itself never scrolls.
      // Every ScrollTrigger below must watch it explicitly, or the trigger
      // never fires (window scroll position never changes) and content
      // stays stuck at the gsap.from() starting opacity of 0 forever.
      const scroller = rootRef.current;

      // Every other full-screen section reveals once as it scrolls into
      // view — a single, consistent motion language rather than a
      // different effect per section.
      gsap.utils.toArray<HTMLElement>("[data-reveal-group]").forEach((group) => {
        gsap.from(group.querySelectorAll("[data-reveal]"), {
          opacity: 0,
          y: 24,
          stagger: 0.06,
          duration: 0.7,
          ease: "power2.out",
          scrollTrigger: { trigger: group, scroller, start: "top 72%", toggleActions: "play none none none" },
        });
      });

      // Index rows read as a checklist being ticked off — the checkmark
      // pops in slightly after its row settles, tied to the content's own
      // sequence rather than a generic fade.
      gsap.utils.toArray<HTMLElement>("[data-check]").forEach((check) => {
        gsap.from(check, {
          scale: 0,
          opacity: 0,
          duration: 0.4,
          ease: "back.out(2.2)",
          scrollTrigger: { trigger: check, scroller, start: "top 85%", toggleActions: "play none none none" },
          delay: 0.25,
        });
      });

      ScrollTrigger.refresh();
    }, rootRef);

    return () => ctx.revert();
  }, []);

  return (
    <main ref={rootRef} className="fixed inset-0 scroll-pt-24 overflow-y-auto overflow-x-hidden app-canvas text-ink">
      <header className="pointer-events-none sticky top-3 z-30 px-3 sm:px-5">
        <div className="pointer-events-auto ui-panel !rounded-full mx-auto flex max-w-[66rem] items-center justify-between gap-2 py-2 pl-3.5 pr-2 sm:gap-4 sm:pl-5">
          <span className="flex shrink-0 items-center gap-2 whitespace-nowrap font-serif text-base font-bold tracking-tight sm:text-lg">
            <Image src="/icons/record-lab.svg" alt="" width={28} height={28} className="h-7 w-7 rounded-[9px]" unoptimized />
            Record Lab
          </span>
          <nav aria-label="Sections" className="hidden items-center gap-6 text-xs font-semibold text-ink-soft md:flex">
            <a href="#see-it" className="transition-colors hover:text-accent">See it</a>
            <a href="#index" className="transition-colors hover:text-accent">Features</a>
            <a href="#how" className="transition-colors hover:text-accent">How it works</a>
            <a href="#plans" className="transition-colors hover:text-accent">Plans</a>
            {FACULTY_WIRED && <a href="#faculty" className="transition-colors hover:text-accent">Faculty</a>}
            <a href="#faq" className="transition-colors hover:text-accent">FAQ</a>
          </nav>
          <div className="flex items-center gap-1.5">
            {canInstall && (
              <button
                type="button"
                onClick={install}
                className="ui-chip hidden items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-ink-soft hover:text-accent-ink sm:flex"
              >
                <Download className="h-3.5 w-3.5" strokeWidth={2.25} />
                Install
              </button>
            )}
            {FACULTY_WIRED && (
            <Link href="/faculty" aria-label="For faculty" className="ui-chip flex items-center gap-1.5 whitespace-nowrap px-3 py-2 text-xs font-semibold text-ink-soft hover:text-accent-ink max-[420px]:h-9 max-[420px]:w-9 max-[420px]:justify-center max-[420px]:p-0 sm:px-3.5">
              <UserCheck className="h-3.5 w-3.5" strokeWidth={2.25} />
              <span className="max-[420px]:hidden sm:hidden">Faculty</span>
              <span className="hidden sm:inline">For faculty</span>
            </Link>
            )}
            <Link
              href="/editor"
              className="ui-primary flex items-center gap-1.5 whitespace-nowrap px-4 py-2 text-xs font-semibold"
            >
              <span className="sm:hidden">Open app</span>
              <span className="hidden sm:inline">Open the app</span>
              <ArrowRight className="h-3.5 w-3.5" strokeWidth={2.5} />
            </Link>
          </div>
        </div>
      </header>

      {/* ============ HERO ============ */}
      <section aria-label="Record Lab" className="relative overflow-hidden">
        <div aria-hidden className="pointer-events-none absolute left-1/2 top-0 h-[26rem] w-[44rem] max-w-[140vw] -translate-x-1/2 rounded-full bg-accent/[0.09] blur-3xl" />
        <div aria-hidden className="lp-grain pointer-events-none absolute inset-x-0 top-0 h-[34rem] [mask-image:linear-gradient(to_bottom,black,transparent)]" />
        <ContainerScroll
          scrollContainer={rootRef}
          titleComponent={
            <div data-hero-text className="relative mx-auto max-w-3xl px-2">
              <p className="font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-[#b3261e]">
                Free online lab record maker
              </p>
              <h1 className="mt-4 text-balance font-serif text-[2.6rem] font-bold leading-[1.03] tracking-[-0.02em] text-ink sm:text-7xl">
                Straight to the fair copy.
              </h1>
              <p className="mt-4 ui-chip inline-flex items-center gap-1.5 px-3 py-1 font-mono text-[10px] font-medium uppercase tracking-[0.08em] text-ink-soft">
                For every department, not just CSE
              </p>
              <p className="mx-auto mt-6 max-w-xl text-pretty text-[1.05rem] leading-relaxed text-ink-soft sm:text-xl">
                Record Lab is the online lab record maker for every department. Set up your sections once, write or generate the record, run the code for real output, and
                let Record Lab lay it out on true A4 pages with your register number watermarked. No rewriting it out by hand the night before.
              </p>
              <div className="mt-8 flex flex-wrap items-center justify-center gap-4">
                <Link
                  href="/editor"
                  className="ui-primary flex min-h-12 items-center gap-2 px-7 text-[15px] font-semibold"
                >
                  Start your fair copy
                  <ArrowRight className="h-4 w-4" strokeWidth={2.5} />
                </Link>
                <a
                  href="#index"
                  className="border-b border-line pb-0.5 text-sm text-ink-soft transition-colors hover:border-accent hover:text-accent-ink"
                >
                  See the index
                </a>
              </div>
              <ul className="mt-7 flex flex-wrap justify-center gap-x-5 gap-y-2 text-xs font-medium text-ink-soft">
                {["Free to start", "Any department", "Runs your code", "Works offline"].map((t) => (
                  <li key={t} className="flex items-center gap-1.5">
                    <Check className="h-3.5 w-3.5 text-accent" strokeWidth={3} />
                    {t}
                  </li>
                ))}
              </ul>
            </div>
          }
        >
          <Image
            src="/landing/app-screenshot.webp"
            alt="The Record Lab editor: record details on the left, the live A4 preview on the right"
            width={2000}
            height={1234}
            priority
            draggable={false}
            className="mx-auto h-full w-full rounded-xl object-contain object-center sm:rounded-2xl sm:object-cover sm:object-left-top"
          />
        </ContainerScroll>
      </section>

      {/* ============ MARQUEE ============ */}
      <div aria-hidden className="lp-marquee mx-3 overflow-hidden rounded-full bg-ink/95 py-3 text-paper shadow-[0_14px_34px_-16px_rgba(28,43,51,0.55)] sm:mx-6">
        <div className="lp-marquee-track flex w-max gap-10 whitespace-nowrap font-mono text-[11px] font-semibold uppercase tracking-[0.2em]">
          {[...MARQUEE, ...MARQUEE].map((w, i) => (
            <span key={i} className="flex items-center gap-10">
              {w}
              <span className="text-accent">✦</span>
            </span>
          ))}
        </div>
      </div>

      {/* ============ FLOW ============ */}
      <section aria-label="How a record is made" data-reveal-group className="px-5 pt-14 sm:pt-20">
        <ol className="mx-auto grid max-w-5xl gap-3 sm:grid-cols-4 sm:gap-0">
          {[
            ["Pick a layout", "Your department's sections"],
            ["Write or draft", "Type it, or let AI draft it"],
            ["Run the code", "Real output and graphs"],
            ["Preview, export", "A4 PDF, Word, print or link"],
          ].map(([t, d], i) => (
            <li key={t} data-reveal className="relative flex items-center gap-3 sm:flex-col sm:gap-2 sm:px-3 sm:text-center">
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full border border-accent/40 bg-white font-serif text-lg font-bold text-accent-ink shadow-sm">
                {i + 1}
              </span>
              <span>
                <span className="block text-[15px] font-bold text-ink">{t}</span>
                <span className="block text-[13px] text-ink-soft">{d}</span>
              </span>
              {i < 3 && <span aria-hidden className="absolute left-[calc(50%+34px)] right-[calc(-50%+34px)] top-5 hidden h-px bg-gradient-to-r from-accent/40 to-accent/10 sm:block" />}
            </li>
          ))}
        </ol>
      </section>

      {/* ============ DEPARTMENTS ============ */}
      <section aria-label="Departments" data-reveal-group className="px-5 pt-14 sm:pt-20">
        <div className="mx-auto max-w-4xl text-center">
          <p data-reveal className="font-serif text-2xl font-bold tracking-tight text-ink sm:text-3xl">
            Not just for CSE. Any lab, any department.
          </p>
          <ul data-reveal className="mt-6 flex flex-wrap justify-center gap-2">
            {DEPARTMENTS_STRIP.map((d) => (
              <li key={d} className="ui-chip flex items-center gap-1.5 px-3.5 py-1.5 text-xs font-semibold text-ink-soft">
                <GraduationCap className="h-3.5 w-3.5 text-accent" strokeWidth={2} />
                {d}
              </li>
            ))}
            <li className="ui-chip px-3.5 py-1.5 text-xs font-semibold text-accent-ink">+ build your own</li>
          </ul>
        </div>
      </section>

      {/* ============ SEE IT ============ */}
      <section id="see-it" data-reveal-group className="lp-grain px-5 py-20 sm:py-28">
        <div className="mx-auto w-full max-w-5xl">
          <div data-reveal className="text-center">
            <PageLabel n={2}>See it</PageLabel>
            <h2 className="mx-auto mt-3 max-w-2xl text-balance font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">
              The fiddly parts, already handled.
            </h2>
            <p className="mx-auto mt-4 max-w-xl text-pretty text-base leading-relaxed text-ink-soft sm:text-lg">
              Try the parts that take students the longest: setting up the record for their department, getting real
              output, screenshots, the heading table, and keeping records organised.
            </p>
          </div>

          <div className="-mx-5 mt-12 flex snap-x snap-mandatory gap-4 overflow-x-auto px-5 pb-6 [scrollbar-width:none] md:mx-0 md:grid md:grid-cols-2 md:overflow-visible md:px-0 md:pb-0 lg:grid-cols-3 [&::-webkit-scrollbar]:hidden">
            {[
              {
                icon: GraduationCap,
                title: "Every department",
                body: "Pick a layout for your lab, or build your own list of sections.",
                demo: <DepartmentDemo />,
              },
              {
                icon: Play,
                title: "Run it, keep the output",
                body: "Run the program and get the real console output and graphs, marked as verified.",
                demo: <RunDemo />,
              },
              {
                icon: TerminalSquare,
                title: "Output screenshots",
                body: "Paste what your program printed. Get a clean terminal image in your OS's style.",
                demo: <TerminalDemo />,
              },
              {
                icon: Rows3,
                title: "Heading table",
                body: "Boxed, open or ruled. Every border line and the rule underneath is yours to set.",
                demo: <HeaderDemo />,
              },
              {
                icon: Folder,
                title: "Subject folders",
                body: "One folder per subject. Drag records in, find any of them in seconds.",
                demo: <SubjectsDemo />,
              },
              {
                icon: Frame,
                title: "Sheet, border, heading",
                body: "Standard or college format, and a page border you style line by line.",
                demo: <SheetDemo />,
              },
            ].map(({ icon: Icon, title, body, demo }) => (
              <article
                key={title}
                data-reveal
                className="flex w-[84vw] max-w-sm shrink-0 snap-center flex-col ui-card p-6 transition-shadow hover:shadow-[0_24px_50px_-24px_rgba(28,43,51,0.45)] md:w-auto md:max-w-none"
              >
                <span className="flex h-10 w-10 items-center justify-center rounded-2xl bg-accent-soft text-accent-ink">
                  <Icon className="h-4 w-4" strokeWidth={2.25} />
                </span>
                <h3 className="mt-4 font-serif text-xl font-bold tracking-tight text-ink">{title}</h3>
                <p className="mt-1 text-[13px] leading-relaxed text-ink-soft">{body}</p>
                <div className="mt-4 flex-1">{demo}</div>
              </article>
            ))}
          </div>
        </div>
      </section>

      <div className="px-5 py-6 sm:py-10">
      </div>

      {/* ============ INDEX ============ */}
      <section
        id="index"
        data-reveal-group
        className="px-5 py-20 sm:py-28"
      >
        <div className="mx-auto w-full max-w-4xl">
          <div data-reveal className="text-center">
            <PageLabel n={3}>Index</PageLabel>
            <h2 className="mt-3 font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">Everything in the index.</h2>
          </div>

          <div data-reveal className="mt-12 ui-card overflow-hidden">
            <div className="hidden border-b border-line bg-black/[0.03] px-6 py-3 font-mono text-[10px] font-semibold uppercase tracking-[0.1em] text-ink-soft/70 sm:block">
              Particulars <span className="float-right">{index.length} features ✓</span>
            </div>
            <div className="md:grid md:grid-cols-2">
            {index.map(({ icon: Icon, title, body }, i) => (
              <div
                key={title}
                className="grid grid-cols-[1fr_24px] items-start gap-3 border-b border-line/70 px-5 py-4 transition-colors hover:bg-white/70 sm:grid-cols-[32px_1fr_24px] sm:gap-3 sm:px-6 md:border-r md:border-line/70 md:even:border-r-0"
              >
                <span className="hidden pt-2 font-mono text-sm font-semibold text-[#b3261e]/80 sm:block">
                  {String(i + 1).padStart(2, "0")}
                </span>
                <div className="flex items-start gap-3.5">
                  <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-accent-soft text-accent-ink">
                    <Icon className="h-4 w-4" strokeWidth={2} />
                  </span>
                  <div>
                    <h3 className="text-[15px] font-bold text-ink">{title}</h3>
                    <p className="mt-0.5 text-sm leading-relaxed text-ink-soft">{body}</p>
                  </div>
                </div>
                <span className="flex justify-end pt-1">
                  <Check data-check className="h-4 w-4 text-[#b3261e]" strokeWidth={3} />
                </span>
              </div>
            ))}
            </div>
          </div>
        </div>
      </section>

      {/* ============ STEPS ============ */}
      <section
        id="how"
        data-reveal-group
        className="px-5 py-20 sm:py-28"
      >
        <div className="mx-auto w-full max-w-5xl">
          <div data-reveal className="text-center">
            <PageLabel n={4}>How it works</PageLabel>
            <h2 className="mt-3 text-balance font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">
              Three steps, no formatting.
            </h2>
          </div>
          <ol className="mt-12 grid gap-4 sm:grid-cols-3 sm:gap-5">
            {steps.map(({ n, t, d }) => (
              <li key={n} data-reveal className="ui-card p-6 sm:p-7">
                <span className="font-serif text-5xl font-bold leading-none tracking-tight text-accent/30">{n}</span>
                <h3 className="mt-4 font-serif text-xl font-bold tracking-tight text-ink">{t}</h3>
                <p className="mt-2 text-[15px] leading-relaxed text-ink-soft">{d}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* ============ PLANS ============ */}
      <PricingSection label={<PageLabel n={5}>Plans</PageLabel>} />

      {/* ============ FACULTY ============ */}
      {FACULTY_WIRED && (
      <section id="faculty" aria-labelledby="faculty-heading" data-reveal-group className="px-5 py-20 sm:py-28">
        <div className="mx-auto grid w-full max-w-5xl items-center gap-10 lg:grid-cols-[1fr_1.05fr] lg:gap-14">
          <div>
            <p data-reveal className="font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-ink-soft/60">
              For students and faculty
            </p>
            <h2 id="faculty-heading" data-reveal className="mt-3 text-balance font-serif text-4xl font-bold tracking-[-0.02em] sm:text-5xl">
              Hand it in. Get it signed off.
            </h2>
            <p data-reveal className="mt-4 max-w-md text-pretty text-[15px] leading-relaxed text-ink-soft sm:text-base">
              Faculty make a class for each subject and share its code or link. Students hand in a subject, the faculty read every record exactly as it prints, and
              verify it or send it back with a note. A verified record carries a tick and the faculty&apos;s name on its last page.
            </p>
            <ul data-reveal className="mt-5 space-y-2 text-sm text-ink-soft">
              {["Faculty see only what you hand in, and you can take it back", "Verified, waiting or sent back, with the faculty's note", "Records written with the AI assistant are flagged for the reviewer"].map((t) => (
                <li key={t} className="flex items-start gap-2">
                  <Check className="mt-0.5 h-4 w-4 shrink-0 text-accent" strokeWidth={3} />
                  {t}
                </li>
              ))}
            </ul>
            <div data-reveal className="mt-7 flex flex-wrap items-center gap-3">
              <Link href="/faculty" className="ui-primary flex min-h-11 items-center gap-2 px-6 text-sm font-semibold">
                <UserCheck className="h-4 w-4" strokeWidth={2.25} />
                Faculty sign in
              </Link>
              <Link href="/join" className="ui-btn ui-btn-secondary flex min-h-11 items-center gap-2 px-5 text-sm font-semibold">
                I have a class code
                <ArrowRight className="h-4 w-4" strokeWidth={2.25} />
              </Link>
            </div>
          </div>

          <div data-reveal aria-hidden className="ui-card overflow-hidden">
            <div className="flex items-center justify-between gap-3 border-b border-line/70 px-5 py-4">
              <div>
                <p className="font-serif text-base font-bold text-ink">Data Structures Lab</p>
                <p className="text-xs text-ink-soft">CSE-B, 2nd year</p>
              </div>
              <span className="rounded-full border border-dashed border-ink/30 px-3 py-1 font-mono text-xs font-semibold tracking-[0.12em] text-ink">K7M2QX</span>
            </div>
            <ul className="divide-y divide-line/70">
              {[
                ["Priya R", "8 records", "Verified", "bg-emerald-500"],
                ["Arjun K", "6 records", "Waiting", "bg-amber-400"],
                ["Meena S", "8 records", "Sent back", "bg-red-500"],
              ].map(([n, r, s, dot]) => (
                <li key={n} className="flex items-center gap-3 px-5 py-3.5">
                  <span className={`h-2.5 w-2.5 shrink-0 rounded-full ${dot}`} />
                  <span className="min-w-0 flex-1">
                    <span className="block text-sm font-semibold text-ink">{n}</span>
                    <span className="block text-xs text-ink-soft">{r}</span>
                  </span>
                  <span className="text-xs font-semibold text-ink-soft">{s}</span>
                </li>
              ))}
            </ul>
            <div className="flex items-center gap-3 border-t border-line/70 bg-black/[0.025] px-5 py-4">
              <span className="flex items-center gap-2 rounded-lg border-[1.4px] border-[#1b7f5c] bg-white px-2.5 py-1.5 text-[11px] leading-tight text-[#14633f]">
                <BadgeCheck className="h-4 w-4 shrink-0 text-[#1b7f5c]" strokeWidth={2.4} />
                <span>
                  <b className="block">Verified by Dr. Anitha</b>
                  <span className="text-[10px] opacity-80">21 Oct 2026</span>
                </span>
              </span>
              <p className="text-xs text-ink-soft">Printed bottom right of the last page.</p>
            </div>
          </div>
        </div>
      </section>
      )}

      {/* ============ FAQ ============ */}
      <section id="faq" data-reveal-group className="px-5 py-20 sm:py-28">
        <div className="mx-auto w-full max-w-3xl">
          <div data-reveal className="text-center">
            <PageLabel n={6}>Questions</PageLabel>
            <h2 className="mt-3 font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">Before you start.</h2>
          </div>
          <div className="mt-12 ui-card divide-y divide-line/70 px-5 sm:px-7">
            {faqs.map(({ q, a }) => (
              <details key={q} data-reveal className="group py-5">
                <summary className="flex min-h-11 cursor-pointer list-none items-center justify-between gap-4 text-base font-semibold text-ink [&::-webkit-details-marker]:hidden">
                  {q}
                  <ChevronDown className="h-4 w-4 shrink-0 text-ink-soft transition-transform group-open:rotate-180" strokeWidth={2.25} />
                </summary>
                <p className="mt-2 max-w-2xl text-[15px] leading-relaxed text-ink-soft">{a}</p>
              </details>
            ))}
          </div>
        </div>
      </section>

      {/* ============ CLOSING CTA ============ */}
      <section data-reveal-group className="px-4 py-16 sm:px-5 sm:py-24">
        <div className="relative mx-auto max-w-4xl overflow-hidden rounded-[2.25rem] bg-ink px-6 py-16 text-center text-paper sm:rounded-[3rem] sm:py-24">
          <div aria-hidden className="pointer-events-none absolute -top-24 left-1/2 h-72 w-[36rem] max-w-[120%] -translate-x-1/2 rounded-full bg-accent/40 blur-3xl" />
          <div data-reveal className="relative">
            <p className="font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-paper/50">
              Page {String(7).padStart(2, "0")} / {String(TOTAL_PAGES).padStart(2, "0")} — Get started
            </p>
          </div>
          <FolderOpen data-reveal className="relative mx-auto mt-6 h-8 w-8 text-accent" strokeWidth={1.75} />
          <h2 data-reveal className="relative mx-auto mt-5 max-w-xl text-balance font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">
            Stop redoing the fair copy.
          </h2>
          <p data-reveal className="relative mx-auto mt-4 max-w-md text-base text-paper/70 sm:text-lg">
            Free to start, in your browser or on your iPhone. 15 records on us, then plans from ₹50.
          </p>
          <Link
            data-reveal
            href="/editor"
            className="ui-primary relative mt-9 inline-flex min-h-12 items-center gap-2 px-8 text-[15px] font-semibold"
          >
            Open Record Lab
            <ArrowRight className="h-4 w-4" strokeWidth={2.5} />
          </Link>
          <div data-reveal className="relative mt-5 flex justify-center">
            <AppStoreBadge tone="light" />
          </div>
          {FACULTY_WIRED && (
          <p data-reveal className="relative mt-5 text-sm text-paper/60">
            Teach a lab?{" "}
            <Link href="/faculty" className="font-semibold text-paper underline decoration-paper/30 underline-offset-4 hover:decoration-paper">
              Sign in as faculty
            </Link>
          </p>
          )}
        </div>
      </section>

      {/* ============ CONTRIBUTORS ============ */}
      <section aria-labelledby="credits-heading" data-reveal-group>
        <div className="mx-auto w-full max-w-4xl px-5 py-20 sm:py-28">
          <div data-reveal className="text-center">
            <PageLabel n={8}>Credits</PageLabel>
            <h2 id="credits-heading" className="mx-auto mt-3 max-w-2xl text-balance font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">
              The people behind Record Lab.
            </h2>
            <p className="mx-auto mt-4 max-w-lg text-pretty text-base leading-relaxed text-ink-soft sm:text-lg">
              A Cogniheim product, shaped by the friends who gave it their ideas, their time and their honest feedback.
            </p>
          </div>

          <article data-reveal className="ui-card mt-12 p-6 sm:p-9">
            <div className="flex flex-col gap-6 sm:flex-row sm:items-start sm:gap-8">
              <Monogram name={lead.name} size="lg" />
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-accent-ink">{lead.role}</p>
                <h3 className="mt-1 font-serif text-3xl font-bold tracking-tight text-ink sm:text-4xl">{lead.name}</h3>
                <p className="mt-3 max-w-xl text-[15px] leading-relaxed text-ink-soft">{lead.bio}</p>
                <Gave items={lead.gave} />
                <PersonLinks links={lead.links} />
              </div>
            </div>
          </article>

          <div className="mt-5 grid gap-5 sm:grid-cols-2">
            {contributors.map((person) => (
              <article key={person.name} data-reveal className="ui-card flex flex-col p-6 sm:p-7">
                <div className="flex items-center gap-4">
                  <Monogram name={person.name} size="md" />
                  <div className="min-w-0">
                    <h3 className="font-serif text-xl font-bold tracking-tight text-ink">{person.name}</h3>
                    <p className="text-[13px] font-semibold text-accent-ink">{person.role}</p>
                  </div>
                </div>
                <p className="mt-4 text-sm leading-relaxed text-ink-soft">{person.bio}</p>
                <Gave items={person.gave} />
                <PersonLinks links={person.links} />
              </article>
            ))}
          </div>

          <p data-reveal className="mx-auto mt-10 max-w-md text-center font-serif text-lg italic leading-relaxed text-ink-soft">
            With thanks to everyone who tested it, argued with it, and made it better.
          </p>
        </div>
      </section>

      <div className="px-5 pb-8">
      </div>

      <footer className="px-3 pb-3 sm:px-5 sm:pb-5">
        <div className="mx-auto flex max-w-5xl flex-col items-center gap-5 rounded-[2rem] bg-ink px-6 py-8 pb-[max(2rem,env(safe-area-inset-bottom))] text-center text-paper shadow-[0_24px_60px_-28px_rgba(28,43,51,0.7)] sm:flex-row sm:justify-between sm:px-9 sm:text-left">
          <a
            href={BRAND.url}
            target="_blank"
            rel="noopener noreferrer"
            aria-label={`${BRAND.name} (opens ${BRAND.url})`}
            className="shrink-0 transition-opacity hover:opacity-80 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-accent"
          >
            <Image
              src="/brand/cogniheim-logo.webp"
              alt={BRAND.name}
              width={1500}
              height={440}
              className="h-12 w-auto sm:h-14"
            />
          </a>
          <div className="max-w-md text-xs leading-relaxed text-paper/60">
            <p className="font-semibold text-paper/85">Record Lab is a {BRAND.name} product.</p>
            <p className="mt-1">Built for lab-record season, in every department.</p>
            <p className="mt-2 flex flex-wrap justify-center gap-x-4 gap-y-1 sm:justify-start">
              <a href="#plans" className="underline-offset-4 hover:text-paper hover:underline">
                Plans
              </a>
              <Link href="/privacy" className="underline-offset-4 hover:text-paper hover:underline">
                Privacy
              </Link>
              <Link href="/terms" className="underline-offset-4 hover:text-paper hover:underline">
                Terms
              </Link>
              <Link href="/sitemap" className="underline-offset-4 hover:text-paper hover:underline">
                Sitemap
              </Link>
            </p>
          </div>
        </div>
      </footer>
    </main>
  );
}

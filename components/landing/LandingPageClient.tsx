"use client";

import "./landing.css";
import { FAQS as faqs } from "@/lib/landingContent";
import Image from "next/image";
import Link from "next/link";
import { useState } from "react";
import { useInstallPrompt } from "@/lib/useInstallPrompt";
import { lpFontVars } from "./fonts";
import {
  BadgeCheck,
  Check,
  ChevronDown,
  Download,
  ExternalLink,
  Folder,
  Globe,
  Mail,
  Play,
  ShieldCheck,
  UserCheck,
} from "lucide-react";
import { FACULTY_WIRED } from "@/lib/facultyFlag";

const index = [
  {
    title: "A layout for every department",
    body: "Programming, Physics, Chemistry, Electronics, Mechanical, Civil, or your own. Each subject keeps its own list of sections: apparatus, theory, observations, calculations, anything.",
  },
  {
    title: "Run the code, keep the real output",
    body: "Run Python or JavaScript right in the browser, and C, C++ or Java on a runner. The console output and any graph go into the record, marked as verified.",
  },
  {
    title: "AI drafts it for your department",
    body: "Say which department you study. The prompt is written for it, lists your own sections, and brings back the program's input too.",
  },
  {
    title: "True-to-scale A4 layout",
    body: "Every section is measured against real A4 dimensions, so the preview on screen is the page you hand in. Zoom, fit and page-by-page controls included.",
  },
  {
    title: "Standard or college sheet",
    body: "Switch to the college format: the heading block runs edge to edge, with the EX / DATE column and the title, like a printed lab sheet.",
  },
  {
    title: "Page border and heading table",
    body: "Style, thickness, colour, distance and rounded corners for the page border. Word-style lines for the heading table, and move the title or the whole table where you want it.",
  },
  {
    title: "Terminal-style output screenshots",
    body: "Turn program output into a macOS, Linux, CMD or PowerShell screenshot in one click. Edit it again any time.",
  },
  {
    title: "Manual calculation space",
    body: "Switch on 35 blank lines before the result for working you write by hand. It flows onto the next page if it needs to.",
  },
  {
    title: "PDF, Word or print",
    body: "Export a print-ready PDF (picture-perfect or selectable-text), a Word file, or send it straight to the printer. A saved record downloads as a PDF from Files.",
  },
  {
    title: "Share a link",
    body: "Send a link anyone can open as an editable copy. Revoke it any time from Settings.",
  },
  {
    title: "Subject folders",
    body: "Keep every record under its subject, each with its own layout. Drag files between folders, rename them, search across all of it.",
  },
  {
    title: "Cloud sync, any sign-in",
    body: "Sign in with email or Google. Records save to your account and pick up where you left off on any device.",
  },
  {
    title: "Install it, use it offline",
    body: "Add Record Lab to your phone's home screen. It opens on your Home screen and keeps working without a connection.",
  },
  {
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

function PersonRow({ person }: { person: Person }) {
  return (
    <li>
      <div>
        <h3>{person.name}</h3>
        <p className="lp-people__role">{person.role}</p>
      </div>
      <div>
        <p>{person.bio}</p>
        {person.gave.length > 0 && (
          <ul className="lp-people__gave">
            {person.gave.map((g) => (
              <li key={g}>{g}</li>
            ))}
          </ul>
        )}
      </div>
      <ul className="lp-people__links">
        {person.links.map(({ label, href, icon: Icon }) => (
          <li key={label}>
            <a
              href={href}
              target={href.startsWith("mailto:") ? undefined : "_blank"}
              rel={href.startsWith("mailto:") ? undefined : "noopener noreferrer"}
              className="lp-link"
            >
              <Icon aria-hidden className="h-3.5 w-3.5" strokeWidth={2} />
              {label}
            </a>
          </li>
        ))}
      </ul>
    </li>
  );
}

const steps = [
  { n: "1", t: "Pick your layout", d: "Choose your department or build your own sections once. Every record in a subject starts from it." },
  { n: "2", t: "Write it, or let AI draft it, then run it", d: "Type the sections, or generate them for your department. Run the code to capture the real output and graphs." },
  { n: "3", t: "Check the pages, then export", d: "The live preview lays out real A4 pages. Save a PDF or Word file, print it, or share a link." },
];

/** Parent brand shown in the footer. Swap the name/URL here when the branding is final. */
const BRAND = { name: "Cogniheim", url: "https://cogniheim.com" };

/* ------------------------------------------------------------------ */
/* Interactive demos                                                  */
/* ------------------------------------------------------------------ */

type TermId = "macos" | "linux" | "cmd" | "powershell";

const TERMS: Record<TermId, { label: string }> = {
  macos: { label: "macOS" },
  linux: { label: "Linux" },
  cmd: { label: "CMD" },
  powershell: { label: "PowerShell" },
};

function Prompt({ id }: { id: TermId }) {
  if (id === "macos")
    return (
      <>
        <span className="lp-term__user">student@lab-pc</span> <span className="lp-term__dir">record</span> %{" "}
      </>
    );
  if (id === "linux")
    return (
      <>
        <span className="lp-term__user">student@lab-pc</span>:<span className="lp-term__dir">~/record</span>${" "}
      </>
    );
  if (id === "cmd") return <>C:\Users\student\record&gt;</>;
  return <>PS C:\Users\student\record&gt; </>;
}

/** The terminal-screenshot feature, switchable between the four prompt styles it can generate. */
function TerminalDemo() {
  const [id, setId] = useState<TermId>("macos");
  return (
    <>
      <div className="lp-seg" role="tablist" aria-label="Terminal style">
        {(Object.keys(TERMS) as TermId[]).map((k) => (
          <button key={k} type="button" role="tab" aria-selected={id === k} onClick={() => setId(k)}>
            {TERMS[k].label}
          </button>
        ))}
      </div>
      <div className="lp-term" data-term={id} aria-label={`Program output in the ${TERMS[id].label} style`}>
        <div><Prompt id={id} />python gen.py</div>
        <div>Name: Sameer   Register no: 24CS118</div>
        <div>Password: Sam@8452kR!</div>
        <div>Strength: Strong</div>
        <div>
          <Prompt id={id} />
          <span aria-hidden className="lp-term__caret" />
        </div>
      </div>
    </>
  );
}

type HeadMode = "box" | "open" | "double";

/** The heading table with its borders and the optional rule underneath. */
function HeaderDemo() {
  const [mode, setMode] = useState<HeadMode>("open");
  return (
    <>
      <div className="lp-seg" role="tablist" aria-label="Heading style">
        {([
          ["open", "Open with rule"],
          ["box", "Box"],
          ["double", "Double"],
        ] as const).map(([k, label]) => (
          <button key={k} type="button" role="tab" aria-selected={mode === k} onClick={() => setMode(k)}>
            {label}
          </button>
        ))}
      </div>
      <div className="lp-a4" aria-label="A record page with the chosen heading style">
        <div className="lp-a4__inner">
          <div className="lp-headtable" data-mode={mode}>
            <div className="lp-headtable__left">
              <div>EX NO : 01</div>
              <div>DATE : 24.07.26</div>
            </div>
            <div className="lp-headtable__title">PASSWORD GENERATOR</div>
          </div>
          <div className="lp-headrule" data-on={mode === "open"} />
          <div className="lp-a4__body">
            <p className="lp-a4__label">AIM:</p>
            <div className="lp-a4__line" />
            <div className="lp-a4__line lp-a4__line--short" />
          </div>
        </div>
      </div>
    </>
  );
}

const SUBJECTS = [
  { name: "Data Structures", n: 8 },
  { name: "Python Programming", n: 12 },
  { name: "Digital Logic", n: 5 },
  { name: "Operating Systems", n: 3 },
];

/** Subject folders, drawn like the dashboard's folder list. */
function SubjectsDemo() {
  const [active, setActive] = useState(0);
  return (
    <>
      <div className="lp-folders">
        {SUBJECTS.map((f, i) => (
          <button key={f.name} type="button" className="lp-folder" onClick={() => setActive(i)} aria-pressed={active === i}>
            <Folder aria-hidden className="h-5 w-5" strokeWidth={1.75} />
            <span>
              <span className="lp-folder__name">{f.name}</span>
              <span className="small">{f.n} files</span>
            </span>
          </button>
        ))}
      </div>
      <div className="lp-sheet">
        <div className="lp-sheet__head">
          <span className="lp-sheet__title">{SUBJECTS[active].name}</span>
        </div>
        <ul className="lp-files">
          {["Ex 1  Stack using arrays", "Ex 2  Queue operations", "Ex 3  Binary search tree"].map((f, i) => (
            <li key={f}>
              <span>{f}</span>
              <span className="small mono">{i + 1}d ago</span>
            </li>
          ))}
        </ul>
      </div>
    </>
  );
}

const LAYOUTS = [
  { id: "programming", label: "Programming", sections: ["Aim", "Algorithm", "Source code", "Output", "Review questions"], close: "Result" },
  { id: "science", label: "Physics, Chem", sections: ["Aim", "Apparatus required", "Theory", "Procedure", "Observations", "Calculations"], close: "Result" },
  { id: "electronics", label: "Electronics", sections: ["Aim", "Components required", "Circuit diagram", "Procedure", "Tabulation", "Model calculation"], close: "Result" },
  { id: "mechanical", label: "Mech, Civil", sections: ["Aim", "Apparatus", "Procedure", "Observation table", "Calculations", "Precautions"], close: "Conclusion" },
];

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

/** Department layouts: the section list changes with the department, like the real section editor. */
function DepartmentDemo() {
  const [id, setId] = useState(LAYOUTS[1].id);
  const layout = LAYOUTS.find((l) => l.id === id) ?? LAYOUTS[0];
  return (
    <>
      <div className="lp-seg" role="tablist" aria-label="Department">
        {LAYOUTS.map((l) => (
          <button key={l.id} type="button" role="tab" aria-selected={id === l.id} onClick={() => setId(l.id)}>
            {l.label}
          </button>
        ))}
      </div>
      <ol className="lp-sections">
        {[...layout.sections, layout.close].map((t, i) => (
          <li key={t}>
            <span className="mono">{i + 1}</span>
            <span>{t.toUpperCase()}:</span>
          </li>
        ))}
      </ol>
      <p className="lp-stage__note">
        Rename, reorder or add your own. Each subject remembers its layout. Ready for {DEPARTMENTS_STRIP.join(", ")}, or build your own.
      </p>
    </>
  );
}

/** Run the code: press Run, get console output and a graph, marked as verified. */
function RunDemo() {
  const [ran, setRan] = useState(false);
  return (
    <>
      <pre className="lp-code">{`import matplotlib.pyplot as plt
v = [1, 2, 3, 4]
i = [0.2, 0.41, 0.59, 0.8]
print("R =", round(v[-1]/i[-1], 2), "ohm")
plt.plot(v, i, marker="o")
plt.show()`}</pre>
      <div>
        <button type="button" onClick={() => setRan((r) => !r)} className="lp-btn">
          <Play aria-hidden className="h-4 w-4" strokeWidth={2.25} /> {ran ? "Reset" : "Run the code"}
        </button>
      </div>
      <div className="lp-run__out" aria-live="polite">
        {ran ? (
          <>
            <p className="lp-run__verified">
              <ShieldCheck aria-hidden className="h-4 w-4" strokeWidth={2.2} /> Verified: ran on this device
            </p>
            <div className="lp-run__console">R = 5.0 ohm</div>
            <svg viewBox="0 0 160 70" role="img" aria-label="Chart: current against voltage, a straight line" className="lp-chart">
              <line x1="14" y1="58" x2="150" y2="58" className="lp-chart__axis" />
              <line x1="14" y1="8" x2="14" y2="58" className="lp-chart__axis" />
              <polyline points="28,50 68,38 108,26 146,12" className="lp-chart__series" />
              {[[28, 50], [68, 38], [108, 26], [146, 12]].map(([x, y]) => (
                <circle key={x} cx={x} cy={y} r="3" className="lp-chart__point" />
              ))}
            </svg>
          </>
        ) : (
          <p className="lp-run__empty">Press Run. The real output and the graph appear here, ready to go into your record.</p>
        )}
      </div>
    </>
  );
}

type SheetFormat = "standard" | "college";
type SheetBorder = "solid" | "double" | "rounded";

/** Format and page border, drawn as a small A4 sheet that changes with each choice. */
function SheetDemo() {
  const [format, setFormat] = useState<SheetFormat>("college");
  const [border, setBorder] = useState<SheetBorder>("double");
  return (
    <>
      <div className="lp-seg" role="group" aria-label="Sheet format">
        {(["standard", "college"] as const).map((f) => (
          <button key={f} type="button" aria-pressed={format === f} onClick={() => setFormat(f)}>
            {f === "standard" ? "Standard" : "College sheet"}
          </button>
        ))}
      </div>
      <div className="lp-seg" role="group" aria-label="Page border">
        {(["solid", "double", "rounded"] as const).map((b) => (
          <button key={b} type="button" aria-pressed={border === b} onClick={() => setBorder(b)}>
            {b === "solid" ? "Solid" : b === "double" ? "Double" : "Rounded"}
          </button>
        ))}
      </div>
      <div className="lp-a4" aria-label="A record page with the chosen format and border">
        <div className="lp-a4__inner" data-border={border} data-format={format}>
          <div className="lp-headtable" data-mode={format === "college" ? "college" : "box"}>
            <div className="lp-headtable__left">
              <div>{format === "college" ? "EX : 07" : "EX NO : 07"}</div>
              <div>{format === "college" ? "DATE : 18/10" : "DATE : 18-10"}</div>
            </div>
            <div className="lp-headtable__title">BINARY SEARCH</div>
          </div>
          <div className="lp-a4__body">
            <p className="lp-a4__label">Aim:</p>
            <div className="lp-a4__line" />
            <div className="lp-a4__line lp-a4__line--short" />
            <p className="lp-a4__label">Algorithm:</p>
            <div className="lp-a4__line" />
            <div className="lp-a4__line lp-a4__line--short" />
          </div>
        </div>
      </div>
    </>
  );
}

const DEMOS = [
  { id: "department", title: "Every department", body: "Pick a layout for your lab, or build your own list of sections.", Demo: DepartmentDemo },
  { id: "run", title: "Run it, keep the output", body: "Run the program and get the real console output and graphs, marked as verified.", Demo: RunDemo },
  { id: "terminal", title: "Output screenshots", body: "Paste what your program printed. Get a clean terminal image in your OS's style.", Demo: TerminalDemo },
  { id: "heading", title: "Heading table", body: "Boxed, open or ruled. Every border line and the rule underneath is yours to set.", Demo: HeaderDemo },
  { id: "folders", title: "Subject folders", body: "One folder per subject. Drag records in, find any of them in seconds.", Demo: SubjectsDemo },
  { id: "sheet", title: "Sheet, border, heading", body: "Standard or college format, and a page border you style line by line.", Demo: SheetDemo },
];

/** The demos as one switcher: the list on the left, the working sheet on the right. */
function SeeIt() {
  const [open, setOpen] = useState(0);
  return (
    <div className="lp-split">
      <div className="lp-head">
        <h2>The fiddly parts, already handled.</h2>
        <p className="lead">Try the parts that take students the longest.</p>
        <div className="lp-tabs" role="tablist" aria-label="Features to try" aria-orientation="vertical">
          {DEMOS.map((d, i) => (
            <div key={d.id}>
              <button
                type="button"
                role="tab"
                id={`demo-tab-${d.id}`}
                aria-controls={`demo-${d.id}`}
                aria-selected={open === i}
                onClick={() => setOpen(i)}
                className="lp-tab"
              >
                <span>{d.title}</span>
                <Check aria-hidden className="lp-tab__mark" strokeWidth={2.5} />
              </button>
              {open === i && <p className="lp-tab__body">{d.body}</p>}
            </div>
          ))}
        </div>
      </div>
      <div className="lp-sheet">
        {DEMOS.map(({ id, title, Demo }, i) => (
          <div
            key={id}
            id={`demo-${id}`}
            role="tabpanel"
            aria-labelledby={`demo-tab-${id}`}
            hidden={open !== i}
            className="lp-stage"
          >
            <div className="lp-sheet__head">
              <h3 className="lp-sheet__title">{title}</h3>
            </div>
            <Demo />
          </div>
        ))}
      </div>
    </div>
  );
}

/** The index: every feature by name, the open one read in full on the sheet. */
function FeatureIndex() {
  const [open, setOpen] = useState(0);
  return (
    <div className="lp-stack">
      <div className="lp-head lp-head--split">
        <h2>Everything in the index.</h2>
        <p className="lead">{index.length} features, all free.</p>
      </div>
      <div className="lp-feature-wrap">
        <ul className="lp-index" role="tablist" aria-label="Features" aria-orientation="vertical">
          {index.map(({ title }, i) => (
            <li key={title} role="presentation">
            <button
              type="button"
              role="tab"
              id={`feature-tab-${i}`}
              aria-controls={`feature-${i}`}
              aria-selected={open === i}
              onClick={() => setOpen(i)}
            >
              <Check aria-hidden className="h-4 w-4" strokeWidth={2.5} />
              {title}
            </button>
            </li>
          ))}
        </ul>
        <div className="lp-sheet">
          {index.map(({ title, body }, i) => (
            <div key={title} id={`feature-${i}`} role="tabpanel" aria-labelledby={`feature-tab-${i}`} hidden={open !== i} className="lp-feature">
              <div className="lp-sheet__head">
                <h3 className="lp-sheet__title">{title}</h3>
              </div>
              <p>{body}</p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function LandingPageClient() {
  const { canInstall, install } = useInstallPrompt();

  return (
    <div className={`lp ${lpFontVars}`}>
      <header className="lp-nav">
        <div className="lp-nav__bar">
          <span className="lp-wordmark">
            <Image src="/icons/record-lab.svg" alt="" width={28} height={28} unoptimized />
            Record Lab
          </span>
          <nav aria-label="Sections" className="lp-nav__links">
            <a href="#see-it">See it</a>
            <a href="#index">Features</a>
            <a href="#how">How it works</a>
            {FACULTY_WIRED && <a href="#faculty">Faculty</a>}
            <a href="#faq">FAQ</a>
          </nav>
          <div className="lp-nav__actions">
            {canInstall && (
              <button type="button" onClick={install} className="lp-btn lp-btn--small lp-nav__install">
                <Download aria-hidden className="h-4 w-4" strokeWidth={2.25} />
                Install
              </button>
            )}
            {FACULTY_WIRED && (
              <Link href="/faculty" aria-label="For faculty" className="lp-btn lp-btn--small">
                <UserCheck aria-hidden className="h-4 w-4" strokeWidth={2.25} />
                Faculty
              </Link>
            )}
            <Link href="/editor" className="lp-btn lp-btn--primary lp-btn--small">
              Open the app
            </Link>
          </div>
        </div>
      </header>

      <main>
        <section aria-labelledby="hero-heading" className="lp-hero">
          <div className="lp-container lp-hero__grid">
            <div className="lp-hero__text">
              <h1 id="hero-heading">Straight to the fair copy.</h1>
              <p className="lead">Lab records for every department, laid out on true A4 pages.</p>
              <div className="lp-hero__actions">
                <Link href="/editor" className="lp-btn lp-btn--primary">
                  Start your fair copy
                </Link>
                <a href="#index" className="lp-link">
                  See the index
                </a>
              </div>
              <ul className="lp-hero__facts">
                {["Free, in your browser", "Any department", "Runs your code", "Works offline"].map((t) => (
                  <li key={t}>
                    <Check aria-hidden className="h-4 w-4" strokeWidth={2.5} />
                    {t}
                  </li>
                ))}
              </ul>
            </div>
            <figure className="lp-shot">
              <div className="lp-shot__frame" data-slot="hero-editor" data-kind="product">
                <Image
                  src="/landing/app-screenshot.webp"
                  alt="The Record Lab editor: record details on the left, the live A4 preview on the right"
                  width={2000}
                  height={1234}
                  priority
                  draggable={false}
                  sizes="(max-width: 960px) 100vw, 760px"
                />
              </div>
              <figcaption>The editor with a Python record open. The preview is the page you print.</figcaption>
            </figure>
          </div>
        </section>

        <section id="see-it" className="lp-section lp-section--s">
          <div className="lp-container">
            <SeeIt />
          </div>
        </section>

        <section id="how" aria-labelledby="how-heading" className="lp-section">
          <div className="lp-container lp-split">
            <div className="lp-head">
              <h2 id="how-heading">Three steps, no formatting.</h2>
              <p className="lead">No rewriting it out by hand the night before.</p>
            </div>
            <div className="lp-sheet">
              <table className="lp-table">
                <thead>
                  <tr>
                    <th scope="col">Step</th>
                    <th scope="col">What you do</th>
                  </tr>
                </thead>
                <tbody>
                  {steps.map(({ n, t, d }) => (
                    <tr key={n}>
                      <td>{n}</td>
                      <td>
                        <h3>{t}</h3>
                        <p>{d}</p>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </section>

        <section id="index" className="lp-section lp-section--l">
          <div className="lp-container">
            <FeatureIndex />
          </div>
        </section>

        {FACULTY_WIRED && (
          <section id="faculty" aria-labelledby="faculty-heading" className="lp-section">
            <div className="lp-container lp-split">
              <div className="lp-head">
                <h2 id="faculty-heading">Hand it in. Get it signed off.</h2>
                <p className="lead">
                  Faculty make a class for each subject and share its code or link. Students hand in a subject, the faculty read every record exactly as it prints, and
                  verify it or send it back with a note. A verified record carries a tick and the faculty&apos;s name on its last page.
                </p>
                <ul className="lp-people__gave">
                  {["Faculty see only what you hand in, and you can take it back", "Verified, waiting or sent back, with the faculty's note", "Records written with the AI assistant are flagged for the reviewer"].map((t) => (
                    <li key={t}>{t}</li>
                  ))}
                </ul>
                <div className="lp-hero__actions">
                  <Link href="/faculty" className="lp-btn lp-btn--primary">
                    Faculty sign in
                  </Link>
                  <Link href="/join" className="lp-btn">
                    I have a class code
                  </Link>
                </div>
              </div>
              <div className="lp-sheet" aria-hidden>
                <div className="lp-sheet__head">
                  <span className="lp-sheet__title">Data Structures Lab</span>
                  <span className="small mono">K7M2QX</span>
                </div>
                <table className="lp-table">
                  <tbody>
                    {[
                      ["Priya R", "8 records", "Verified"],
                      ["Arjun K", "6 records", "Waiting"],
                      ["Meena S", "8 records", "Sent back"],
                    ].map(([n, r, s]) => (
                      <tr key={n}>
                        <td>{n}</td>
                        <td>{r}</td>
                        <td>{s}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                <p className="lp-run__verified">
                  <BadgeCheck className="h-4 w-4" strokeWidth={2.4} /> Verified by Dr. Anitha, 21 Oct 2026. Printed bottom right of the last page.
                </p>
              </div>
            </div>
          </section>
        )}

        <section id="faq" aria-labelledby="faq-heading" className="lp-section">
          <div className="lp-container lp-split lp-split--wide">
            <div className="lp-head">
              <h2 id="faq-heading">Before you start.</h2>
            </div>
            <div className="lp-faq">
              {faqs.map(({ q, a }) => (
                <details key={q}>
                  <summary>
                    {q}
                    <ChevronDown aria-hidden className="h-5 w-5" strokeWidth={2} />
                  </summary>
                  <p>{a}</p>
                </details>
              ))}
            </div>
          </div>
        </section>

        <section aria-labelledby="close-heading" className="lp-band">
          <div className="lp-container lp-band__row">
            <div className="lp-head">
              <h2 id="close-heading">Stop redoing the fair copy.</h2>
              <p className="lead">Free, runs in your browser, nothing to install.</p>
            </div>
            <div className="lp-band__actions">
              {canInstall && (
                <button type="button" onClick={install} className="lp-btn">
                  <Download aria-hidden className="h-4 w-4" strokeWidth={2.25} />
                  Install
                </button>
              )}
              <Link href="/editor" className="lp-btn lp-btn--primary">
                Open Record Lab
              </Link>
            </div>
          </div>
          {FACULTY_WIRED && (
            <p className="lp-container small">
              Teach a lab?{" "}
              <Link href="/faculty" className="lp-link">
                Sign in as faculty
              </Link>
            </p>
          )}
        </section>

        <section aria-labelledby="credits-heading" className="lp-section">
          <div className="lp-container lp-split lp-split--wide">
            <div className="lp-head">
              <h2 id="credits-heading">The people behind Record Lab.</h2>
              <p className="lead">A Cogniheim product, shaped by the friends who gave it their ideas, their time and their honest feedback.</p>
            </div>
            <ul className="lp-people">
              <PersonRow person={lead} />
              {contributors.map((person) => (
                <PersonRow key={person.name} person={person} />
              ))}
            </ul>
          </div>
        </section>
      </main>

      <footer className="lp-footer">
        <div className="lp-container lp-footer__row">
          <a href={BRAND.url} target="_blank" rel="noopener noreferrer" aria-label={`${BRAND.name} (opens ${BRAND.url})`} className="lp-footer__logo">
            <Image src="/brand/cogniheim-logo.webp" alt={BRAND.name} width={1500} height={440} />
          </a>
          <p>
            Record Lab is a {BRAND.name} product, built for lab-record season, in every department. With thanks to everyone who tested it, argued with it, and made it
            better. <Link href="/sitemap" className="lp-link">Sitemap</Link>
          </p>
        </div>
      </footer>
    </div>
  );
}

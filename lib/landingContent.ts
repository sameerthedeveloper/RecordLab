import { FACULTY_WIRED } from "./facultyFlag";
/** Landing-page copy shared with the structured data in app/page.tsx (the FAQ appears on the page and in FAQPage JSON-LD). */
const ALL_FAQS: { q: string; a: string }[] = [
  {
    q: "What is the best online lab record maker?",
    a: "Record Lab is a free online lab record maker for engineering and science students in any department. You choose the sections your lab needs, write or AI-draft the record, run the code to capture its real output, and download a print-ready fair copy as PDF or Word. It works in the browser with no install and no account.",
  },
  {
    q: "How do I make a lab record online?",
    a: "Open Record Lab, pick your department's layout, fill in the aim, program or procedure, output and result, check the live A4 preview, then export a PDF or Word file or print it. Python and JavaScript can be run in the browser so the output in your record is real.",
  },
  {
    q: "Is it really free?",
    a: "Yes, to start. Every feature is free and there are no ads. A free account keeps up to 15 records in the cloud. For more, Basic (₹50 a month) keeps 100 and Pro (₹100 a month) has no limit. Records you already have are never removed.",
  },
  {
    q: "What do Basic and Pro add?",
    a: "Room, nothing else. Running code, AI drafting, PDF and Word export, printing and share links are in every plan. Basic keeps up to 100 cloud records and Pro is unlimited. On the web you pay through Razorpay (UPI, cards or netbanking) for 30 days at a time, with no auto-renewal. In the iPhone app it is a monthly subscription billed by Apple.",
  },
  {
    q: "Is there an iPhone app?",
    a: "Yes. Record Lab for iPhone has the same editor, layouts and exports. Sign in with the same account and your records and plan are there too: a plan bought on the web works in the app, and one bought in the app works on the web.",
  },
  {
    q: "Is it only for computer science?",
    a: "No. Pick your department's layout, or build your own: Aim, Apparatus, Theory, Procedure, Observations, Calculations, Result, whatever your lab asks for. Each subject remembers its layout.",
  },
  {
    q: "Which languages can it run?",
    a: "Python and JavaScript run on your own device, even offline once loaded, and Python graphs (matplotlib) come out as images. C, C++ and Java need a compiler, so they run on a runner service, and only after you agree to send the code.",
  },
  {
    q: "How do I know the output is real?",
    a: "Output captured from a run is marked Verified, with the language and time. If you edit the code afterwards it flags the output as out of date, so sample text and real output never get mixed up.",
  },
  {
    q: "Do I need an account?",
    a: "No. You can write, run, preview and export without signing in. An account (email or Google) only adds cloud saving, subject folders, share links and sync across devices.",
  },
  {
    q: "Does it work offline?",
    a: "Yes. Install it from your browser or add it to your home screen and the editor, preview and exports keep working without a connection. Saving to the cloud, sharing and AI drafting need one.",
  },
  {
    q: "What can I export?",
    a: "A PDF (rendered snapshot or vector with selectable text), a Word .docx you can keep editing, or print directly. Saved records can be downloaded as a PDF straight from the Files screen.",
  },
  {
    q: "Will it match my college's record format?",
    a: "Choose the standard sheet or the college sheet, then adjust the heading table, page border, watermark, font and sections until it matches your department's format.",
  },
  {
    q: "Can my faculty check and sign off my record?",
    a: "Yes. Your faculty create a class for the subject and share its code or link. You hand in a subject, they read each record as it prints, and verify it or send it back with a note. A verified record shows a tick and the faculty's name bottom right of its last page. They see only what you hand in, and you can take it back at any time.",
  },
  {
    q: "How do faculty get access?",
    a: "Faculty sign up on the faculty page and send a short request. An admin approves it, and then they can create classes, review hand-ins and verify subjects. Students never need a faculty account.",
  },
  {
    q: "Where is my data stored?",
    a: "Unsaved work stays in your browser. If you save to the cloud, records live in your own account. You can open them; Record Lab administrators can also read saved records to support users and keep the service healthy. A share link shows a copy only to people who have the link, until you revoke it.",
  },
];

export const FAQS = ALL_FAQS.filter((f) => FACULTY_WIRED || !/faculty/i.test(f.q));

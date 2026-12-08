import Foundation

/// Lays a record out with the web app's own pagination and print HTML (lib/paginate.ts,
/// lib/buildPrintHtml.ts) through the bridge, so preview, PDF and print match the web exactly.
enum RecordRenderer {
    static func printDocument(_ payload: RecordPayload, font: String) async throws -> (html: String, pages: Int) {
        let result = try await WebBridge.shared.call(
            "return RL.printDocument(record, watermark, font);",
            ["record": payload.record.any, "watermark": (payload.json["watermark"] ?? .object([:])).any, "font": font]
        )
        guard let dict = result as? [String: Any], let html = dict["html"] as? String else {
            throw RepoError.message("Unable to lay out the record.")
        }
        return (html, max(1, (dict["pages"] as? Int) ?? (dict["pages"] as? Double).map(Int.init) ?? 1))
    }

    /// The print document dressed for the phone: grey desk, gaps and shadows between pages,
    /// page captions, and each page zoomed to fit the screen width.
    static func previewHTML(_ html: String, pages: Int) -> String {
        let extra = """
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
        <style>
          html, body { background: #ecebe6 !important; -webkit-text-size-adjust: 100%; }
          .print-document { width: auto !important; display: flex; flex-direction: column; align-items: safe center; gap: 38px; padding: 20px 0 140px; }
          .a4-page { flex-shrink: 0; transform-origin: 0 0; box-shadow: 0 1px 2px rgba(28,43,51,.08), 0 18px 48px -18px rgba(28,43,51,.35); border-radius: 2px; }
          .rl-cap { position: absolute; left: 0; right: 0; bottom: -26px; text-align: center; font: 500 10.5px ui-monospace, Menlo, monospace; letter-spacing: .08em; color: #9a8f77; }
          .rl-wrap { position: relative; }
        </style>
        <script>
          addEventListener('DOMContentLoaded', () => {
            const pages = [...document.querySelectorAll('.a4-page')];
            pages.forEach((p, i) => {
              const w = document.createElement('div'); w.className = 'rl-wrap';
              p.replaceWith(w); w.appendChild(p);
              const c = document.createElement('div'); c.className = 'rl-cap'; c.textContent = `PAGE ${i + 1} OF ${pages.length}`; w.appendChild(c);
            });
            // transform, not CSS zoom: zoom drops sub-pixel table borders and re-measures text.
            const fit = () => {
              const w = pages[0].offsetWidth, h = pages[0].offsetHeight;
              const z = (innerWidth - 28) / w * (window.RL_ZOOM || 1);
              pages.forEach((p) => {
                p.style.transform = `scale(${z})`;
                const wrap = p.parentElement; wrap.style.width = `${w * z}px`; wrap.style.height = `${h * z}px`;
              });
              // The unscaled layout box would otherwise make the page scroll sideways at fit width.
              document.documentElement.style.overflowX = z * w <= innerWidth ? 'hidden' : 'auto';
            };
            window.rlFit = fit; fit(); addEventListener('resize', fit);
          });
        </script>
        """
        return html.replacingOccurrences(of: "</head>", with: extra + "</head>")
    }
}

import Foundation
import FirebaseAuth
import FirebaseFirestore

/// The AI assistant (components/AiAssistantModal, lib/aiAssistant.ts): builds the web's prompt, parses the
/// answer with the web's parser, generates through the site's /api/ai/generate, and fills the record.
@MainActor
enum AIService {
    struct Request {
        var title = ""
        var lang = ""
        var requirement = ""
        var custom = ""
    }

    private static func context(_ payload: RecordPayload, department: String) -> [String: Any] {
        let layout: Any = payload.isCustom
            ? payload.sections.map { ["id": $0.id, "title": $0.title, "kind": $0.kind.rawValue] }
            : NSNull()
        return ["department": department, "layout": layout, "resultTitle": payload.resultTitle]
    }

    static func prompt(_ r: Request, payload: RecordPayload, department: String) async throws -> String {
        let out = try await WebBridge.shared.call(
            "return RL.ai.buildLabRecordPrompt({ experimentTitle: t, programmingLanguage: l, problemRequirements: q, customInstructions: c, context: ctx });",
            ["t": r.title, "l": r.lang, "q": r.requirement, "c": r.custom, "ctx": context(payload, department: department)]
        )
        return out as? String ?? ""
    }

    /// Parses and validates an answer, then returns the record with it filled in (handleAiImport on the web).
    static func apply(answer: String, title: String, to payload: RecordPayload, department: String) async throws -> RecordPayload {
        let out = try await WebBridge.shared.call("""
            const ctx = context.layout ? context : undefined;
            const parsed = RL.ai.parseLabRecordHTML(RL.ai.cleanLLMHTML(answer), ctx);
            RL.ai.validateLabRecord(parsed, ctx);
            const prev = RL.normalize(record);
            const s = RL.stampAiText;
            const newTitle = title.trim() || prev.title.trim();
            if (parsed.custom && prev.sections && prev.sections.length) {
              const { result, ...bySection } = parsed.custom;
              const kindOf = (id) => prev.sections.find((x) => x.id === id)?.kind;
              const mark = (id, v) => (kindOf(id) === "text" ? s(v) : v);
              return { ...record,
                title: newTitle ? newTitle.toUpperCase() : prev.title,
                section_values: { ...(prev.section_values || {}), ...Object.fromEntries(Object.entries(bySection).map(([k, v]) => [k, mark(k, (v || "").trim())])) },
                result: s((result || "").trim()),
                output_images: [],
                ai_generated: { at: Date.now(), fields: [...Object.keys(bySection), "result"] } };
            }
            return { ...record,
              title: newTitle ? newTitle.toUpperCase() : prev.title,
              aim: s((parsed.aim || "").trim()),
              algorithm: s((parsed.algorithm || "").trim()),
              source_code: (parsed.sourceCode || "").trim(),
              output: (parsed.output || "").trim(),
              review_questions: s((parsed.viva || "").trim()),
              review_questions_enabled: true,
              result: s((parsed.result || "").trim()),
              output_images: [],
              program_input: (parsed.input || "").replace(/\\s+$/, ""),
              ai_generated: { at: Date.now(), fields: ["aim", "algorithm", "source_code", "output", "review_questions", "result"] } };
            """,
            ["answer": answer, "title": title, "record": payload.record.any, "context": context(payload, department: department)]
        )
        var next = payload
        next.record = JSONValue(any: out)
        return next
    }

    /// Whether an admin has the assistant's Direct LLM tab on (`config/ai.enabled`).
    static func directEnabled() async -> Bool {
        guard FirebaseAppReady.configured else { return false }
        let snap = try? await Firestore.firestore().collection("config").document("ai").getDocument()
        return (snap?.data()?["enabled"] as? Bool) ?? true
    }

    /// Generates on the server's AI provider for the signed-in user (generateViaServer on the web).
    static func generate(prompt: String) async throws -> String {
        guard let user = Auth.auth().currentUser else { throw RepoError.message("Sign in to generate with AI.") }
        let token = try await user.getIDToken()
        var req = URLRequest(url: Site.url.appending(path: "api/ai/generate"))
        req.httpMethod = "POST"
        req.timeoutInterval = 75
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.httpBody = try JSONSerialization.data(withJSONObject: ["prompt": prompt])
        let (data, response) = try await URLSession.shared.data(for: req)
        let body = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        if let text = body?["text"] as? String, !text.isBlank { return text }
        let code = body?["error"] as? String ?? "status \((response as? HTTPURLResponse)?.statusCode ?? 0)"
        switch code {
        case "disabled": throw RepoError.message("The AI assistant is turned off right now.")
        case "daily_limit": throw RepoError.message("You've used today's AI allowance. Try again tomorrow.")
        case "rate_limit": throw RepoError.message("Too many requests for a moment. Wait a minute and try again.")
        case "sign_in": throw RepoError.message("Sign in to generate with AI.")
        default: throw RepoError.message("AI generation failed. Please try again.")
        }
    }
}

enum FirebaseAppReady {
    static var configured: Bool { Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil }
}

package com.mohamedsameer.recordlab.services

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.RecordPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * The AI assistant (components/AiAssistantModal, lib/aiAssistant.ts): builds the web's prompt, parses the
 * answer with the web's parser, generates through the site's /api/ai/generate, and fills the record.
 */
object AIService {
    data class Request(val title: String = "", val lang: String = "", val requirement: String = "", val custom: String = "")

    private fun context(p: RecordPayload, department: String): J {
        val layout = if (p.isCustom) J.Arr(p.sections.map { J.of("id" to J.Str(it.id), "title" to J.Str(it.title), "kind" to J.Str(it.kind.raw)) }) else J.Null
        return J.of("department" to J.Str(department), "layout" to layout, "resultTitle" to J.Str(p.resultTitle))
    }

    suspend fun prompt(r: Request, payload: RecordPayload, department: String): String = WebBridge.callString(
        "return RL.ai.buildLabRecordPrompt({ experimentTitle: t, programmingLanguage: l, problemRequirements: q, customInstructions: c, context: ctx });",
        mapOf("t" to J.Str(r.title), "l" to J.Str(r.lang), "q" to J.Str(r.requirement), "c" to J.Str(r.custom), "ctx" to context(payload, department)),
    )

    /** Parses and validates an answer, then returns the record with it filled in (handleAiImport on the web). */
    suspend fun apply(answer: String, title: String, payload: RecordPayload, department: String): RecordPayload {
        val out = WebBridge.call(
            """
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
              program_input: (parsed.input || "").replace(/\s+${'$'}/, ""),
              ai_generated: { at: Date.now(), fields: ["aim", "algorithm", "source_code", "output", "review_questions", "result"] } };
            """.trimIndent(),
            mapOf("answer" to J.Str(answer), "title" to J.Str(title), "record" to payload.record, "context" to context(payload, department)),
        )
        return payload.withRecord(out)
    }

    /** Whether an admin has the assistant's Direct LLM tab on (`config/ai.enabled`). */
    suspend fun directEnabled(): Boolean {
        if (FirebaseApp.getApps(com.mohamedsameer.recordlab.RecordLabApp.instance).isEmpty()) return false
        return runCatching { FirebaseFirestore.getInstance().collection("config").document("ai").get().await().getBoolean("enabled") ?: true }.getOrDefault(false)
    }

    /** Generates on the server's AI provider for the signed-in user (generateViaServer on the web). */
    suspend fun generate(prompt: String): String {
        val user = (if (FirebaseApp.getApps(com.mohamedsameer.recordlab.RecordLabApp.instance).isEmpty()) null else FirebaseAuth.getInstance().currentUser)
            ?: throw RepoError("Sign in to generate with AI.")
        val token = user.getIdToken(false).await().token ?: throw RepoError("Sign in to generate with AI.")
        val (status, body) = withContext(Dispatchers.IO) {
            val c = URL("${Site.URL}/api/ai/generate").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.readTimeout = 75_000
            c.connectTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Authorization", "Bearer $token")
            c.outputStream.use { it.write(J.of("prompt" to J.Str(prompt)).stringify().toByteArray()) }
            val s = c.responseCode
            s to ((if (s in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}")
        }
        val json = runCatching { J.parse(body) }.getOrDefault(J.Obj(emptyMap()))
        json["text"]?.string?.takeIf { it.isNotBlank() }?.let { return it }
        throw RepoError(
            when (json["error"]?.string ?: "status $status") {
                "disabled" -> "The AI assistant is turned off right now."
                "daily_limit" -> "You've used today's AI allowance. Try again tomorrow."
                "rate_limit" -> "Too many requests for a moment. Wait a minute and try again."
                "sign_in" -> "Sign in to generate with AI."
                else -> "AI generation failed. Please try again."
            },
        )
    }
}

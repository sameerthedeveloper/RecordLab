package com.mohamedsameer.recordlab.services

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import com.mohamedsameer.recordlab.BuildConfig
import com.mohamedsameer.recordlab.model.AppSettings
import com.mohamedsameer.recordlab.model.AppUser
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.model.Folder
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.LayoutMode
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.model.SectionTemplate
import com.mohamedsameer.recordlab.model.applyFormat
import com.mohamedsameer.recordlab.model.applyTemplate
import com.mohamedsameer.recordlab.model.cleanSubjectName
import com.mohamedsameer.recordlab.model.defaultLayout
import com.mohamedsameer.recordlab.model.effectiveLayout
import com.mohamedsameer.recordlab.model.withHeaderLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** The app's single source of truth: who is signed in, their records, subjects and settings. */
@SuppressLint("StaticFieldLeak")
class AppModel(private val context: Context) {
    /** True when google-services.json was bundled; otherwise the app runs on the demo store. */
    val cloud: Boolean = BuildConfig.HAS_FIREBASE && FirebaseApp.getApps(context).isNotEmpty()
    private val repo: Repository = if (cloud) FirestoreRepository() else LocalRepository(context)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs = context.getSharedPreferences("recordlab", Context.MODE_PRIVATE)

    var user by mutableStateOf<AppUser?>(null); private set
    var authResolved by mutableStateOf(false); private set
    var documents by mutableStateOf<List<CloudDocument>?>(null); private set
    var folders by mutableStateOf<List<Folder>?>(null); private set
    var settings by mutableStateOf(AppSettings()); private set
    var toast by mutableStateOf<String?>(null); private set

    private var stopDocs: (() -> Unit)? = null
    private var stopFolders: (() -> Unit)? = null
    private var toastJob: Job? = null

    init {
        prefs.getString("recordlab-settings-v1", null)?.let { runCatching { settings = AppSettings(J.parse(it)) } }
        startAuth()
    }

    // Auth

    private fun startAuth() {
        if (!cloud) {
            if (prefs.getBoolean("demo-signed-in", false)) attach(demoUser)
            authResolved = true
            return
        }
        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            val u = auth.currentUser
            if (u != null) attach(AppUser(u.uid, u.displayName, u.email, u.photoUrl?.toString())) else detach()
            authResolved = true
        }
    }

    /** After a profile change (display name) without a full re-attach. */
    fun refreshProfile() {
        val u = if (cloud) FirebaseAuth.getInstance().currentUser else null
        if (u != null && user?.uid == u.uid) user = user?.copy(displayName = u.displayName)
    }

    private val demoUser = AppUser("demo", "Demo Student", "Demo records on this phone", isDemo = true)

    private fun attach(u: AppUser) {
        if (u == user) return
        user = u
        stopDocs?.invoke(); stopFolders?.invoke()
        documents = null
        stopDocs = repo.watchDocuments(u.uid, { documents = it }, {
            documents = emptyList()
            show("Unable to load your records. Check your connection.")
        })
        stopFolders = repo.watchFolders(u.uid) { folders = it }
        scope.launch { runCatching { repo.loadSettings(u.uid) }.getOrNull()?.let { applySettings(it) } }
    }

    private fun detach() {
        stopDocs?.invoke(); stopFolders?.invoke()
        user = null; documents = null; folders = null
    }

    private fun webClientId(): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id)
    }

    suspend fun signInWithGoogle(activity: Activity) {
        if (!cloud) return signInDemo()
        val clientId = webClientId() ?: throw RepoError("Google sign-in isn't set up in this build.")
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val result = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw RepoError("Google didn't return a sign-in token.")
        }
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }

    /** A fresh Google ID token for the signed-in account (re-auth before reset / delete). */
    suspend fun googleIdToken(activity: Activity): String {
        val clientId = webClientId() ?: throw RepoError("Google sign-in isn't set up in this build.")
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val cred = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        if (cred !is CustomCredential) throw RepoError("Google did not confirm the account.")
        return GoogleIdTokenCredential.createFrom(cred.data).idToken
    }

    suspend fun signIn(email: String, password: String) {
        if (!cloud) return signInDemo()
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun createAccount(name: String, email: String, password: String) {
        if (!cloud) return signInDemo()
        val result = FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(), password).await()
        val u = result.user ?: return
        if (name.isNotBlank()) {
            u.updateProfile(userProfileChangeRequest { displayName = name.trim() }).await()
            attach(AppUser(u.uid, name.trim(), u.email))
        }
    }

    suspend fun resetPassword(email: String) {
        if (!cloud) return
        FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()).await()
    }

    fun signInDemo() {
        prefs.edit().putBoolean("demo-signed-in", true).apply()
        attach(demoUser)
    }

    fun signOut() {
        if (cloud) {
            FirebaseAuth.getInstance().signOut()
            scope.launch { runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) } }
        } else {
            prefs.edit().putBoolean("demo-signed-in", false).apply()
            detach()
        }
        show("Signed out.")
    }

    // Records

    /** handleNewRecord: the defaults from Settings (heading, border, format, watermark), then the subject's layout. */
    fun newRecord(folderId: String? = null): RecordPayload {
        var p = RecordPayload.blank(settings.rrn)
        val s = settings.json
        s["headerLayout"]?.takeIf { it.isObj }?.let { p = p.withHeaderLayout(it) }
        s["pageBorder"]?.takeIf { it.isObj }?.let { p = p.setRec("pageBorder", it) }
        if (settings.recordFormat != "standard") p = p.applyFormat(settings.recordFormat)
        s["watermark"]?.obj?.let { w -> p = p.copy(json = p.json.with("watermark", J.Obj((p.json["watermark"]?.obj ?: emptyMap()) + w))) }
        val folder = folderId?.let { id -> folders?.firstOrNull { it.id == id } }
        return p.applyTemplate(folder?.effectiveLayout(settings.defaultLayout) ?: if (folder == null) settings.defaultLayout else null)
    }

    // Subjects

    suspend fun renameFolder(folder: Folder, name: String): Boolean {
        val u = user ?: return false
        return try {
            repo.mutateFolders(u.uid) { raw ->
                val clean = cleanSubjectName(name, raw.mapNotNull { Folder.from(it) }.filter { it.id != folder.id })
                raw.map { if (it["id"]?.string == folder.id) it.with("name", J.Str(clean)) else it }
            }
            show("Renamed to ${name.trim()}.")
            true
        } catch (e: Exception) { show(e.message ?: "Couldn't rename."); false }
    }

    /** Removes the subject; its files are kept and move back to All files. */
    suspend fun deleteFolder(folder: Folder) {
        val u = user ?: return
        run("Deleted ${folder.name}. Its files are in All files.") {
            documents.orEmpty().filter { it.folderId == folder.id }.forEach { repo.move(it.id, null) }
            repo.mutateFolders(u.uid) { list -> list.filter { it["id"]?.string != folder.id } }
        }
    }

    /** setFolderLayout: which layout new records in this subject start with. */
    suspend fun setFolderLayout(folder: Folder, mode: LayoutMode, template: SectionTemplate?): Boolean {
        val u = user ?: return false
        val tpl = if (mode == LayoutMode.CUSTOM) template else null
        val finalMode = if (mode == LayoutMode.CUSTOM && tpl == null) LayoutMode.DEFAULT else mode
        return try {
            repo.mutateFolders(u.uid) { raw ->
                raw.map { if (it["id"]?.string == folder.id) it.with("template", tpl?.json ?: J.Null).with("layoutMode", J.Str(finalMode.raw)) else it }
            }
            show("Saved the layout for \"${folder.name}\".")
            true
        } catch (_: Exception) { show("Couldn't save the layout. Check your connection."); false }
    }

    /** Saves a record: creates it the first time, then updates the same file. Returns its id. */
    suspend fun save(payload: RecordPayload, id: String?, folderId: String?): String {
        val u = user ?: throw RepoError("Sign in to save to the cloud.")
        val title = payload["title"].ifBlank { "Untitled" }
        if (id != null) { repo.update(id, payload, title, folderId); return id }
        return repo.save(u.uid, payload, title, folderId)
    }

    suspend fun rename(doc: CloudDocument, title: String) = run("Renamed.") { repo.rename(doc.id, title) }

    suspend fun move(doc: CloudDocument, folderId: String?) {
        val name = folders?.firstOrNull { it.id == folderId }?.name
        run(name?.let { "Moved to $it." } ?: "Moved out of the subject.") { repo.move(doc.id, folderId) }
    }

    suspend fun moveQuiet(doc: CloudDocument, folderId: String?) = repo.move(doc.id, folderId)
    suspend fun deleteQuiet(doc: CloudDocument) = repo.delete(doc.id)

    suspend fun delete(doc: CloudDocument) = run("Deleted ${doc.title}.") { repo.delete(doc.id) }

    suspend fun createFolder(name: String): Boolean {
        val u = user ?: return false
        return try { repo.createFolder(u.uid, name); show("Subject added."); true } catch (e: Exception) { show(e.message ?: "Couldn't add the subject."); false }
    }

    private suspend fun run(success: String, work: suspend () -> Unit) {
        try { work(); show(success) } catch (e: Exception) { show(e.message ?: "Something went wrong.") }
    }

    // Settings

    private fun applySettings(s: AppSettings) {
        settings = s
        prefs.edit().putString("recordlab-settings-v1", s.json.stringify()).apply()
    }

    fun saveSettings(s: AppSettings) {
        applySettings(s)
        val u = user ?: return show("Settings saved on this device. Sign in to keep them with your account.")
        scope.launch {
            try { repo.saveSettings(u.uid, s); show("Settings saved.") } catch (_: Exception) { show("Settings saved on this device, but couldn't sync to your account.") }
        }
    }

    // Toast

    fun show(message: String) {
        toast = message
        toastJob?.cancel()
        toastJob = scope.launch { delay(2600); toast = null }
    }
}

package com.mohamedsameer.recordlab.services

import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.mohamedsameer.recordlab.model.AppSettings
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.model.Folder
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.model.cleanSubjectName
import kotlinx.coroutines.tasks.await
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Where records, subjects and settings live. Firestore in production; a local store for demo mode. */
interface Repository {
    fun watchDocuments(uid: String, onChange: (List<CloudDocument>) -> Unit, onError: (Exception) -> Unit): () -> Unit
    fun watchFolders(uid: String, onChange: (List<Folder>) -> Unit): () -> Unit
    suspend fun save(uid: String, payload: RecordPayload, title: String, folderId: String?): String
    suspend fun update(id: String, payload: RecordPayload, title: String, folderId: String?)
    suspend fun rename(id: String, title: String)
    suspend fun move(id: String, folderId: String?)
    suspend fun delete(id: String)
    suspend fun createFolder(uid: String, name: String)
    /** Read-modify-write of `users/{uid}.folders` in one transaction. */
    suspend fun mutateFolders(uid: String, change: (List<J>) -> List<J>)
    suspend fun loadSettings(uid: String): AppSettings?
    suspend fun saveSettings(uid: String, settings: AppSettings)
}

private fun cleanTitle(t: String) = if (t.isBlank()) "Untitled" else t.trim()
private val folderOrder = Comparator<Folder> { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
fun newShortId() = UUID.randomUUID().toString().lowercase().take(12)

/** Same collections and fields as lib/firestoreService.ts and lib/folderService.ts. */
class FirestoreRepository : Repository {
    private val db get() = FirebaseFirestore.getInstance()

    override fun watchDocuments(uid: String, onChange: (List<CloudDocument>) -> Unit, onError: (Exception) -> Unit): () -> Unit {
        val reg = db.collection("documents").whereEqualTo("userId", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) { onError(err); return@addSnapshotListener }
                onChange(snap?.documents?.map { d ->
                    CloudDocument(
                        id = d.id,
                        title = d.getString("title") ?: "Untitled",
                        folderId = d.getString("folderId"),
                        data = RecordPayload(J.from(d.get("data"))),
                        createdAt = d.getTimestamp("createdAt")?.toDate()?.time,
                        updatedAt = d.getTimestamp("updatedAt")?.toDate()?.time,
                    )
                } ?: emptyList())
            }
        return { reg.remove() }
    }

    override fun watchFolders(uid: String, onChange: (List<Folder>) -> Unit): () -> Unit {
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, _ ->
            val raw = J.from(snap?.get("folders")).array ?: emptyList()
            onChange(raw.mapNotNull { Folder.from(it) }.sortedWith(folderOrder))
        }
        return { reg.remove() }
    }

    override suspend fun save(uid: String, payload: RecordPayload, title: String, folderId: String?): String {
        val ref = db.collection("documents").document()
        ref.set(
            mapOf(
                "userId" to uid, "puterUserId" to null, "puterUsername" to null, "title" to cleanTitle(title),
                "folderId" to folderId, "data" to payload.json.toAny(),
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return ref.id
    }

    override suspend fun update(id: String, payload: RecordPayload, title: String, folderId: String?) {
        db.collection("documents").document(id).update(
            mapOf("title" to cleanTitle(title), "folderId" to folderId, "data" to payload.json.toAny(), "updatedAt" to FieldValue.serverTimestamp()),
        ).await()
    }

    override suspend fun rename(id: String, title: String) {
        db.collection("documents").document(id).update(mapOf("title" to cleanTitle(title), "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    override suspend fun move(id: String, folderId: String?) {
        db.collection("documents").document(id).update(mapOf("folderId" to folderId)).await()
    }

    override suspend fun delete(id: String) {
        db.collection("documents").document(id).delete().await()
    }

    override suspend fun createFolder(uid: String, name: String) = mutateFolders(uid) { raw ->
        val clean = cleanSubjectName(name, raw.mapNotNull { Folder.from(it) })
        raw + Folder.create(newShortId(), clean).raw
    }

    override suspend fun mutateFolders(uid: String, change: (List<J>) -> List<J>) {
        val ref = db.collection("users").document(uid)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val next = change(J.from(snap.get("folders")).array ?: emptyList())
            tx.set(ref, mapOf("folders" to J.Arr(next).toAny()), SetOptions.merge())
            null
        }.await()
    }

    override suspend fun loadSettings(uid: String): AppSettings? {
        val s = J.from(db.collection("users").document(uid).get().await().get("settings"))
        return if (s.isObj) AppSettings(s) else null
    }

    override suspend fun saveSettings(uid: String, settings: AppSettings) {
        db.collection("users").document(uid).set(
            mapOf("settings" to settings.json.toAny(), "settingsUpdatedAt" to FieldValue.serverTimestamp()), SetOptions.merge(),
        ).await()
    }
}

/**
 * Demo mode: used when no google-services.json is bundled. Records stay on this phone,
 * seeded with a few lab records so every screen has something real to show.
 */
class LocalRepository(context: Context) : Repository {
    private val file = File(context.filesDir, "recordlab-demo.json")
    private var state: J = runCatching { J.parse(file.readText()) }.getOrNull()?.takeIf { it.isObj } ?: seed()
    private val docListeners = mutableMapOf<String, (List<CloudDocument>) -> Unit>()
    private val folderListeners = mutableMapOf<String, (List<Folder>) -> Unit>()

    private val docsRaw get() = state["documents"]?.array ?: emptyList()
    private val foldersRaw get() = state["folders"]?.array ?: emptyList()

    private val documents: List<CloudDocument>
        get() = docsRaw.map {
            CloudDocument(
                it["id"]?.string ?: "", it["title"]?.string ?: "Untitled", it["folderId"]?.string,
                RecordPayload(it["data"] ?: J.Null), it["createdAt"]?.number?.toLong(), it["updatedAt"]?.number?.toLong(),
            )
        }.sortedByDescending { it.createdAt ?: 0 }

    private val folders get() = foldersRaw.mapNotNull { Folder.from(it) }.sortedWith(folderOrder)

    private fun persist() {
        runCatching { file.writeText(state.stringify()) }
        val d = documents; docListeners.values.forEach { it(d) }
        val f = folders; folderListeners.values.forEach { it(f) }
    }

    private fun setDocs(list: List<J>) { state = state.with("documents", J.Arr(list)); persist() }

    private fun edit(id: String, change: (J) -> J) = setDocs(docsRaw.map { if (it["id"]?.string == id) change(it) else it })

    override fun watchDocuments(uid: String, onChange: (List<CloudDocument>) -> Unit, onError: (Exception) -> Unit): () -> Unit {
        val key = UUID.randomUUID().toString()
        docListeners[key] = onChange
        onChange(documents)
        return { docListeners.remove(key) }
    }

    override fun watchFolders(uid: String, onChange: (List<Folder>) -> Unit): () -> Unit {
        val key = UUID.randomUUID().toString()
        folderListeners[key] = onChange
        onChange(folders)
        return { folderListeners.remove(key) }
    }

    private fun now() = J.num(System.currentTimeMillis())

    override suspend fun save(uid: String, payload: RecordPayload, title: String, folderId: String?): String {
        val id = UUID.randomUUID().toString()
        setDocs(docsRaw + J.of(
            "id" to J.Str(id), "title" to J.Str(cleanTitle(title)), "folderId" to (folderId?.let { J.Str(it) } ?: J.Null),
            "data" to payload.json, "createdAt" to now(), "updatedAt" to now(),
        ))
        return id
    }

    override suspend fun update(id: String, payload: RecordPayload, title: String, folderId: String?) = edit(id) {
        it.with("data", payload.json).with("title", J.Str(cleanTitle(title)))
            .with("folderId", folderId?.let { f -> J.Str(f) } ?: J.Null).with("updatedAt", now())
    }

    override suspend fun rename(id: String, title: String) = edit(id) { it.with("title", J.Str(cleanTitle(title))).with("updatedAt", now()) }
    override suspend fun move(id: String, folderId: String?) = edit(id) { it.with("folderId", folderId?.let { f -> J.Str(f) } ?: J.Null) }
    override suspend fun delete(id: String) = setDocs(docsRaw.filter { it["id"]?.string != id })

    override suspend fun createFolder(uid: String, name: String) {
        val clean = cleanSubjectName(name, folders)
        mutateFolders(uid) { it + Folder.create(newShortId(), clean).raw }
    }

    override suspend fun mutateFolders(uid: String, change: (List<J>) -> List<J>) {
        state = state.with("folders", J.Arr(change(foldersRaw)))
        persist()
    }

    override suspend fun loadSettings(uid: String): AppSettings? = state["settings"]?.takeIf { it.isObj }?.let { AppSettings(it) }

    override suspend fun saveSettings(uid: String, settings: AppSettings) {
        state = state.with("settings", settings.json)
        persist()
    }

    private fun seed(): J {
        val ds = Folder.create("ds", "Data Structures")
        val os = Folder.create("os", "Operating Systems")
        val net = Folder.create("cn", "Computer Networks")
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fun rec(ex: String, title: String, aim: String, algo: String, code: String, output: String, result: String, daysAgo: Double, folder: String?): J {
            val whenMs = System.currentTimeMillis() - (daysAgo * 86_400_000).toLong()
            val p = RecordPayload.blank("24007160106")
                .set("exercise_number", ex).set("title", title).set("aim", aim).set("algorithm", algo)
                .set("source_code", code).set("output", output).set("result", result).set("date", fmt.format(Date(whenMs)))
            return J.of(
                "id" to J.Str(UUID.randomUUID().toString()), "title" to J.Str(title), "folderId" to (folder?.let { J.Str(it) } ?: J.Null),
                "data" to p.json, "createdAt" to J.num(whenMs), "updatedAt" to J.num(whenMs),
            )
        }
        val docs = listOf(
            rec("7", "Binary search using recursion",
                "To search for an element in a sorted array using recursive binary search.",
                "1. Start\n2. Read the sorted array and the key\n3. Find mid = (low + high) / 2\n4. If a[mid] equals key, return mid\n5. If key is smaller, search the left half, else the right half\n6. Stop",
                "#include <stdio.h>\n\nint search(int a[], int lo, int hi, int key) {\n    if (lo > hi) return -1;\n    int mid = (lo + hi) / 2;\n    if (a[mid] == key) return mid;\n    return key < a[mid] ? search(a, lo, mid - 1, key)\n                        : search(a, mid + 1, hi, key);\n}\n\nint main(void) {\n    int a[] = {3, 8, 15, 21, 42, 57};\n    printf(\"Found at %d\\n\", search(a, 0, 5, 21));\n    return 0;\n}",
                "Found at 3", "The recursive binary search was written and its output verified.", 0.1, ds.id),
            rec("6", "Stack using linked list",
                "To implement push, pop and peek on a stack built from a singly linked list.",
                "1. Start\n2. Define a node with data and next\n3. Push: make a node and point it at top\n4. Pop: move top to top->next\n5. Stop",
                "struct node { int data; struct node *next; };", "Pushed 10 20 30\nPopped 30",
                "The stack operations were implemented successfully.", 1.2, ds.id),
            rec("4", "Round robin scheduling",
                "To simulate round robin CPU scheduling and find the average waiting time.",
                "1. Read burst times and the time quantum\n2. Run each process for one quantum in turn\n3. Record completion times\n4. Compute waiting and turnaround times",
                "for (t = 0; remaining > 0; ) { /* ... */ }", "Average waiting time: 6.33", "Round robin scheduling was simulated.", 2.4, os.id),
            rec("3", "Producer consumer with semaphores",
                "To solve the producer consumer problem using semaphores.",
                "1. Initialise mutex = 1, full = 0, empty = n\n2. Producer waits on empty, then mutex\n3. Consumer waits on full, then mutex",
                "sem_wait(&empty);\nsem_wait(&mutex);", "Produced 1\nConsumed 1", "The problem was solved with semaphores.", 4.0, os.id),
            rec("2", "Socket programming: TCP echo",
                "To build a TCP client and server that echo a message.",
                "1. Create a socket\n2. Bind and listen on the server\n3. Connect from the client\n4. Send and receive",
                "int s = socket(AF_INET, SOCK_STREAM, 0);", "Server: hello\nClient: hello", "The echo server worked as expected.", 5.5, net.id),
            rec("1", "Bubble sort",
                "To sort an array of integers in ascending order using bubble sort.",
                "1. Repeat n-1 passes\n2. Compare neighbours and swap if out of order",
                "for (i = 0; i < n - 1; i++)\n  for (j = 0; j < n - i - 1; j++)\n    if (a[j] > a[j+1]) swap(&a[j], &a[j+1]);", "1 2 4 5 8",
                "The array was sorted.", 12.0, null),
        )
        return J.of("documents" to J.Arr(docs), "folders" to J.Arr(listOf(ds.raw, os.raw, net.raw)))
    }
}

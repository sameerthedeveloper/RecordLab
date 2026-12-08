import Foundation

/// Demo mode: used when no GoogleService-Info.plist is bundled. Records stay on this phone,
/// seeded with a few lab records so every screen has something real to show.
@MainActor
final class LocalRepository: Repository {
    private struct Stored: Codable {
        var id: String
        var title: String
        var folderId: String?
        var data: JSONValue
        var createdAt: Date
        var updatedAt: Date
    }

    private struct Snapshot: Codable {
        var documents: [Stored]
        var folders: [JSONValue]
        var settings: JSONValue?
    }

    private var state: Snapshot
    private var docListeners: [UUID: ([CloudDocument]) -> Void] = [:]
    private var folderListeners: [UUID: ([Folder]) -> Void] = [:]

    private static var url: URL {
        URL.applicationSupportDirectory.appending(path: "recordlab-demo.json")
    }

    init() {
        if let data = try? Data(contentsOf: Self.url), let s = try? JSONDecoder().decode(Snapshot.self, from: data) {
            state = s
        } else {
            state = Self.seed()
        }
    }

    private func persist() {
        try? FileManager.default.createDirectory(at: URL.applicationSupportDirectory, withIntermediateDirectories: true)
        try? JSONEncoder().encode(state).write(to: Self.url, options: .atomic)
        let docs = documents
        docListeners.values.forEach { $0(docs) }
        let f = folders
        folderListeners.values.forEach { $0(f) }
    }

    private var documents: [CloudDocument] {
        state.documents
            .map { CloudDocument(id: $0.id, title: $0.title, folderId: $0.folderId, data: RecordPayload(json: $0.data), createdAt: $0.createdAt, updatedAt: $0.updatedAt) }
            .sorted { ($0.createdAt ?? .now) > ($1.createdAt ?? .now) }
    }

    private var folders: [Folder] {
        state.folders.compactMap(Folder.init).sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
    }

    func watchDocuments(uid: String, onChange: @escaping ([CloudDocument]) -> Void, onError: @escaping (Error) -> Void) -> () -> Void {
        let key = UUID()
        docListeners[key] = onChange
        onChange(documents)
        return { [weak self] in self?.docListeners[key] = nil }
    }

    func watchFolders(uid: String, onChange: @escaping ([Folder]) -> Void) -> () -> Void {
        let key = UUID()
        folderListeners[key] = onChange
        onChange(folders)
        return { [weak self] in self?.folderListeners[key] = nil }
    }

    func save(uid: String, payload: RecordPayload, title: String, folderId: String?) async throws -> String {
        let id = UUID().uuidString
        state.documents.append(.init(id: id, title: title.isBlank ? "Untitled" : title, folderId: folderId, data: payload.json, createdAt: .now, updatedAt: .now))
        persist()
        return id
    }

    private func edit(_ id: String, _ change: (inout Stored) -> Void) {
        guard let i = state.documents.firstIndex(where: { $0.id == id }) else { return }
        change(&state.documents[i])
        persist()
    }

    func update(id: String, payload: RecordPayload, title: String, folderId: String?) async throws {
        edit(id) { $0.data = payload.json; $0.title = title.isBlank ? "Untitled" : title; $0.folderId = folderId; $0.updatedAt = .now }
    }

    func rename(id: String, title: String) async throws {
        edit(id) { $0.title = title.isBlank ? "Untitled" : title; $0.updatedAt = .now }
    }

    func move(id: String, folderId: String?) async throws {
        edit(id) { $0.folderId = folderId }
    }

    func delete(id: String) async throws {
        state.documents.removeAll { $0.id == id }
        persist()
    }

    func createFolder(uid: String, name: String) async throws {
        let clean = try cleanSubjectName(name, existing: folders)
        state.folders.append(Folder(id: String(UUID().uuidString.lowercased().prefix(12)), name: clean).raw)
        persist()
    }

    func mutateFolders(uid: String, change: @escaping ([JSONValue]) throws -> [JSONValue]) async throws {
        state.folders = try change(state.folders)
        persist()
    }

    func loadSettings(uid: String) async throws -> AppSettings? {
        state.settings.map { AppSettings(json: $0) }
    }

    func saveSettings(uid: String, settings: AppSettings) async throws {
        state.settings = settings.json
        persist()
    }

    // MARK: Seed

    private static func seed() -> Snapshot {
        let ds = Folder(id: "ds", name: "Data Structures")
        let os = Folder(id: "os", name: "Operating Systems")
        let net = Folder(id: "cn", name: "Computer Networks")
        func rec(_ ex: String, _ title: String, _ aim: String, _ algo: String, _ code: String, _ output: String, _ result: String, daysAgo: Double, folder: String?) -> Stored {
            var p = RecordPayload.blank(rrn: "24007160106")
            p["exercise_number"] = ex
            p["title"] = title
            p["aim"] = aim
            p["algorithm"] = algo
            p["source_code"] = code
            p["output"] = output
            p["result"] = result
            let when = Date.now.addingTimeInterval(-daysAgo * 86400)
            p["date"] = {
                let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"; return f.string(from: when)
            }()
            return Stored(id: UUID().uuidString, title: title, folderId: folder, data: p.json, createdAt: when, updatedAt: when)
        }
        let docs = [
            rec("7", "Binary search using recursion",
                "To search for an element in a sorted array using recursive binary search.",
                "1. Start\n2. Read the sorted array and the key\n3. Find mid = (low + high) / 2\n4. If a[mid] equals key, return mid\n5. If key is smaller, search the left half, else the right half\n6. Stop",
                "#include <stdio.h>\n\nint search(int a[], int lo, int hi, int key) {\n    if (lo > hi) return -1;\n    int mid = (lo + hi) / 2;\n    if (a[mid] == key) return mid;\n    return key < a[mid] ? search(a, lo, mid - 1, key)\n                        : search(a, mid + 1, hi, key);\n}\n\nint main(void) {\n    int a[] = {3, 8, 15, 21, 42, 57};\n    printf(\"Found at %d\\n\", search(a, 0, 5, 21));\n    return 0;\n}",
                "Found at 3",
                "The recursive binary search was written and its output verified.", daysAgo: 0.1, folder: ds.id),
            rec("6", "Stack using linked list",
                "To implement push, pop and peek on a stack built from a singly linked list.",
                "1. Start\n2. Define a node with data and next\n3. Push: make a node and point it at top\n4. Pop: move top to top->next\n5. Stop",
                "struct node { int data; struct node *next; };", "Pushed 10 20 30\nPopped 30",
                "The stack operations were implemented successfully.", daysAgo: 1.2, folder: ds.id),
            rec("4", "Round robin scheduling",
                "To simulate round robin CPU scheduling and find the average waiting time.",
                "1. Read burst times and the time quantum\n2. Run each process for one quantum in turn\n3. Record completion times\n4. Compute waiting and turnaround times",
                "for (t = 0; remaining > 0; ) { /* ... */ }", "Average waiting time: 6.33",
                "Round robin scheduling was simulated.", daysAgo: 2.4, folder: os.id),
            rec("3", "Producer consumer with semaphores",
                "To solve the producer consumer problem using semaphores.",
                "1. Initialise mutex = 1, full = 0, empty = n\n2. Producer waits on empty, then mutex\n3. Consumer waits on full, then mutex",
                "sem_wait(&empty);\nsem_wait(&mutex);", "Produced 1\nConsumed 1",
                "The problem was solved with semaphores.", daysAgo: 4, folder: os.id),
            rec("2", "Socket programming: TCP echo",
                "To build a TCP client and server that echo a message.",
                "1. Create a socket\n2. Bind and listen on the server\n3. Connect from the client\n4. Send and receive",
                "int s = socket(AF_INET, SOCK_STREAM, 0);", "Server: hello\nClient: hello",
                "The echo server worked as expected.", daysAgo: 5.5, folder: net.id),
            rec("1", "Bubble sort",
                "To sort an array of integers in ascending order using bubble sort.",
                "1. Repeat n-1 passes\n2. Compare neighbours and swap if out of order",
                "for (i = 0; i < n - 1; i++)\n  for (j = 0; j < n - i - 1; j++)\n    if (a[j] > a[j+1]) swap(&a[j], &a[j+1]);", "1 2 4 5 8",
                "The array was sorted.", daysAgo: 12, folder: nil),
        ]
        return Snapshot(documents: docs, folders: [ds.raw, os.raw, net.raw], settings: nil)
    }
}

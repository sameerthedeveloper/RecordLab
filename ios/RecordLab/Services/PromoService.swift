import FirebaseAuth
import Foundation

/// The website's server, which holds the plan rules: it hands the app's sign-in to the in-app web page and
/// redeems promo codes. Same account, same Firestore plan record the website uses.
enum PlanWeb {
    static let home = URL(string: "https://recordlab.cogniheim.com")!

    /// The plan page the in-app sheet shows, signed in with `token` (a one-hour Firebase custom token in the fragment).
    static func plansPage(plan: SubscriptionStore.Plan, token: String) -> URL? {
        URL(string: "\(home.absoluteString)/plans?app=1&plan=\(plan.entitlement ?? "pro")#token=\(token)")
    }

    struct Failure: LocalizedError {
        let errorDescription: String?
        init(_ message: String) { errorDescription = message }
    }

    private static func post(_ path: String, body: [String: Any]? = nil) async throws -> (status: Int, json: [String: Any]) {
        guard let user = Auth.auth().currentUser else { throw Failure("Sign in first.") }
        var req = URLRequest(url: home.appending(path: path))
        req.httpMethod = "POST"
        req.setValue("Bearer \(try await user.getIDToken())", forHTTPHeaderField: "Authorization")
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        req.timeoutInterval = 20
        let (data, res) = try await URLSession.shared.data(for: req)
        let json = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        return ((res as? HTTPURLResponse)?.statusCode ?? 0, json)
    }

    /// A one-hour token that signs the in-app web page in as the current person.
    static func signInToken() async throws -> String {
        let r = try await post("api/auth/app-token")
        guard r.status == 200, let token = r.json["token"] as? String else { throw Failure("Couldn't open the plan page. Check your connection.") }
        return token
    }

    /// Redeems a promo code for the signed-in person; returns the date their plan now runs to.
    static func redeem(code: String) async throws -> (plan: SubscriptionStore.Plan, until: Date) {
        let r: (status: Int, json: [String: Any])
        do { r = try await post("api/billing/redeem", body: ["code": code]) } catch let e as Failure { throw e } catch {
            throw Failure("Couldn't reach Record Lab. Check your connection and try again.")
        }
        if r.status == 200, let iso = r.json["expiresAt"] as? String, let until = parseDate(iso) { return (.pro, until) }
        switch r.json["error"] as? String {
        case "not_found": throw Failure("That code doesn't exist. Check it for typos.")
        case "used": throw Failure("That code has already been used.")
        case "expired": throw Failure("That code has expired. Ask for a new one.")
        case "wrong_email": throw Failure("That code was issued to a different email address. Sign in with the email it was sent to.")
        case "not_configured": throw Failure("Codes can't be redeemed yet. Please try again later.")
        case "sign_in": throw Failure("Sign in first, then enter the code.")
        default: throw Failure("Couldn't use that code. Try again.")
        }
    }

    private static func parseDate(_ iso: String) -> Date? {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f.date(from: iso) ?? ISO8601DateFormatter().date(from: iso)
    }
}

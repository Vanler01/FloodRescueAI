import Foundation

/// base64 helpers — same alphabet as frcore.js (`b64`, `unb64`, `b64url`)
enum Codec {
    static func b64(_ d: Data) -> String { d.base64EncodedString() }
    static func unb64(_ s: String) -> Data? { Data(base64Encoded: s) }
    static func b64url(_ s: String) -> String {
        s.replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }
    static func unb64url(_ u: String) -> String {
        let t = u.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        return t + String(repeating: "=", count: (4 - t.count % 4) % 4)
    }
}

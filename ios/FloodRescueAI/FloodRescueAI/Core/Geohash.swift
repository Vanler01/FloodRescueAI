import Foundation

enum Geohash {
    static let b32 = Array("0123456789bcdefghjkmnpqrstuvwxyz")

    static func encode(lat: Double, lng: Double, precision: Int = 5) -> String {
        var latR = (-90.0, 90.0), lngR = (-180.0, 180.0)
        var hash = "", bit = 0, ch = 0, even = true
        while hash.count < precision {
            if even {
                let mid = (lngR.0 + lngR.1) / 2
                if lng >= mid { ch = (ch << 1) | 1; lngR.0 = mid } else { ch <<= 1; lngR.1 = mid }
            } else {
                let mid = (latR.0 + latR.1) / 2
                if lat >= mid { ch = (ch << 1) | 1; latR.0 = mid } else { ch <<= 1; latR.1 = mid }
            }
            even.toggle(); bit += 1
            if bit == 5 { hash.append(b32[ch]); bit = 0; ch = 0 }
        }
        return hash
    }

    static func decodeCenter(_ hash: String) -> (lat: Double, lng: Double, dLat: Double, dLng: Double) {
        var latR = (-90.0, 90.0), lngR = (-180.0, 180.0), even = true
        for c in hash {
            guard let v = b32.firstIndex(of: c) else { continue }
            for b in stride(from: 4, through: 0, by: -1) {
                if even {
                    let mid = (lngR.0 + lngR.1) / 2
                    if (v >> b) & 1 == 1 { lngR.0 = mid } else { lngR.1 = mid }
                } else {
                    let mid = (latR.0 + latR.1) / 2
                    if (v >> b) & 1 == 1 { latR.0 = mid } else { latR.1 = mid }
                }
                even.toggle()
            }
        }
        return ((latR.0 + latR.1) / 2, (lngR.0 + lngR.1) / 2, latR.1 - latR.0, lngR.1 - lngR.0)
    }

    static func neighbors9(_ hash: String) -> [String] {
        let c = decodeCenter(hash)
        var out: [String] = []
        for a in -1...1 { for b in -1...1 {
            let h = encode(lat: c.lat + Double(a) * c.dLat, lng: c.lng + Double(b) * c.dLng, precision: hash.count)
            if !out.contains(h) { out.append(h) }
        } }
        return out
    }
}

import Foundation

/// Whether `speed` and `course` of a position fix are sent (see `docs/spec/sensors.md`, Speed and course).
public enum LocationMovement {
    /// The worst horizontal accuracy, in meters, with which `speed` and `course` are still sent.
    public static let accuracyLimit: Double = 20

    /// True when the fix is accurate enough: its horizontal accuracy, not rounded, is known and at most the limit.
    /// A negative accuracy means the fix has none.
    public static func isSent(accuracy: Double?) -> Bool {
        guard let accuracy, accuracy >= 0 else { return false }
        return accuracy <= accuracyLimit
    }
}

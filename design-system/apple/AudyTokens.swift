import SwiftUI

/// Canonical audy design tokens for iOS & macOS (SwiftUI).
public enum AudyTokens {
    public enum Color {
        public static let background = SwiftUI.Color("AudyBackground")
        public static let surface = SwiftUI.Color("AudySurface")
        public static let surfaceContainer = SwiftUI.Color("AudySurfaceContainer")
        public static let surfaceContainerHigh = SwiftUI.Color("AudySurfaceContainerHigh")
        public static let onSurface = SwiftUI.Color("AudyOnSurface")
        public static let onSurfaceVariant = SwiftUI.Color("AudyOnSurfaceVariant")
        public static let primary = SwiftUI.Color("AudyPrimary")
        public static let onPrimary = SwiftUI.Color("AudyOnPrimary")
        public static let accent = SwiftUI.Color("AudyAccent")
        public static let outline = SwiftUI.Color("AudyOutline")
    }

    public enum Radius {
        public static let sm: CGFloat = 8
        public static let md: CGFloat = 12
        public static let lg: CGFloat = 16
        public static let xl: CGFloat = 24
    }

    public enum Spacing {
        public static let xs: CGFloat = 4
        public static let sm: CGFloat = 8
        public static let md: CGFloat = 12
        public static let lg: CGFloat = 16
        public static let xl: CGFloat = 24
        public static let xxl: CGFloat = 32
    }
}

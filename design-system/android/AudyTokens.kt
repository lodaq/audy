package dev.audy.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Canonical audy design tokens for Android (Jetpack Compose / Material 3). */
object AudyTokens {
    object Light {
        val Background = Color(0xFFF8FAFC)
        val Surface = Color(0xFFFFFFFF)
        val SurfaceContainer = Color(0xFFF1F5F9)
        val SurfaceContainerHigh = Color(0xFFE2E8F0)
        val OnSurface = Color(0xFF0B0D12)
        val OnSurfaceVariant = Color(0xFF475569)
        val Primary = Color(0xFF0891B2)
        val OnPrimary = Color(0xFFFFFFFF)
        val Accent = Color(0xFF059669)
        val Outline = Color(0xFFCBD5E1)
    }

    object Dark {
        val Background = Color(0xFF07090D)
        val Surface = Color(0xFF0B0D12)
        val SurfaceContainer = Color(0xFF121620)
        val SurfaceContainerHigh = Color(0xFF1A202E)
        val OnSurface = Color(0xFFF1F5F9)
        val OnSurfaceVariant = Color(0xFF94A3B8)
        val Primary = Color(0xFF22D3EE)
        val OnPrimary = Color(0xFF06131A)
        val Accent = Color(0xFF34D399)
        val Outline = Color(0xFF293246)
    }

    object Radius {
        val Sm = 8.dp
        val Md = 12.dp
        val Lg = 16.dp
        val Xl = 24.dp
    }
}
